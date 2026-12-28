package com.logistics.platform.customer.mapper;

import com.logistics.platform.auth.entity.Profile;
import com.logistics.platform.customer.dto.CustomerAddressRequest;
import com.logistics.platform.customer.dto.CustomerAddressResponse;
import com.logistics.platform.customer.dto.CustomerProfileResponse;
import com.logistics.platform.customer.entity.Customer;
import com.logistics.platform.customer.entity.CustomerAddress;
import org.springframework.stereotype.Component;

@Component
public class CustomerMapper {

    public CustomerProfileResponse toProfileResponse(Customer customer, Profile profile) {
        return new CustomerProfileResponse(
                customer.getId(),
                customer.getUserId(),
                profile != null ? profile.getFullName() : null,
                profile != null ? profile.getEmail() : null,
                profile != null ? profile.getPhone() : null,
                profile != null ? profile.getAccountStatus() : null,
                customer.getCustomerType(),
                customer.getCompanyName(),
                customer.getGstNumber(),
                customer.getBillingAddress(),
                customer.getDefaultCity(),
                customer.getCreatedAt(),
                customer.getUpdatedAt()
        );
    }

    public CustomerAddressResponse toAddressResponse(CustomerAddress address) {
        return new CustomerAddressResponse(
                address.getId(),
                address.getCustomerId(),
                address.getLabel(),
                address.getAddressLine(),
                address.getLandmark(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getContactName(),
                address.getContactPhone(),
                address.getLatitude(),
                address.getLongitude(),
                address.getGooglePlaceId(),
                address.isDefault(),
                address.getCreatedAt(),
                address.getUpdatedAt()
        );
    }

    public void applyAddressRequest(CustomerAddress address, CustomerAddressRequest request) {
        address.setLabel(request.label().trim());
        address.setAddressLine(request.addressLine().trim());
        address.setLandmark(trimToNull(request.landmark()));
        address.setCity(request.city().trim());
        String state = trimToNull(request.state());
        address.setState(state != null ? state : "Karnataka");
        address.setPostalCode(trimToNull(request.postalCode()));
        address.setContactName(trimToNull(request.contactName()));
        address.setContactPhone(trimToNull(request.contactPhone()));
        address.setLatitude(request.latitude());
        address.setLongitude(request.longitude());
        address.setGooglePlaceId(trimToNull(request.googlePlaceId()));
        address.setDefault(request.isDefault());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
