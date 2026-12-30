package com.logistics.platform.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminOpsDtos.SystemHealthDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.TimeSeriesPointDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSettingRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpsertPricingRuleRequest;
import com.logistics.platform.common.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for Super Admin operations safety guards, masking, CSV sanitization,
 * report granularity aggregation, and unconfigured fallback honesty.
 */
class AdminOperationsServiceUnitTest {

    @Test
    void unconfiguredServiceFailsHonestlyWith503AndReturnsSafeHealthFlags() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("app.integrations.razorpay.key-id", "rzp_test_dummy")
                .withProperty("app.integrations.razorpay.key-secret", "secret_must_never_leak");
        UnconfiguredAdminOperationsService service = new UnconfiguredAdminOperationsService(env);

        assertThatThrownBy(() -> service.getDashboardOverview(14))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(api.getErrorCode()).isEqualTo("DATABASE_NOT_CONFIGURED");
                });

        SystemHealthDto health = service.getSystemHealth();
        assertThat(health.databaseConnected()).isFalse();
        assertThat(health.integrations()).isNotEmpty();
        // Verify no secret value ever appears in integration notes or status
        assertThat(health.integrations().toString()).doesNotContain("secret_must_never_leak");
        assertThat(health.integrations().toString()).doesNotContain("rzp_test_dummy");
        assertThat(health.integrations())
                .anySatisfy(i -> {
                    assertThat(i.key()).isEqualTo("payouts");
                    assertThat(i.configured()).isFalse();
                    assertThat(i.status()).isEqualTo("MANUAL_ONLY");
                });
    }

    @Test
    void adminCannotModifyOwnRoleOrSuspendSelf() {
        PostgresAdminOperationsService service = new PostgresAdminOperationsService(
                mock(DataSource.class), new ObjectMapper(), new MockEnvironment());
        UUID adminId = UUID.randomUUID();

        assertThatThrownBy(() -> service.updateUserRole(adminId, "SUPER_ADMIN", "self promote attempt", adminId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(api.getErrorCode()).isEqualTo("SELF_ROLE_MODIFICATION_FORBIDDEN");
                });

        assertThatThrownBy(() -> service.updateUserStatus(adminId, "SUSPENDED", "self suspend attempt", adminId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(api.getErrorCode()).isEqualTo("SELF_SUSPENSION_FORBIDDEN");
                });
    }

    @Test
    void secretKeysAndNonTwoWheelerCategoriesAreBlocked() {
        PostgresAdminOperationsService service = new PostgresAdminOperationsService(
                mock(DataSource.class), new ObjectMapper(), new MockEnvironment());
        UUID adminId = UUID.randomUUID();

        assertThatThrownBy(() -> service.updateSetting("razorpay_secret_key",
                new UpdateSettingRequest("{\"v\":\"bad\"}", "bad", false, "testing block"), adminId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("FORBIDDEN_SETTING_KEY"));

        assertThatThrownBy(() -> service.updateSetting("support_phone",
                new UpdateSettingRequest("{not-valid-json", "bad json", false, "testing json validation"), adminId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("INVALID_JSON_VALUE"));

        UpsertPricingRuleRequest truckReq = new UpsertPricingRuleRequest(
                null, "MINI_TRUCK", new BigDecimal("100"), new BigDecimal("2"),
                new BigDecimal("20"), new BigDecimal("3"), new BigDecimal("100"),
                new BigDecimal("1.5"), new BigDecimal("15"), new BigDecimal("18"),
                null, null, true, "disallowed truck test"
        );
        assertThatThrownBy(() -> service.createPricingRule(truckReq, adminId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("UNSUPPORTED_VEHICLE_CATEGORY"));
    }

    @Test
    void masksPhoneAndUpiAndNeutralizesCsvFormulaInjection() {
        assertThat(PostgresAdminOperationsService.maskPhone("+919876543210")).isEqualTo("******3210");
        assertThat(PostgresAdminOperationsService.maskPhone("123")).isEqualTo("****");
        assertThat(PostgresAdminOperationsService.maskUpi("ramesh@ybl")).isEqualTo("ra***@ybl");
        assertThat(PostgresAdminOperationsService.csv("=SUM(A1:A2)")).isEqualTo("\"'=SUM(A1:A2)\"");
        assertThat(PostgresAdminOperationsService.csv("He said \"hi\"")).isEqualTo("\"He said \"\"hi\"\"\"");
    }

    @Test
    void aggregatesDailySeriesIntoWeeklyAndMonthlyBuckets() {
        List<TimeSeriesPointDto> daily = List.of(
                new TimeSeriesPointDto("2026-12-01", 2, 1, 1, new BigDecimal("100.00"), 1, 3),
                new TimeSeriesPointDto("2026-12-02", 3, 2, 0, new BigDecimal("250.50"), 2, 5),
                new TimeSeriesPointDto("2026-12-10", 4, 4, 0, new BigDecimal("400.00"), 1, 4)
        );

        List<TimeSeriesPointDto> monthly = PostgresAdminOperationsService.aggregateSeriesForTest(daily, "MONTHLY");
        assertThat(monthly).hasSize(1);
        assertThat(monthly.getFirst().label()).isEqualTo("2026-12");
        assertThat(monthly.getFirst().bookings()).isEqualTo(9);
        assertThat(monthly.getFirst().completed()).isEqualTo(7);
        assertThat(monthly.getFirst().revenueInr()).isEqualByComparingTo("750.50");
        assertThat(monthly.getFirst().activeAgents()).isEqualTo(5);

        List<TimeSeriesPointDto> weekly = PostgresAdminOperationsService.aggregateSeriesForTest(daily, "WEEKLY");
        assertThat(weekly).hasSize(2);
        assertThat(weekly.getFirst().label()).isEqualTo("2026-11-30"); // Monday of Dec 1–2 week
        assertThat(weekly.getFirst().bookings()).isEqualTo(5);
        assertThat(weekly.get(1).label()).isEqualTo("2026-12-07"); // Monday of Dec 10 week
        assertThat(weekly.get(1).bookings()).isEqualTo(4);
    }
}
