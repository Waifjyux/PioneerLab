package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;

/**
 * Every message of the app: top center below the top bar, a panel like the selection bar, tinted with the color of
 * its kind (css `.pl-note` in styles.css). A click closes it.
 * success (green) = something was done, info (blue) = a hint / nothing happened, warning (yellow) = act on it soon,
 * error (red) = refused / failed.
 */
final class Notifications {

    private enum Kind {
        SUCCESS(VaadinIcon.CHECK_CIRCLE), INFO(VaadinIcon.INFO_CIRCLE), WARNING(VaadinIcon.WARNING),
        ERROR(VaadinIcon.EXCLAMATION_CIRCLE);

        final VaadinIcon icon;

        Kind(VaadinIcon icon) {
            this.icon = icon;
        }
    }

    static void error(String message) {
        show(message, Kind.ERROR, 5000);
    }

    static void success(String message) {
        show(message, Kind.SUCCESS, 2500);
    }

    static void info(String message) {
        show(message, Kind.INFO, 3500);
    }

    // longer, for things to act on (version mismatch, maintenance)
    static void warning(String message) {
        show(message, Kind.WARNING, 9000);
    }

    private static void show(String message, Kind kind, int duration) {
        Notification notification = new Notification();
        notification.setPosition(Notification.Position.TOP_CENTER);
        notification.setDuration(duration);
        Span text = new Span(message);
        text.addClassName("pl-note-text");
        Div body = new Div(kind.icon.create(), text);
        body.addClassName("pl-note");
        body.addClassName("pl-note-" + kind.name().toLowerCase(java.util.Locale.ROOT));
        body.addClickListener(e -> notification.close());
        notification.add(body);
        notification.open();
    }

    private Notifications() {
    }

}
