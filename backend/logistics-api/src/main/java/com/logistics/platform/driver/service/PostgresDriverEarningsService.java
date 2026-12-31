package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DriverEarningEntryDto;
import com.logistics.platform.driver.dto.DriverEarningsSummaryDto;
import com.logistics.platform.driver.dto.DriverPayoutDto;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed driver earnings aggregation, ledger query, and payout settlement history service.
 */
public class PostgresDriverEarningsService implements DriverEarningsService {

    private static final Set<String> VALID_PERIODS = Set.of("today", "week", "month", "all");
    private static final Set<String> VALID_ENTRY_TYPES = Set.of(
            "ALL",
            "TRIP_PAYOUT",
            "PLATFORM_COMMISSION",
            "BONUS",
            "ADJUSTMENT",
            "PENALTY",
            "WITHDRAWAL"
    );

    private final JdbcTemplate jdbc;

    public PostgresDriverEarningsService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    public PostgresDriverEarningsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public DriverEarningsSummaryDto getEarningsSummary(UUID authenticatedUserId, String period, String entryType) {
        DriverCashStateRow driver = loadDriverCashState(authenticatedUserId);
        List<DriverEarningEntryDto> entries = queryLedgerEntries(driver.driverId(), period, entryType);
        return summarizeLedger(entries, driver.cashDueInr(), driver.cashDueLimitInr(), driver.cashJobsBlocked());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverEarningEntryDto> listEarnings(UUID authenticatedUserId, String period, String entryType) {
        UUID driverId = loadDriverCashState(authenticatedUserId).driverId();
        return queryLedgerEntries(driverId, period, entryType);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverPayoutDto> listPayouts(UUID authenticatedUserId) {
        UUID driverId = loadDriverCashState(authenticatedUserId).driverId();
        return jdbc.query(
                "SELECT id, reference_number, amount_inr, currency, bank_account_masked, ifsc_code, status, initiated_at, settled_at " +
                        "FROM public.driver_payouts WHERE driver_id = ? ORDER BY initiated_at DESC",
                (rs, i) -> new DriverPayoutDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("reference_number"),
                        rs.getBigDecimal("amount_inr"),
                        rs.getString("currency"),
                        rs.getString("bank_account_masked"),
                        rs.getString("ifsc_code"),
                        apiPayoutStatus(rs.getString("status")),
                        toInstant(rs.getTimestamp("initiated_at")),
                        toInstant(rs.getTimestamp("settled_at"))
                ),
                driverId
        );
    }

    private static String apiPayoutStatus(String status) {
        return "INITIATED".equals(status) ? "PENDING" : "PROCESSED".equals(status) ? "SUCCESSFUL" : status;
    }

    public static String normalizePeriod(String period) {
        if (period == null || period.isBlank()) {
            return "all";
        }
        String normalized = period.trim().toLowerCase(Locale.ROOT);
        if (!VALID_PERIODS.contains(normalized)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PERIOD",
                    "Period must be one of: today, week, month, all."
            );
        }
        return normalized;
    }

    public static String normalizeEntryType(String entryType) {
        if (entryType == null || entryType.isBlank()) {
            return "ALL";
        }
        String normalized = entryType.trim().toUpperCase(Locale.ROOT);
        if (!VALID_ENTRY_TYPES.contains(normalized)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ENTRY_TYPE",
                    "Unsupported earning entryType: " + entryType
            );
        }
        return normalized;
    }

    public static Instant periodCutoff(String period, Instant now) {
        String normalized = normalizePeriod(period);
        return switch (normalized) {
            case "today" -> now.minus(Duration.ofHours(24));
            case "week" -> now.minus(Duration.ofDays(7));
            case "month" -> now.minus(Duration.ofDays(30));
            default -> null;
        };
    }

    public static DriverEarningsSummaryDto summarizeLedger(
            List<DriverEarningEntryDto> entries,
            BigDecimal cashDueInr,
            BigDecimal cashDueLimitInr,
            boolean cashJobsBlocked
    ) {
        BigDecimal grossTripPayouts = BigDecimal.ZERO;
        BigDecimal platformCommission = BigDecimal.ZERO;
        BigDecimal bonusesAndAdjustments = BigDecimal.ZERO;
        BigDecimal penalties = BigDecimal.ZERO;
        BigDecimal withdrawals = BigDecimal.ZERO;
        BigDecimal settled = BigDecimal.ZERO;
        BigDecimal pendingSettlement = BigDecimal.ZERO;

        for (DriverEarningEntryDto entry : entries) {
            BigDecimal amount = entry.amountInr() != null ? entry.amountInr() : BigDecimal.ZERO;
            String type = entry.entryType() != null ? entry.entryType() : "";

            switch (type) {
                case "TRIP_PAYOUT" -> grossTripPayouts = grossTripPayouts.add(amount);
                case "PLATFORM_COMMISSION" -> platformCommission = platformCommission.add(amount);
                case "BONUS", "ADJUSTMENT" -> bonusesAndAdjustments = bonusesAndAdjustments.add(amount);
                case "PENALTY" -> penalties = penalties.add(amount);
                case "WITHDRAWAL" -> withdrawals = withdrawals.add(amount);
                default -> {
                    // Ignore unknown defensive types
                }
            }

            if (!"WITHDRAWAL".equals(type)) {
                if (entry.settledAt() != null) {
                    settled = settled.add(amount);
                } else {
                    pendingSettlement = pendingSettlement.add(amount);
                }
            }
        }

        BigDecimal netEarnings = grossTripPayouts
                .add(platformCommission)
                .add(bonusesAndAdjustments)
                .add(penalties);

        return new DriverEarningsSummaryDto(
                "INR",
                scale2(grossTripPayouts),
                scale2(platformCommission),
                scale2(bonusesAndAdjustments),
                scale2(penalties),
                scale2(withdrawals),
                scale2(netEarnings),
                scale2(settled),
                scale2(pendingSettlement),
                entries.size(),
                scale2(cashDueInr),
                scale2(cashDueLimitInr != null ? cashDueLimitInr : new BigDecimal("1500.00")),
                cashJobsBlocked
        );
    }

    private List<DriverEarningEntryDto> queryLedgerEntries(UUID driverId, String period, String entryType) {
        String normalizedPeriod = normalizePeriod(period);
        String normalizedType = normalizeEntryType(entryType);
        Instant cutoff = periodCutoff(normalizedPeriod, Instant.now());

        StringBuilder sql = new StringBuilder(
                "SELECT de.id, de.driver_id, de.booking_id, b.booking_number, de.entry_type::TEXT AS entry_type, " +
                        "de.amount_inr, de.currency, de.description, de.settled_at, de.created_at " +
                        "FROM public.driver_earnings de " +
                        "LEFT JOIN public.bookings b ON b.id = de.booking_id " +
                        "WHERE de.driver_id = ?"
        );
        List<Object> params = new ArrayList<>();
        params.add(driverId);

        if (!"ALL".equals(normalizedType)) {
            sql.append(" AND de.entry_type = ?::public.earning_entry_type");
            params.add(normalizedType);
        }
        if (cutoff != null) {
            sql.append(" AND de.created_at >= ?");
            params.add(Timestamp.from(cutoff));
        }
        sql.append(" ORDER BY de.created_at DESC");

        return jdbc.query(sql.toString(), this::mapEarningEntry, params.toArray());
    }

    private DriverCashStateRow loadDriverCashState(UUID userId) {
        List<DriverCashStateRow> rows = jdbc.query(
                "SELECT id, cash_due_inr, cash_due_limit_inr, cash_jobs_blocked " +
                        "FROM public.driver_profiles WHERE user_id = ?",
                (rs, i) -> new DriverCashStateRow(
                        rs.getObject("id", UUID.class),
                        rs.getBigDecimal("cash_due_inr"),
                        rs.getBigDecimal("cash_due_limit_inr"),
                        rs.getBoolean("cash_jobs_blocked")
                ),
                userId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        return rows.getFirst();
    }

    private DriverEarningEntryDto mapEarningEntry(ResultSet rs, int rowNum) throws SQLException {
        return new DriverEarningEntryDto(
                rs.getObject("id", UUID.class),
                rs.getObject("driver_id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("entry_type"),
                rs.getBigDecimal("amount_inr"),
                rs.getString("currency"),
                rs.getString("description"),
                toInstant(rs.getTimestamp("settled_at")),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private static BigDecimal scale2(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record DriverCashStateRow(
            UUID driverId,
            BigDecimal cashDueInr,
            BigDecimal cashDueLimitInr,
            boolean cashJobsBlocked
    ) {
    }
}
