package com.incidentmind.account;

import org.springframework.stereotype.Service;

@Service
public class NotificationService {

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    /** A message inside the application, unless the person turned messages off. */
    public void send(User user, String title, String body, String link) {
        if (user.isActive() && user.isNotificationsEnabled()) {
            notifications.save(new Notification(user, title, body, link));
        }
    }
}
