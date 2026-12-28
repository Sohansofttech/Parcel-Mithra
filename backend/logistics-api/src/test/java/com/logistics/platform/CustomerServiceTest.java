package com.logistics.platform;

import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.customer.dto.CustomerAddressRequest;
import com.logistics.platform.customer.dto.CustomerAddressResponse;
import com.logistics.platform.customer.dto.CustomerProfileResponse;
import com.logistics.platform.customer.dto.UpdateCustomerProfileRequest;
import com.logistics.platform.customer.entity.Customer;
import com.logistics.platform.customer.entity.CustomerAddress;
import com.logistics.platform.customer.mapper.CustomerMapper;
import com.logistics.platform.customer.repository.CustomerAddressRepository;
import com.logistics.platform.customer.repository.CustomerRepository;
import com.logistics.platform.customer.service.CustomerService;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private CustomerAddressRepository addressRepository;
    @Mock
    private ProfileRepository profileRepository;

    private CustomerService customerService;
    private UUID userId;
    private UUID customerId;
    private Authentication customerAuth;

    @BeforeEach
    void setUp() {
        customerService = new CustomerService(
                providerOf(customerRepository),
                providerOf(addressRepository),
                providerOf(profileRepository),
                new CustomerMapper()
        );
        userId = UUID.randomUUID();
        customerId = UUID.randomUUID();

        Jwt jwt = Jwt.withTokenValue("mock-jwt")
                .header("alg", "RS256")
                .subject(userId.toString())
                .claim("app_metadata", Map.of("role", RoleName.CUSTOMER.name()))
                .build();
        customerAuth = new SupabaseJwtAuthenticationConverter().convert(jwt);
    }

    @Test
    void getMyProfileCombinesCustomerAndReadOnlyProfile() {
        Profile profile = mock(Profile.class);
        when(profile.getFullName()).thenReturn("Ananya Rao");
        when(profile.getEmail()).thenReturn("ananya@parcelmithra.in");
        when(profile.getPhone()).thenReturn("+919845012345");
        when(profile.getAccountStatus()).thenReturn("ACTIVE");

        Customer customer = new Customer(userId);
        customer.setId(customerId);
        customer.setCustomerType("BUSINESS");
        customer.setCompanyName("Kaveri Traders");
        customer.setDefaultCity("Bengaluru");

        when(profileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));

        CustomerProfileResponse response = customerService.getMyProfile(customerAuth);

        assertEquals(customerId, response.id());
        assertEquals(userId, response.userId());
        assertEquals("Ananya Rao", response.fullName());
        assertEquals("+919845012345", response.phone());
        assertEquals("BUSINESS", response.customerType());
        assertEquals("Kaveri Traders", response.companyName());
    }

    @Test
    void updateMyProfilePreservesExistingCustomerTypeWhenOmitted() {
        Customer customer = new Customer(userId);
        customer.setId(customerId);
        customer.setCustomerType("BUSINESS");

        when(profileRepository.findById(userId)).thenReturn(Optional.empty());
        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateCustomerProfileRequest request = new UpdateCustomerProfileRequest(
                null,
                "Kaveri Wholesale",
                "29aabck1234f1z5",
                "42, Indiranagar",
                "Bengaluru"
        );

        CustomerProfileResponse updated = customerService.updateMyProfile(customerAuth, request);

        assertEquals("BUSINESS", updated.customerType());
        assertEquals("Kaveri Wholesale", updated.companyName());
        assertEquals("29AABCK1234F1Z5", updated.gstNumber());
    }

    @Test
    void createDefaultAddressClearsPreviousDefaultAndMapsCoordinates() {
        Customer customer = new Customer(userId);
        customer.setId(customerId);

        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(addressRepository.save(any(CustomerAddress.class))).thenAnswer(inv -> {
            CustomerAddress saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        CustomerAddressRequest request = new CustomerAddressRequest(
                "Warehouse",
                "100 Feet Road",
                "Near Metro",
                "Bengaluru",
                null,
                "560038",
                "Ananya Rao",
                "+919845012345",
                12.978369,
                77.640836,
                "ChIJbU60yXAWrjsR4E9-UejD3_g",
                true
        );

        CustomerAddressResponse response = customerService.createAddress(customerAuth, request);

        verify(addressRepository).clearDefaultForCustomer(customerId);
        assertTrue(response.isDefault());
        assertEquals("Karnataka", response.state());
        assertEquals("560038", response.postalCode());
        assertEquals(12.978369, response.latitude());
        assertEquals(77.640836, response.longitude());
    }

    @Test
    void updateAddressToDefaultClearsPreviousDefault() {
        Customer customer = new Customer(userId);
        customer.setId(customerId);

        UUID addressId = UUID.randomUUID();
        CustomerAddress existing = new CustomerAddress();
        existing.setId(addressId);
        existing.setCustomerId(customerId);
        existing.setDefault(false);

        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(existing));
        when(addressRepository.save(any(CustomerAddress.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerAddressRequest request = new CustomerAddressRequest(
                "HQ Hub", "MG Road", null, "Bengaluru", "Karnataka",
                "560001", "Ananya", "+919845012345", 12.975, 77.605, null, true
        );

        CustomerAddressResponse updated = customerService.updateAddress(customerAuth, addressId, request);

        verify(addressRepository).clearDefaultForCustomer(customerId);
        assertTrue(updated.isDefault());
        assertEquals("HQ Hub", updated.label());
    }

    @Test
    void updateAddressRejectsOtherCustomersAddress() {
        Customer customer = new Customer(userId);
        customer.setId(customerId);

        UUID addressId = UUID.randomUUID();
        CustomerAddress otherAddress = new CustomerAddress();
        otherAddress.setId(addressId);
        otherAddress.setCustomerId(UUID.randomUUID());

        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(otherAddress));

        CustomerAddressRequest request = new CustomerAddressRequest(
                "Hub", "Street 1", null, "Bengaluru", "Karnataka",
                "560001", "Test", "+919845012345", 12.9716, 77.5946, null, false
        );

        assertThrows(ForbiddenException.class,
                () -> customerService.updateAddress(customerAuth, addressId, request));
    }

    @Test
    void deleteAddressThrowsNotFoundWhenMissing() {
        Customer customer = new Customer(userId);
        customer.setId(customerId);
        UUID missingId = UUID.randomUUID();

        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));
        when(addressRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> customerService.deleteAddress(customerAuth, missingId));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> providerOf(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        lenient().when(provider.getIfAvailable(any())).thenReturn(instance);
        lenient().when(provider.getIfAvailable()).thenReturn(instance);
        return provider;
    }
}
