package com.logistics.platform.customer.service;

import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.auth.repository.ProfileRepository;
import com.logistics.platform.common.exception.ApiException;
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
import com.logistics.platform.security.SecurityUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CustomerService {

    private final ObjectProvider<CustomerRepository> customerRepositoryProvider;
    private final ObjectProvider<CustomerAddressRepository> addressRepositoryProvider;
    private final ObjectProvider<ProfileRepository> profileRepositoryProvider;
    private final CustomerMapper mapper;

    public CustomerService(
            ObjectProvider<CustomerRepository> customerRepositoryProvider,
            ObjectProvider<CustomerAddressRepository> addressRepositoryProvider,
            ObjectProvider<ProfileRepository> profileRepositoryProvider,
            CustomerMapper mapper
    ) {
        this.customerRepositoryProvider = customerRepositoryProvider;
        this.addressRepositoryProvider = addressRepositoryProvider;
        this.profileRepositoryProvider = profileRepositoryProvider;
        this.mapper = mapper;
    }

    @Transactional
    public CustomerProfileResponse getMyProfile(Authentication authentication) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        Customer customer = getOrCreateCustomer(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, customer.getUserId().toString());
        return mapper.toProfileResponse(customer, profile);
    }

    @Transactional
    public CustomerProfileResponse updateMyProfile(
            Authentication authentication,
            UpdateCustomerProfileRequest request
    ) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        Customer customer = getOrCreateCustomer(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, customer.getUserId().toString());

        String requestedType = trimToNull(request.customerType());
        if (requestedType != null) {
            customer.setCustomerType(requestedType.toUpperCase(Locale.ROOT));
        }
        customer.setCompanyName(trimToNull(request.companyName()));
        String gst = trimToNull(request.gstNumber());
        customer.setGstNumber(gst != null ? gst.toUpperCase(Locale.ROOT) : null);
        customer.setBillingAddress(trimToNull(request.billingAddress()));
        customer.setDefaultCity(request.defaultCity().trim());

        Customer saved = requireCustomerRepository().save(customer);
        com.logistics.platform.events.OperationalEventService.emit(
                com.logistics.platform.events.OperationalEventRequest.info(
                        "customer:profile_updated:" + saved.getId() + ":" + System.currentTimeMillis(),
                        "CUSTOMER_PROFILE_UPDATED",
                        com.logistics.platform.events.AdminEventCategory.CUSTOMERS,
                        userId,
                        "CUSTOMER",
                        null,
                        "CUSTOMER",
                        saved.getId(),
                        "Customer Profile Updated",
                        "Customer " + (profile != null && profile.getFullName() != null ? profile.getFullName() : userId) + " updated profile details (" + saved.getDefaultCity() + ").",
                        "/super-admin/customers",
                        java.util.Map.of("customerType", saved.getCustomerType())
                )
        );
        return mapper.toProfileResponse(saved, profile);
    }

    @Transactional(readOnly = true)
    public List<CustomerAddressResponse> getMyAddresses(Authentication authentication) {
        Customer customer = requireExistingCustomer(authentication);
        return requireAddressRepository()
                .findByCustomerIdOrderByIsDefaultDescUpdatedAtDesc(customer.getId())
                .stream()
                .map(mapper::toAddressResponse)
                .toList();
    }

    @Transactional
    public CustomerAddressResponse createAddress(
            Authentication authentication,
            CustomerAddressRequest request
    ) {
        UUID userId = requireCurrentUserId(authentication);
        Profile profile = findProfile(userId);
        Customer customer = getOrCreateCustomer(userId, profile);
        SecurityUtils.assertOwnerOrAdmin(authentication, customer.getUserId().toString());

        CustomerAddressRepository addressRepo = requireAddressRepository();
        if (request.isDefault()) {
            addressRepo.clearDefaultForCustomer(customer.getId());
        }

        CustomerAddress address = new CustomerAddress();
        address.setCustomerId(customer.getId());
        mapper.applyAddressRequest(address, request);

        return mapper.toAddressResponse(addressRepo.save(address));
    }

    @Transactional
    public CustomerAddressResponse updateAddress(
            Authentication authentication,
            UUID addressId,
            CustomerAddressRequest request
    ) {
        Customer customer = requireExistingCustomer(authentication);
        CustomerAddress address = requireOwnedAddress(addressId, customer);

        CustomerAddressRepository addressRepo = requireAddressRepository();
        if (request.isDefault()) {
            addressRepo.clearDefaultForCustomer(customer.getId());
        }

        mapper.applyAddressRequest(address, request);
        return mapper.toAddressResponse(addressRepo.save(address));
    }

    @Transactional
    public void deleteAddress(Authentication authentication, UUID addressId) {
        Customer customer = requireExistingCustomer(authentication);
        CustomerAddress address = requireOwnedAddress(addressId, customer);
        requireAddressRepository().delete(address);
    }

    private Profile findProfile(UUID userId) {
        ProfileRepository profileRepo = profileRepositoryProvider.getIfAvailable();
        return profileRepo != null ? profileRepo.findById(userId).orElse(null) : null;
    }

    private Customer getOrCreateCustomer(UUID userId, Profile profile) {
        CustomerRepository repo = requireCustomerRepository();
        return repo.findByUserId(userId)
                .orElseGet(() -> {
                    if (profile == null) {
                        throw new ResourceNotFoundException("Profile not found for authenticated user.");
                    }
                    return repo.save(new Customer(userId));
                });
    }

    private Customer requireExistingCustomer(Authentication authentication) {
        UUID userId = requireCurrentUserId(authentication);
        Customer customer = requireCustomerRepository().findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found."));
        SecurityUtils.assertOwnerOrAdmin(authentication, customer.getUserId().toString());
        return customer;
    }

    private CustomerAddress requireOwnedAddress(UUID addressId, Customer customer) {
        CustomerAddress address = requireAddressRepository().findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Saved address not found."));
        if (!address.getCustomerId().equals(customer.getId())) {
            throw new ForbiddenException("You do not have permission to access this saved address.");
        }
        return address;
    }

    private CustomerRepository requireCustomerRepository() {
        return customerRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile."
            );
        });
    }

    private CustomerAddressRepository requireAddressRepository() {
        return addressRepositoryProvider.getIfAvailable(() -> {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DB_NOT_CONFIGURED",
                    "Database persistence is not enabled in the active profile."
            );
        });
    }

    private UUID requireCurrentUserId(Authentication authentication) {
        String userId = SecurityUtils.getCurrentUserId(authentication);
        if (userId == null || userId.isBlank()) {
            throw new ForbiddenException("Authenticated user identity is missing.");
        }
        try {
            return UUID.fromString(userId);
        } catch (IllegalArgumentException ex) {
            throw new ForbiddenException("Authenticated user subject is not a valid UUID.");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
