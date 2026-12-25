package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class TwoWheelerCategoryTest {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"MOTORCYCLE", "motorcycle", " SCOOTER ", "ELECTRIC_TWO_WHEELER", "electric_two_wheeler"})
    void allowsOnlyTwoWheelerCategories(String code) {
        assertTrue(TwoWheelerCategory.isAllowed(code));
        assertEquals(code.trim().toUpperCase(), TwoWheelerCategory.requireAllowed(code).name());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "THREE_WHEELER",
            "AUTO_RICKSHAW",
            "TEMPO",
            "MINI_TRUCK_7FT",
            "MINI_TRUCK_8FT",
            "PICKUP_14FT",
            "TRUCK",
            "HEAVY_VEHICLE",
            ""
    })
    void rejectsNonTwoWheelerCategories(String code) {
        assertFalse(TwoWheelerCategory.isAllowed(code));
        ApiException ex = assertThrows(ApiException.class, () -> TwoWheelerCategory.requireAllowed(code));
        assertEquals(TwoWheelerCategory.ERROR_CODE, ex.getErrorCode());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void adminVehiclesEndpointRejectsMiniTruckFilter() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicles")
                        .param("category", "MINI_TRUCK_7FT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value(TwoWheelerCategory.ERROR_CODE));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void adminVehiclesEndpointRejectsThreeWheelerFilter() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicles")
                        .param("category", "THREE_WHEELER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value(TwoWheelerCategory.ERROR_CODE));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void adminVehiclesEndpointAcceptsScooterFilterAndReachesService() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicles")
                        .param("category", "SCOOTER"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));
    }
}
