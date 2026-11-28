package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;

final class Notifications {

    static void error(String message) {
        show(message, NotificationVariant.LUMO_ERROR, 5000);
    }

    static void success(String message) {
        show(message, NotificationVariant.LUMO_SUCCESS, 2500);
    }

    static void info(String message) {
        show(message, NotificationVariant.LUMO_CONTRAST, 3500);
    }

    private static void show(String message, NotificationVariant variant, int duration) {
        Notification notification = Notification.show(message, duration, Notification.Position.BOTTOM_CENTER);
        notification.addThemeVariants(variant);
    }

    private Notifications() {
    }

}
