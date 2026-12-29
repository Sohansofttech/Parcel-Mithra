package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.DriverNotificationDto;

import java.util.List;
import java.util.UUID;

/**
 * Driver in-app notification retrieval and read-state service.
 */
public interface DriverNotificationService {

    List<DriverNotificationDto> listNotifications(UUID authenticatedUserId);

    DriverNotificationDto markAsRead(UUID authenticatedUserId, UUID notificationId);
}
