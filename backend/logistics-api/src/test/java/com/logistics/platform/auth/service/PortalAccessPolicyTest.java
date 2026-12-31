package com.logistics.platform.auth.service;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PortalAccessPolicyTest {

    @Test
    void mapsCustomerAgentAndAdminPortalNamesToServerRoles() {
        PortalAccessPolicy policy = new PortalAccessPolicy(new AppIntegrationProperties(), new MockEnvironment());

        assertThat(policy.parseRequestedPortal("CUSTOMER")).isEqualTo(RoleName.CUSTOMER);
        assertThat(policy.parseRequestedPortal("AGENT / PARTNER")).isEqualTo(RoleName.DRIVER);
        assertThat(policy.parseRequestedPortal("SUPER_ADMIN")).isEqualTo(RoleName.SUPER_ADMIN);
    }

    @Test
    void rejectsUnsupportedPortalNames() {
        PortalAccessPolicy policy = new PortalAccessPolicy(new AppIntegrationProperties(), new MockEnvironment());

        assertThatThrownBy(() -> policy.parseRequestedPortal("ROOT"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("PORTAL_INVALID");
    }

    @Test
    void allowsConfiguredSharedTestPhoneOnlyWithDevDbOrTestProfileAndNeverWithProd() {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getAuth().setDevTestSharedPortalsEnabled(true);
        properties.getAuth().setDevTestSharedPortalPhone("8884176048");

        MockEnvironment devDb = new MockEnvironment().withProperty("spring.profiles.active", "dev-db");
        devDb.setActiveProfiles("dev-db");
        assertThat(new PortalAccessPolicy(properties, devDb).isDevTestSharedPortalPhone("+91 8884176048")).isTrue();
        assertThat(new PortalAccessPolicy(properties, devDb).isDevTestSharedPortalPhone("8884176049")).isFalse();

        MockEnvironment testAndProd = new MockEnvironment();
        testAndProd.setActiveProfiles("test", "prod");
        assertThat(new PortalAccessPolicy(properties, testAndProd).isDevTestSharedPortalPhone("8884176048")).isFalse();
    }

    @Test
    void authorizesTheConfiguredSharedTestPhoneForAllThreeRolesButNotOtherPhones() {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getAuth().setDevTestSharedPortalsEnabled(true);
        properties.getAuth().setDevTestSharedPortalPhone("8884176048");
        MockEnvironment devDb = new MockEnvironment();
        devDb.setActiveProfiles("dev-db");
        PortalAccessPolicy policy = new PortalAccessPolicy(properties, devDb);

        for (RoleName role : RoleName.values()) {
            assertThat(policy.isAuthorizedForPortal(role, "8884176048", false)).isTrue();
        }
        assertThat(policy.isAuthorizedForPortal(RoleName.SUPER_ADMIN, "8884176049", false)).isFalse();
        assertThat(policy.isAuthorizedForPortal(RoleName.DRIVER, "8884176049", true)).isTrue();
    }

    @Test
    void doesNotEnableSharedTestPhoneByDefault() {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getAuth().setDevTestSharedPortalPhone("8884176048");
        MockEnvironment test = new MockEnvironment();
        test.setActiveProfiles("test");

        assertThat(new PortalAccessPolicy(properties, test).isDevTestSharedPortalPhone("8884176048")).isFalse();
    }

    @Test
    void productionAdminAccessRequiresAssignedDatabaseRoleEvenForTheConfiguredDevTestPhone() {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getAuth().setDevTestSharedPortalsEnabled(true);
        properties.getAuth().setDevTestSharedPortalPhone("+91 8884176048");
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        PortalAccessPolicy policy = new PortalAccessPolicy(properties, prod);

        assertThat(policy.isAuthorizedForPortal(RoleName.SUPER_ADMIN, "8884176048", false)).isFalse();
        assertThat(policy.isAuthorizedForPortal(RoleName.SUPER_ADMIN, "8884176048", true)).isTrue();
        assertThat(policy.isAuthorizedForPortal(RoleName.SUPER_ADMIN, "8884176049", false)).isFalse();
    }
}
