package com.logistics.platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class PushSubscriptionControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pushEndpointsRejectUnauthenticatedRequestsWith401() throws Exception {
        mockMvc.perform(get("/api/v1/notifications/push/vapid-public-key"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/notifications/push/status"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/notifications/push/subscribe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"https://push.example/1\",\"keys\":{\"p256dh\":\"a\",\"auth\":\"b\"}}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/v1/notifications/push/unsubscribe"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/v1/notifications/push/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pushEnabled\":false}"))
                .andExpect(status().isUnauthorized());
    }
}
