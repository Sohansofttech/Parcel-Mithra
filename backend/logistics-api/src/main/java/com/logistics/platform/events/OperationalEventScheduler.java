package com.logistics.platform.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Keeps authenticated Super Admin SSE streams alive across proxies (Render/Cloudflare)
 * and retries any failed/pending operational events from the durable outbox.
 */
@Component
public class OperationalEventScheduler {

    private static final Logger log = LoggerFactory.getLogger(OperationalEventScheduler.class);

    private final AdminRealtimeHub realtimeHub;
    private final OperationalEventService eventService;

    public OperationalEventScheduler(AdminRealtimeHub realtimeHub, OperationalEventService eventService) {
        this.realtimeHub = realtimeHub;
        this.eventService = eventService;
    }

    @Scheduled(fixedDelay = 25_000L, initialDelay = 25_000L)
    public void sendSseHeartbeat() {
        if (realtimeHub.connectedAdminCount() > 0) {
            realtimeHub.sendHeartbeat();
        }
    }

    @Scheduled(fixedDelay = 60_000L, initialDelay = 30_000L)
    public void retryFailedOperationalEvents() {
        try {
            int retried = eventService.retryPendingEvents();
            if (retried > 0) {
                log.info("Retried {} pending/failed operational event(s).", retried);
            }
        } catch (Exception ex) {
            log.debug("Operational event retry sweep skipped: {}", ex.getMessage());
        }
    }
}
