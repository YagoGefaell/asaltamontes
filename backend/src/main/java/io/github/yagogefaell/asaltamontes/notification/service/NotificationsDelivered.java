package io.github.yagogefaell.asaltamontes.notification.service;

import java.util.List;

import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.Delivery;

/**
 * Published by {@link NotificationListener} once notifications are created and sent over WebSocket: the push dispatcher
 * (T42b) turns them into push for the devices of the recipients. Already filtered by preferences and blocks.
 */
public record NotificationsDelivered(List<Delivery> deliveries) {
}
