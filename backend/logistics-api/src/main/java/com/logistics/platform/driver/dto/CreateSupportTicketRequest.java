package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/v1/driver/support/tickets}.
 */
public record CreateSupportTicketRequest(
        @NotBlank(message = "Support issue category is required.")
        @Size(max = 40, message = "Category cannot exceed 40 characters.")
        String category,

        @Size(max = 32, message = "Booking number cannot exceed 32 characters.")
        String bookingNumber,

        @NotBlank(message = "Subject is required.")
        @Size(min = 4, max = 200, message = "Subject must be between 4 and 200 characters.")
        String subject,

        @NotBlank(message = "Description is required.")
        @Size(min = 10, max = 4000, message = "Description must be between 10 and 4000 characters.")
        String description
) {
}
