package com.logistics.platform.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe Server-Sent Events (SSE) hub strictly scoped to authenticated SUPER_ADMIN users.
 * Works identically for Supabase Auth JWTs and HS256 mobile_otp JWTs via Authorization Bearer headers.
 */
@Component
public class AdminRealtimeHub {

    private static final Logger log = LoggerFactory.getLogger(AdminRealtimeHub.class);
    private static final long EMITTER_TIMEOUT_MS = 5 * 60 * 1000L;
    private static final int MAX_EMITTERS_PER_ADMIN = 5;

    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> emittersByAdmin = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID adminUserId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> list = emittersByAdmin.computeIfAbsent(
                adminUserId, ignored -> new CopyOnWriteArrayList<>()
        );
        while (list.size() >= MAX_EMITTERS_PER_ADMIN) {
            SseEmitter oldest = list.remove(0);
            try {
                oldest.complete();
            } catch (Exception ignored) {
                // Already closed
            }
        }
        list.add(emitter);

        Runnable cleanup = () -> removeEmitter(adminUserId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "connected", "timestamp", Instant.now().toString())));
        } catch (IOException ex) {
            removeEmitter(adminUserId, emitter);
        }
        return emitter;
    }

    public void publishToAdmin(UUID adminUserId, String eventName, Object payload) {
        List<SseEmitter> list = emittersByAdmin.get(adminUserId);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (Exception ex) {
                log.debug("Removing inactive SSE emitter for admin {}", adminUserId);
                removeEmitter(adminUserId, emitter);
            }
        }
    }

    public void broadcastDashboardRefresh(String category, String eventType) {
        Map<String, Object> payload = Map.of(
                "category", category != null ? category : "SYSTEM_ALERTS",
                "eventType", eventType != null ? eventType : "REFRESH",
                "timestamp", Instant.now().toString()
        );
        for (UUID adminUserId : List.copyOf(emittersByAdmin.keySet())) {
            publishToAdmin(adminUserId, "dashboard-refresh", payload);
        }
    }

    public void sendHeartbeat() {
        for (Map.Entry<UUID, CopyOnWriteArrayList<SseEmitter>> entry : emittersByAdmin.entrySet()) {
            UUID adminUserId = entry.getKey();
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.send(SseEmitter.event().comment("keepalive"));
                } catch (Exception ex) {
                    removeEmitter(adminUserId, emitter);
                }
            }
        }
    }

    public int connectedAdminCount() {
        return emittersByAdmin.size();
    }

    private void removeEmitter(UUID adminUserId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emittersByAdmin.get(adminUserId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emittersByAdmin.remove(adminUserId, list);
            }
        }
    }
}
