package com.logistics.platform.admin.service;

import com.logistics.platform.admin.dto.AdminFinanceDtos.*;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AdminFinanceService {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbc;

    public AdminFinanceService(ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbc = jdbcProvider.getIfAvailable();
    }

    @Transactional(readOnly = true)
    public PageResponse<CodDriverDto> listCodDrivers(String search, int page, int size) {
        requireConfigured();
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        String term = search == null ? "" : search.trim();
        String filter = " WHERE (? = '' OR p.full_name ILIKE ? OR RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''), '\\D', '', 'g'), 4) ILIKE ?)";
        String like = "%" + term + "%";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM public.driver_profiles dp JOIN public.profiles p ON p.id=dp.user_id" + filter,
                Long.class, term, like, like);
        List<CodDriverDto> rows = jdbc.query(
                "SELECT dp.id, p.full_name, ('******' || RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''), '\\D', '', 'g'), 4)) AS phone_masked, " +
                "COALESCE((SELECT SUM(dpod.cash_collected_inr) FROM public.delivery_proofs dpod WHERE dpod.driver_id=dp.id AND dpod.cash_collected_confirmed),0) AS collected, " +
                "COALESCE((SELECT SUM(ABS(de.amount_inr)) FROM public.driver_earnings de WHERE de.driver_id=dp.id AND de.entry_type='PLATFORM_COMMISSION'),0) AS commission, " +
                "COALESCE((SELECT SUM(s.amount_inr) FROM public.driver_cod_settlements s WHERE s.driver_id=dp.id),0) AS settled, " +
                "dp.cash_due_inr, dp.cash_jobs_blocked, dp.cash_block_reason FROM public.driver_profiles dp " +
                "JOIN public.profiles p ON p.id=dp.user_id" + filter + " ORDER BY dp.cash_due_inr DESC, p.full_name LIMIT ? OFFSET ?",
                this::mapCodDriver, term, like, like, safeSize, safePage * safeSize);
        return page(rows, safePage, safeSize, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public List<CodSettlementDto> listSettlements(UUID driverId) {
        requireConfigured();
        requireDriver(driverId);
        return jdbc.query("SELECT id, driver_id, amount_inr, reference_number, reason, verified_by, settled_at " +
                        "FROM public.driver_cod_settlements WHERE driver_id=? ORDER BY settled_at DESC",
                this::mapSettlement, driverId);
    }

    @Transactional(readOnly = true)
    public DriverCodOverviewDto getDriverCodOverview(UUID userId) {
        requireConfigured();
        List<CodDriverDto> rows = jdbc.query(
                "SELECT dp.id,p.full_name,('******'||RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''),'\\D','','g'),4)) AS phone_masked, " +
                "COALESCE((SELECT SUM(dpod.cash_collected_inr) FROM public.delivery_proofs dpod WHERE dpod.driver_id=dp.id AND dpod.cash_collected_confirmed),0) AS collected, " +
                "COALESCE((SELECT SUM(ABS(de.amount_inr)) FROM public.driver_earnings de WHERE de.driver_id=dp.id AND de.entry_type='PLATFORM_COMMISSION'),0) AS commission, " +
                "COALESCE((SELECT SUM(s.amount_inr) FROM public.driver_cod_settlements s WHERE s.driver_id=dp.id),0) AS settled, " +
                "dp.cash_due_inr,dp.cash_jobs_blocked,dp.cash_block_reason FROM public.driver_profiles dp " +
                "JOIN public.profiles p ON p.id=dp.user_id WHERE dp.user_id=?", this::mapCodDriver, userId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Driver profile not found.");
        UUID driverId=rows.getFirst().driverId();
        List<CodCollectionDto> collections=jdbc.query("SELECT b.id,b.booking_number,dp.cash_collected_inr,dp.delivered_at FROM public.delivery_proofs dp JOIN public.bookings b ON b.id=dp.booking_id WHERE dp.driver_id=? AND dp.cash_collected_confirmed ORDER BY dp.delivered_at DESC",
                (rs,i)->new CodCollectionDto(rs.getObject(1,UUID.class),rs.getString(2),rs.getBigDecimal(3),instant(rs.getTimestamp(4))),driverId);
        return new DriverCodOverviewDto(rows.getFirst(),collections,listSettlements(driverId));
    }

    @Transactional
    public CodSettlementDto recordSettlement(UUID driverId, CodSettlementRequest request, UUID adminId) {
        requireConfigured();
        List<BigDecimal> dueRows = jdbc.query("SELECT cash_due_inr FROM public.driver_profiles WHERE id=? FOR UPDATE",
                (rs, i) -> rs.getBigDecimal(1), driverId);
        if (dueRows.isEmpty()) throw new ResourceNotFoundException("Driver profile not found.");
        BigDecimal due = dueRows.getFirst();
        BigDecimal amount = request.amountInr().setScale(2, java.math.RoundingMode.HALF_UP);
        if (amount.compareTo(due) > 0) throw new ApiException(HttpStatus.CONFLICT, "SETTLEMENT_EXCEEDS_DUE", "Settlement amount cannot exceed outstanding COD dues.");
        try {
            CodSettlementDto saved = jdbc.queryForObject(
                    "INSERT INTO public.driver_cod_settlements(driver_id,amount_inr,reference_number,reason,verified_by) " +
                    "VALUES (?,?,?,?,?) RETURNING id,driver_id,amount_inr,reference_number,reason,verified_by,settled_at",
                    this::mapSettlement, driverId, amount, request.referenceNumber().trim(), request.reason().trim(), adminId);
            if (saved == null) throw new IllegalStateException("Settlement insert returned no row.");
            jdbc.update("UPDATE public.driver_profiles SET cash_due_inr=cash_due_inr-? WHERE id=?", amount, driverId);
            audit(adminId, "RECORD_COD_SETTLEMENT", "DRIVER_COD", driverId,
                    request.reason().trim(), "{\"amountInr\":" + amount + ",\"referenceNumber\":\"" + safeJson(request.referenceNumber()) + "\"}");
            com.logistics.platform.events.OperationalEventService.emit(
                    jdbc,
                    com.logistics.platform.events.OperationalEventRequest.info(
                            "cod:settlement:" + saved.id(),
                            "COD_SETTLEMENT_RECORDED",
                            com.logistics.platform.events.AdminEventCategory.COD,
                            adminId,
                            "SUPER_ADMIN",
                            null,
                            "COD",
                            driverId,
                            "COD Settlement Recorded — INR " + amount,
                            "Verified COD settlement (" + request.referenceNumber().trim() + ") for driver " + driverId + ".",
                            "/super-admin/payouts",
                            java.util.Map.of("driverId", driverId.toString(), "amountInr", amount.toPlainString())
                    )
            );
            return saved;
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_SETTLEMENT_REFERENCE", "Settlement reference has already been recorded.");
        }
    }

    @Transactional
    public CodDriverDto setCodAccess(UUID driverId, CodAccessRequest request, UUID adminId) {
        requireConfigured();
        List<CodDriverDto> rows = jdbc.query("SELECT dp.id,p.full_name,('******'||RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''),'\\D','','g'),4)) AS phone_masked, " +
                "0::NUMERIC AS collected,0::NUMERIC AS commission,COALESCE((SELECT SUM(s.amount_inr) FROM public.driver_cod_settlements s WHERE s.driver_id=dp.id),0) AS settled, " +
                "dp.cash_due_inr,dp.cash_jobs_blocked,dp.cash_block_reason FROM public.driver_profiles dp JOIN public.profiles p ON p.id=dp.user_id WHERE dp.id=? FOR UPDATE OF dp",
                this::mapCodDriver, driverId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Driver profile not found.");
        CodDriverDto current = rows.getFirst();
        if (!request.blocked() && current.outstandingInr().compareTo(BigDecimal.ZERO) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "COD_DUES_OUTSTANDING", "Outstanding COD dues must be settled before unblocking COD jobs.");
        }
        if (!request.blocked()) {
            Boolean eligible = jdbc.queryForObject("SELECT (is_active AND kyc_status='APPROVED'::public.kyc_status) FROM public.driver_profiles WHERE id=?", Boolean.class, driverId);
            if (!Boolean.TRUE.equals(eligible)) throw new ApiException(HttpStatus.CONFLICT, "DRIVER_NOT_ELIGIBLE", "Only active, KYC-approved drivers can be unblocked for COD jobs.");
        }
        jdbc.update("UPDATE public.driver_profiles SET cash_jobs_blocked=?, cash_block_reason=?, cash_blocked_at=CASE WHEN ? THEN NOW() ELSE NULL END, cash_blocked_by=? WHERE id=?",
                request.blocked(), request.blocked() ? request.reason().trim() : null, request.blocked(), adminId, driverId);
        audit(adminId, request.blocked() ? "BLOCK_COD_ACCESS" : "UNBLOCK_COD_ACCESS", "DRIVER_COD", driverId,
                request.reason().trim(), "{\"blocked\":" + request.blocked() + "}");
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "cod:access:" + driverId + ":" + request.blocked() + ":" + System.currentTimeMillis(),
                        request.blocked() ? "DRIVER_COD_BLOCKED" : "DRIVER_COD_UNBLOCKED",
                        com.logistics.platform.events.AdminEventCategory.SYSTEM_ALERTS,
                        request.blocked() ? "WARNING" : "INFO",
                        adminId,
                        "SUPER_ADMIN",
                        null,
                        "DRIVER",
                        driverId,
                        request.blocked() ? "Driver COD Access Blocked" : "Driver COD Access Restored",
                        request.reason().trim(),
                        "/super-admin/payouts",
                        java.util.Map.of("driverId", driverId.toString(), "blocked", request.blocked())
                )
        );
        return jdbc.queryForObject("SELECT dp.id,p.full_name,('******'||RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''),'\\D','','g'),4)) AS phone_masked, " +
                "0::NUMERIC AS collected,0::NUMERIC AS commission,COALESCE((SELECT SUM(s.amount_inr) FROM public.driver_cod_settlements s WHERE s.driver_id=dp.id),0) AS settled, " +
                "dp.cash_due_inr,dp.cash_jobs_blocked,dp.cash_block_reason FROM public.driver_profiles dp JOIN public.profiles p ON p.id=dp.user_id WHERE dp.id=?",
                this::mapCodDriver, driverId);
    }

    @Transactional(readOnly = true)
    public PageResponse<BankAccountDto> listBankAccounts(String status, String search, int page, int size) {
        requireConfigured();
        int safePage = Math.max(0, page), safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!normalized.isEmpty() && !List.of("PENDING", "APPROVED", "REJECTED").contains(normalized)) throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_BANK_STATUS","Unsupported bank review status.");
        String term = search == null ? "" : search.trim(), like = "%" + (search == null ? "" : search.trim()) + "%";
        String where = " WHERE (?='' OR ba.verification_status::TEXT=?) AND (?='' OR p.full_name ILIKE ? OR RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''),'\\D','','g'),4) ILIKE ?)";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM public.driver_bank_accounts ba JOIN public.driver_profiles dp ON dp.id=ba.driver_id JOIN public.profiles p ON p.id=dp.user_id"+where,
                Long.class,normalized,normalized,term,like,like);
        List<BankAccountDto> rows = jdbc.query("SELECT dp.id,p.full_name,('******'||RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''),'\\D','','g'),4)) AS phone_masked, " +
                "ba.account_holder_name,ba.bank_name,ba.account_number_masked,ba.ifsc_code,ba.upi_id,ba.verification_status::TEXT,ba.rejection_reason,ba.reviewed_at,ba.reviewed_by " +
                "FROM public.driver_bank_accounts ba JOIN public.driver_profiles dp ON dp.id=ba.driver_id JOIN public.profiles p ON p.id=dp.user_id"+where+" ORDER BY ba.updated_at DESC LIMIT ? OFFSET ?",
                this::mapBank,normalized,normalized,term,like,like,safeSize,safePage*safeSize);
        return page(rows,safePage,safeSize,total == null ? 0 : total);
    }

    @Transactional
    public BankAccountDto reviewBankAccount(UUID driverId, BankReviewRequest request, UUID adminId) {
        requireConfigured();
        String status=request.status().trim().toUpperCase(Locale.ROOT), reason=request.reason()==null?null:request.reason().trim();
        if ("REJECTED".equals(status) && (reason==null || reason.length()<5)) throw new ApiException(HttpStatus.BAD_REQUEST,"REJECTION_REASON_REQUIRED","Bank rejection requires a reason of at least 5 characters.");
        List<UUID> account = jdbc.query("SELECT id FROM public.driver_bank_accounts WHERE driver_id=? FOR UPDATE",(rs,i)->rs.getObject(1,UUID.class),driverId);
        if(account.isEmpty()) throw new ResourceNotFoundException("Driver bank account not found.");
        jdbc.update("UPDATE public.driver_bank_accounts SET verification_status=?::public.kyc_status,rejection_reason=?,reviewed_by=?,reviewed_at=NOW() WHERE driver_id=?",
                status,"REJECTED".equals(status)?reason:null,adminId,driverId);
        audit(adminId,"REVIEW_DRIVER_BANK_ACCOUNT","DRIVER_BANK_ACCOUNT",driverId,reason==null?"Bank account approved":reason,"{\"status\":\""+status+"\"}");
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "bank:reviewed:" + driverId + ":" + status + ":" + System.currentTimeMillis(),
                        "BANK_ACCOUNT_" + status,
                        com.logistics.platform.events.AdminEventCategory.PAYOUTS,
                        "REJECTED".equals(status) ? "WARNING" : "INFO",
                        adminId,
                        "SUPER_ADMIN",
                        null,
                        "BANK_ACCOUNT",
                        driverId,
                        "Bank Account " + status,
                        "Driver " + driverId + " bank account marked " + status + (reason != null ? ". Reason: " + reason : "."),
                        "/super-admin/payouts",
                        java.util.Map.of("driverId", driverId.toString(), "status", status)
                )
        );
        return jdbc.queryForObject("SELECT dp.id,p.full_name,('******'||RIGHT(REGEXP_REPLACE(COALESCE(p.phone,''),'\\D','','g'),4)) AS phone_masked,ba.account_holder_name,ba.bank_name,ba.account_number_masked,ba.ifsc_code,ba.upi_id,ba.verification_status::TEXT,ba.rejection_reason,ba.reviewed_at,ba.reviewed_by FROM public.driver_bank_accounts ba JOIN public.driver_profiles dp ON dp.id=ba.driver_id JOIN public.profiles p ON p.id=dp.user_id WHERE ba.driver_id=?",this::mapBank,driverId);
    }

    @Transactional
    public PayoutDto createPayout(CreatePayoutRequest request, UUID adminId) {
        requireConfigured();
        List<PayoutDriverRow> rows=jdbc.query("SELECT dp.id,COALESCE(ba.account_number_masked,''),COALESCE(ba.ifsc_code,''),COALESCE(ba.verification_status::TEXT,'') " +
                "FROM public.driver_profiles dp LEFT JOIN public.driver_bank_accounts ba ON ba.driver_id=dp.id WHERE dp.id=? FOR UPDATE OF dp",
                (rs,i)->new PayoutDriverRow(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4)),request.driverId());
        if(rows.isEmpty()) throw new ResourceNotFoundException("Driver profile not found.");
        PayoutDriverRow driver=rows.getFirst();
        if(!"APPROVED".equals(driver.bankStatus())) throw new ApiException(HttpStatus.CONFLICT,"BANK_NOT_APPROVED","Payout requires an approved bank account.");
        BigDecimal available=jdbc.queryForObject("SELECT COALESCE(SUM(amount_inr),0) FROM public.driver_earnings WHERE driver_id=? AND settled_at IS NULL AND entry_type IN ('TRIP_PAYOUT','BONUS','ADJUSTMENT')",BigDecimal.class,driver.id());
        BigDecimal reserved=jdbc.queryForObject("SELECT COALESCE(SUM(amount_inr),0) FROM public.driver_payouts WHERE driver_id=? AND status IN ('INITIATED','PROCESSING','PROCESSED')",BigDecimal.class,driver.id());
        BigDecimal eligible=(available==null?BigDecimal.ZERO:available).subtract(reserved==null?BigDecimal.ZERO:reserved);
        BigDecimal amount=request.amountInr().setScale(2,java.math.RoundingMode.HALF_UP);
        if(amount.compareTo(eligible)>0) throw new ApiException(HttpStatus.CONFLICT,"PAYOUT_EXCEEDS_ELIGIBLE_EARNINGS","Payout amount exceeds available eligible earnings.");
        try {
            PayoutDto payout=jdbc.queryForObject("INSERT INTO public.driver_payouts(driver_id,reference_number,amount_inr,bank_account_masked,ifsc_code,status,initiated_by) VALUES(?,?,?,?,?,'INITIATED',?) RETURNING id,driver_id,reference_number,amount_inr,bank_account_masked,ifsc_code,status,external_transfer_reference,failure_reason,initiated_at,settled_at",
                    this::mapPayout,driver.id(),request.referenceNumber().trim(),amount,driver.maskedAccount(),driver.ifsc(),adminId);
            if(payout==null) throw new IllegalStateException("Payout insert returned no row.");
            audit(adminId,"CREATE_DRIVER_PAYOUT","DRIVER_PAYOUT",payout.id(),"Payout record created; external transfer not yet confirmed","{\"amountInr\":"+amount+"}");
            com.logistics.platform.events.OperationalEventService.emit(
                    jdbc,
                    com.logistics.platform.events.OperationalEventRequest.info(
                            "payout:created:" + payout.id(),
                            "PAYOUT_INITIATED",
                            com.logistics.platform.events.AdminEventCategory.PAYOUTS,
                            adminId,
                            "SUPER_ADMIN",
                            null,
                            "PAYOUT",
                            payout.id(),
                            "Payout Initiated — INR " + amount,
                            "Payout record " + request.referenceNumber().trim() + " initiated for driver " + driver.id() + ".",
                            "/super-admin/payouts",
                            java.util.Map.of("payoutId", payout.id().toString(), "driverId", driver.id().toString(), "amountInr", amount.toPlainString())
                    )
            );
            return payout;
        } catch(DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT,"DUPLICATE_PAYOUT_REFERENCE","Payout reference already exists.");
        }
    }

    @Transactional
    public PayoutDto updatePayout(UUID payoutId, UpdatePayoutRequest request, UUID adminId) {
        requireConfigured();
        String status=request.status().trim().toUpperCase(Locale.ROOT);
        status = "SUCCESSFUL".equals(status) ? "PROCESSED" : status;
        String transfer=request.externalTransferReference()==null?null:request.externalTransferReference().trim();
        String failure=request.failureReason()==null?null:request.failureReason().trim();
        if("PROCESSED".equals(status) && (transfer==null || transfer.length()<4)) throw new ApiException(HttpStatus.BAD_REQUEST,"TRANSFER_CONFIRMATION_REQUIRED","A verified external transfer reference is required before marking a payout successful.");
        if("FAILED".equals(status) && (failure==null || failure.length()<5)) throw new ApiException(HttpStatus.BAD_REQUEST,"PAYOUT_FAILURE_REASON_REQUIRED","A failure reason is required.");
        List<String> existing=jdbc.query("SELECT status FROM public.driver_payouts WHERE id=? FOR UPDATE",(rs,i)->rs.getString(1),payoutId);
        if(existing.isEmpty()) throw new ResourceNotFoundException("Payout record not found.");
        if(List.of("PROCESSED","FAILED").contains(existing.getFirst())) throw new ApiException(HttpStatus.CONFLICT,"PAYOUT_TERMINAL","Terminal payout status cannot be changed.");
        try {
            jdbc.update("UPDATE public.driver_payouts SET status=?,external_transfer_reference=?,failure_reason=?,settled_at=CASE WHEN ?='PROCESSED' THEN NOW() ELSE settled_at END WHERE id=?",
                    status,transfer,failure,status,payoutId);
        } catch(DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT,"DUPLICATE_TRANSFER_REFERENCE","External bank transfer reference has already been recorded.");
        }
        audit(adminId,"UPDATE_DRIVER_PAYOUT","DRIVER_PAYOUT",payoutId,failure==null?"Payout status updated":failure,"{\"status\":\""+status+"\"}");
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "payout:status:" + payoutId + ":" + status,
                        "PAYOUT_" + status,
                        com.logistics.platform.events.AdminEventCategory.PAYOUTS,
                        "FAILED".equals(status) ? "WARNING" : "INFO",
                        adminId,
                        "SUPER_ADMIN",
                        null,
                        "PAYOUT",
                        payoutId,
                        "Payout " + apiPayoutStatus(status),
                        "Payout " + payoutId + " moved to " + apiPayoutStatus(status) + (failure != null ? ". Reason: " + failure : "."),
                        "/super-admin/payouts",
                        java.util.Map.of("payoutId", payoutId.toString(), "status", apiPayoutStatus(status))
                )
        );
        return jdbc.queryForObject("SELECT po.id,po.driver_id,p.full_name,po.reference_number,po.amount_inr,po.bank_account_masked,po.ifsc_code,po.status,po.external_transfer_reference,po.failure_reason,po.initiated_at,po.settled_at FROM public.driver_payouts po JOIN public.driver_profiles dp ON dp.id=po.driver_id JOIN public.profiles p ON p.id=dp.user_id WHERE po.id=?",this::mapPayoutWithName,payoutId);
    }

    @Transactional(readOnly = true)
    public PageResponse<PayoutDto> listPayouts(String status, int page, int size) {
        requireConfigured();
        int safePage=Math.max(0,page),safeSize=Math.max(1,Math.min(size,MAX_PAGE_SIZE));
        String normalized=status==null?"":status.trim().toUpperCase(Locale.ROOT);
        normalized = "PENDING".equals(normalized) ? "INITIATED" : "SUCCESSFUL".equals(normalized) ? "PROCESSED" : normalized;
        if(!normalized.isEmpty() && !List.of("INITIATED","PROCESSING","PROCESSED","FAILED").contains(normalized)) throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_PAYOUT_STATUS","Unsupported payout status.");
        Long total=jdbc.queryForObject("SELECT COUNT(*) FROM public.driver_payouts WHERE (?='' OR status=?)",Long.class,normalized,normalized);
        List<PayoutDto> rows=jdbc.query("SELECT po.id,po.driver_id,p.full_name,po.reference_number,po.amount_inr,po.bank_account_masked,po.ifsc_code,po.status,po.external_transfer_reference,po.failure_reason,po.initiated_at,po.settled_at FROM public.driver_payouts po JOIN public.driver_profiles dp ON dp.id=po.driver_id JOIN public.profiles p ON p.id=dp.user_id WHERE (?='' OR po.status=?) ORDER BY po.initiated_at DESC LIMIT ? OFFSET ?",
                this::mapPayoutWithName,normalized,normalized,safeSize,safePage*safeSize);
        return page(rows,safePage,safeSize,total==null?0:total);
    }

    private void requireDriver(UUID id) {
        Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM public.driver_profiles WHERE id=?",Integer.class,id);
        if(count==null || count==0) throw new ResourceNotFoundException("Driver profile not found.");
    }
    private void requireConfigured() {
        if (jdbc == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ADMIN_FINANCE_UNAVAILABLE",
                "Finance workflows require a configured database connection.");
    }
    private void audit(UUID admin,String action,String type,UUID id,String reason,String metadata) {
        jdbc.update("INSERT INTO public.admin_audit_logs(admin_user_id,action,resource_type,resource_id,reason,metadata) VALUES(?,?,?,?,?,?::jsonb)",admin,action,type,id,reason,metadata);
    }
    private String safeJson(String value) { return value.replace("\\","\\\\").replace("\"","\\\""); }
    private CodDriverDto mapCodDriver(ResultSet rs,int i)throws SQLException {
        BigDecimal due=rs.getBigDecimal("cash_due_inr");
        return new CodDriverDto(rs.getObject("id",UUID.class),rs.getString("full_name"),rs.getString("phone_masked"),rs.getBigDecimal("collected"),rs.getBigDecimal("commission"),rs.getBigDecimal("settled"),due,rs.getBoolean("cash_jobs_blocked"),rs.getString("cash_block_reason"));
    }
    private CodSettlementDto mapSettlement(ResultSet rs,int i)throws SQLException { return new CodSettlementDto(rs.getObject("id",UUID.class),rs.getObject("driver_id",UUID.class),rs.getBigDecimal("amount_inr"),rs.getString("reference_number"),rs.getString("reason"),rs.getObject("verified_by",UUID.class),instant(rs.getTimestamp("settled_at"))); }
    private BankAccountDto mapBank(ResultSet rs,int i)throws SQLException { return new BankAccountDto(rs.getObject("id",UUID.class),rs.getString("full_name"),rs.getString("phone_masked"),rs.getString("account_holder_name"),rs.getString("bank_name"),rs.getString("account_number_masked"),rs.getString("ifsc_code"),rs.getString("upi_id"),rs.getString("verification_status"),rs.getString("rejection_reason"),instant(rs.getTimestamp("reviewed_at")),rs.getObject("reviewed_by",UUID.class)); }
    private PayoutDto mapPayout(ResultSet rs,int i)throws SQLException { return mapPayoutFields(rs,null); }
    private PayoutDto mapPayoutWithName(ResultSet rs,int i)throws SQLException { return mapPayoutFields(rs,rs.getString("full_name")); }
    private PayoutDto mapPayoutFields(ResultSet rs,String name)throws SQLException { return new PayoutDto(rs.getObject("id",UUID.class),rs.getObject("driver_id",UUID.class),name,rs.getString("reference_number"),rs.getBigDecimal("amount_inr"),rs.getString("bank_account_masked"),rs.getString("ifsc_code"),apiPayoutStatus(rs.getString("status")),rs.getString("external_transfer_reference"),rs.getString("failure_reason"),instant(rs.getTimestamp("initiated_at")),instant(rs.getTimestamp("settled_at"))); }
    private static String apiPayoutStatus(String status) { return "INITIATED".equals(status) ? "PENDING" : "PROCESSED".equals(status) ? "SUCCESSFUL" : status; }
    private static Instant instant(Timestamp value){return value==null?null:value.toInstant();}
    private static <T> PageResponse<T> page(List<T> rows,int p,int s,long total){int pages=(int)Math.ceil(total/(double)s);return new PageResponse<>(rows,p,s,total,pages,p+1<pages,p>0);}
    private record PayoutDriverRow(UUID id,String maskedAccount,String ifsc,String bankStatus){}
}
