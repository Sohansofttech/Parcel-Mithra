package com.logistics.platform.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PortalSupportDtos {
    private PortalSupportDtos() {}
    public record CreateTicketRequest(@NotBlank @Size(max=40) String category,
            @Size(max=32) String bookingNumber,@NotBlank @Size(min=4,max=200) String subject,
            @NotBlank @Size(min=10,max=4000) String description) {}
    public record ReplyRequest(@NotBlank @Size(min=2,max=2000) String messageBody) {}
    public record TicketMessage(UUID id,UUID senderId,String senderName,String messageBody,Instant createdAt) {}
    public record Ticket(UUID id,String ticketNumber,String requesterRole,String requesterName,String bookingNumber,
            String category,String subject,String description,String priority,String status,Instant createdAt,
            List<TicketMessage> messages) {}
}
