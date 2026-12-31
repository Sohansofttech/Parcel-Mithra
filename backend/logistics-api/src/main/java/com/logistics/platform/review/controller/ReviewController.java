package com.logistics.platform.review.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.review.service.ReviewService;
import com.logistics.platform.review.service.ReviewService.CreateReviewRequest;
import com.logistics.platform.review.service.ReviewService.ReviewResponse;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/reviews")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
@Tag(name = "Customer Reviews", description = "Customer delivery partner ratings and feedback")
@SecurityRequirement(name = "bearer-jwt")
public class ReviewController {

    private final ReviewService reviewService;
    private final CurrentUserService currentUserService;

    public ReviewController(ReviewService reviewService, CurrentUserService currentUserService) {
        this.reviewService = reviewService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @Operation(summary = "Submit a 1-5 star rating for a completed delivery")
    public ResponseEntity<ApiResponse<ReviewResponse>> submitReview(@Valid @RequestBody CreateReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                reviewService.submitReview(currentUserService.requireUserId(), request),
                "Review submitted",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/booking/{bookingId}")
    @Operation(summary = "Fetch existing customer review for a booking if present")
    public ResponseEntity<ApiResponse<ReviewResponse>> getByBooking(@PathVariable UUID bookingId) {
        return ResponseEntity.ok(ApiResponse.ok(
                reviewService.getByBookingId(currentUserService.requireUserId(), bookingId),
                "Review retrieved",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
