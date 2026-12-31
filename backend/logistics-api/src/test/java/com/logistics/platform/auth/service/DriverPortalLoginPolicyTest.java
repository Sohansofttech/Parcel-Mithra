package com.logistics.platform.auth.service;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DriverPortalLoginPolicyTest {

    @Test
    void approvedDatabaseAssignedDriverCanEnterDriverPortal() {
        assertThat(DriverPortalLoginPolicy.resolve(
                RoleName.DRIVER, true, true, UUID.randomUUID(), "APPROVED"
        )).isEqualTo(RoleName.DRIVER);
    }

    @Test
    void driverRoleWithoutApprovedKycIsRejected() {
        assertThatThrownBy(() -> DriverPortalLoginPolicy.resolve(
                RoleName.DRIVER, true, true, UUID.randomUUID(), "PENDING"
        )).isInstanceOf(ApiException.class)
                .hasMessageContaining("approved KYC");
    }

    @Test
    void newApplicantReceivesOnlyCustomerPortalSession() {
        assertThat(DriverPortalLoginPolicy.resolve(
                RoleName.DRIVER, false, true, null, null
        )).isEqualTo(RoleName.CUSTOMER);
    }

    @Test
    void existingDriverProfileWithoutAssignedDriverRoleIsNotPromotedByOtp() {
        assertThatThrownBy(() -> DriverPortalLoginPolicy.resolve(
                RoleName.DRIVER, false, true, UUID.randomUUID(), "APPROVED"
        )).isInstanceOf(ApiException.class)
                .hasMessageContaining("not authorized");
    }

    @Test
    void customerAndAdminPortalDecisionsAreNotChangedByDriverPolicy() {
        assertThat(DriverPortalLoginPolicy.resolve(RoleName.CUSTOMER, false, true, null, null))
                .isEqualTo(RoleName.CUSTOMER);
        assertThat(DriverPortalLoginPolicy.resolve(RoleName.SUPER_ADMIN, true, true, null, null))
                .isEqualTo(RoleName.SUPER_ADMIN);
    }
}
