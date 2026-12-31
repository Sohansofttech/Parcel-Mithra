package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.vehicle.dto.TwoWheelerVehicleResponse;
import com.logistics.platform.vehicle.service.TwoWheelerVehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class VehicleControllerTest {

    private static final String VEHICLES_BASE = ApiConstants.API_V1_PREFIX + "/driver/vehicles";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TwoWheelerVehicleService twoWheelerVehicleService;

    @Test
    void unauthenticatedGetVehiclesReturns401() throws Exception {
        mockMvc.perform(get(VEHICLES_BASE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void customerJwtGets403OnVehiclesEndpoint() throws Exception {
        mockMvc.perform(get(VEHICLES_BASE)
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void registerRejectsNonTwoWheelerAndOver50KgPayload() throws Exception {
        UUID userId = UUID.randomUUID();
        String futureDate = LocalDate.now().plusYears(1).toString();

        mockMvc.perform(post(VEHICLES_BASE)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "TWO_WHEELER",
                                  "twoWheelerType": "THREE_WHEELER",
                                  "registrationNumber": "KA03MN4821",
                                  "make": "Piaggio",
                                  "model": "Ape",
                                  "payloadCapacityKg": 25.00,
                                  "lengthFt": 1.6,
                                  "widthFt": 1.3,
                                  "heightFt": 1.4,
                                  "insurancePolicyNumber": "POL-123",
                                  "insuranceExpiryDate": "%s"
                                }
                                """.formatted(futureDate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value(TwoWheelerCategory.ERROR_CODE));

        mockMvc.perform(post(VEHICLES_BASE)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "MINI_TRUCK_7FT",
                                  "twoWheelerType": "SCOOTER",
                                  "registrationNumber": "KA03MN4821",
                                  "make": "Tata",
                                  "model": "Ace",
                                  "payloadCapacityKg": 25.00,
                                  "lengthFt": 1.6,
                                  "widthFt": 1.3,
                                  "heightFt": 1.4,
                                  "insurancePolicyNumber": "POL-123",
                                  "insuranceExpiryDate": "%s"
                                }
                                """.formatted(futureDate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value(TwoWheelerCategory.ERROR_CODE));

        mockMvc.perform(post(VEHICLES_BASE)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "TWO_WHEELER",
                                  "twoWheelerType": "ELECTRIC_TWO_WHEELER",
                                  "registrationNumber": "KA03MN4821",
                                  "make": "Ather",
                                  "model": "450X",
                                  "payloadCapacityKg": 65.00,
                                  "lengthFt": 1.6,
                                  "widthFt": 1.3,
                                  "heightFt": 1.4,
                                  "insurancePolicyNumber": "POL-123",
                                  "insuranceExpiryDate": "%s"
                                }
                                """.formatted(futureDate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void registerTwoWheelerReturns201WithPendingStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        LocalDate expiry = LocalDate.now().plusYears(1);

        when(twoWheelerVehicleService.registerVehicle(eq(userId), any()))
                .thenReturn(new TwoWheelerVehicleResponse(
                        vehicleId,
                        driverId,
                        "TWO_WHEELER",
                        "ELECTRIC_TWO_WHEELER",
                        "KA03MN4821",
                        "Ather",
                        "450X Pro",
                        new BigDecimal("25.00"),
                        new BigDecimal("1.60"),
                        new BigDecimal("1.30"),
                        new BigDecimal("1.40"),
                        null,
                        null,
                        "ACKO-BLR-994120",
                        expiry,
                        "PENDING",
                        null,
                        true
                ));

        mockMvc.perform(post(VEHICLES_BASE)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "TWO_WHEELER",
                                  "twoWheelerType": "ELECTRIC_TWO_WHEELER",
                                  "registrationNumber": "KA03MN4821",
                                  "make": "Ather",
                                  "model": "450X Pro",
                                  "payloadCapacityKg": 25.00,
                                  "lengthFt": 1.6,
                                  "widthFt": 1.3,
                                  "heightFt": 1.4,
                                  "insurancePolicyNumber": "ACKO-BLR-994120",
                                  "insuranceExpiryDate": "%s"
                                }
                                """.formatted(expiry)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(vehicleId.toString()))
                .andExpect(jsonPath("$.data.category").value("TWO_WHEELER"))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"));
    }

    @Test
    void updateRejectsCrossDriverOwnershipWith403() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        LocalDate expiry = LocalDate.now().plusYears(1);

        when(twoWheelerVehicleService.updateVehicle(eq(userId), eq(vehicleId), any()))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "VEHICLE_OWNERSHIP_FORBIDDEN", "Not your vehicle"));

        mockMvc.perform(put(VEHICLES_BASE + "/" + vehicleId)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "TWO_WHEELER",
                                  "twoWheelerType": "SCOOTER",
                                  "registrationNumber": "KA03MN4821",
                                  "make": "Honda",
                                  "model": "Activa 6G",
                                  "payloadCapacityKg": 30.00,
                                  "lengthFt": 1.5,
                                  "widthFt": 1.2,
                                  "heightFt": 1.3,
                                  "insurancePolicyNumber": "POL-999",
                                  "insuranceExpiryDate": "%s"
                                }
                                """.formatted(expiry)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("VEHICLE_OWNERSHIP_FORBIDDEN"));
    }
}
