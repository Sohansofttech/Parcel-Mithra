package com.logistics.platform.dispatch.config;

import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.dispatch.service.PostgresDispatchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Periodically expires unanswered {@code OFFERED} driver assignments and triggers
 * next-candidate dispatch when database connectivity is active.
 */
@Configuration
@EnableScheduling
@Profile({"dev-db", "prod"})
@ConditionalOnProperty(
        prefix = "parcelmithra.dispatch.expiry-scheduler",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class DispatchExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(DispatchExpiryScheduler.class);

    private final DispatchService dispatchService;

    public DispatchExpiryScheduler(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @Scheduled(
            initialDelayString = "${parcelmithra.dispatch.expiry-scheduler.initial-delay-ms:15000}",
            fixedDelayString = "${parcelmithra.dispatch.expiry-scheduler.fixed-delay-ms:15000}"
    )
    public void sweepExpiredOffers() {
        if (!(dispatchService instanceof PostgresDispatchService)) {
            return;
        }
        try {
            int expired = dispatchService.expireStaleOffers();
            if (expired > 0) {
                log.info("Expired {} stale driver offer(s) and evaluated next candidates.", expired);
            }
        } catch (DataAccessException ex) {
            log.warn("Skipped scheduled offer expiry sweep due to database error: {}",
                    ex.getMostSpecificCause().getMessage());
        }
    }
}
