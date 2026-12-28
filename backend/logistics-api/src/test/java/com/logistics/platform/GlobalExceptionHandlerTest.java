package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    @RestController
    static class FailingDbController {
        @PostMapping(ApiConstants.API_V1_PREFIX + "/test/duplicate-registration")
        public void duplicateRegistration() {
            SQLException sqlEx = new SQLException(
                    "ERROR: duplicate key value violates unique constraint \"vehicles_registration_number_key\"",
                    "23505"
            );
            throw new DataIntegrityViolationException("could not execute statement [SQL: insert into vehicles]", sqlEx);
        }

        @PostMapping(ApiConstants.API_V1_PREFIX + "/test/duplicate-license")
        public void duplicateLicense() {
            SQLException sqlEx = new SQLException(
                    "ERROR: duplicate key value violates unique constraint \"driver_profiles_license_number_key\"",
                    "23505"
            );
            throw new DataIntegrityViolationException("could not execute statement [SQL: update driver_profiles]", sqlEx);
        }

        @PostMapping(ApiConstants.API_V1_PREFIX + "/test/unrelated-constraint")
        public void unrelatedConstraint() {
            SQLException sqlEx = new SQLException(
                    "ERROR: insert or update on table \"vehicles\" violates foreign key constraint \"vehicles_category_id_fkey\"",
                    "23503"
            );
            throw new DataIntegrityViolationException("could not execute statement [SQL: insert into vehicles]", sqlEx);
        }
    }

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new FailingDbController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void duplicateRegistrationReturns409WithoutLeakingSql() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/test/duplicate-registration")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("DUPLICATE_RESOURCE"))
                .andExpect(jsonPath("$.message", not(containsString("vehicles_registration_number_key"))))
                .andExpect(jsonPath("$.message", not(containsString("SQL"))));
    }

    @Test
    void duplicateLicenseReturns409WithoutLeakingSql() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/test/duplicate-license")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("DUPLICATE_RESOURCE"))
                .andExpect(jsonPath("$.errors[0].message", not(containsString("driver_profiles"))));
    }

    @Test
    void unrelatedConstraintViolationDoesNotReturn409Duplicate() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/test/unrelated-constraint")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("DATA_INTEGRITY_VIOLATION"))
                .andExpect(jsonPath("$.message", not(containsString("vehicles_category_id_fkey"))));
    }
}
