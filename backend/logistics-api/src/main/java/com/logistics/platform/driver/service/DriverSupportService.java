package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.CreateSupportTicketRequest;
import com.logistics.platform.driver.dto.DriverSupportTicketDto;

import java.util.List;
import java.util.UUID;

/**
 * Driver support ticket listing and creation service.
 */
public interface DriverSupportService {

    List<DriverSupportTicketDto> listTickets(UUID authenticatedUserId);

    DriverSupportTicketDto createTicket(UUID authenticatedUserId, CreateSupportTicketRequest request);
}
