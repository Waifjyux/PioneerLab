package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsSections;

import java.util.function.Consumer;

/**
 * After switching back to a kept logistics layout that was changed in the simple mode (user 2026-12-03): the changed
 * sections were already laid again; this card offers the other two ways for 30 seconds (then it goes away and the
 * sections laid again stay). Looks like the other messages (`.pl-note`), a bar shows the time left.
 */
final class LogisticsPrompt {

    static final int SECONDS = 30;

    private LogisticsPrompt() {
    }

    static void show(Consumer<LogisticsSections.Choice> chosen) {
        Notification notification = new Notification();
        notification.setPosition(Notification.Position.TOP_CENTER);
        notification.setDuration(SECONDS * 1000);
        Span text = new Span("You changed this factory in the simple mode: the changed sections were laid again, "
                + "the rest is as you left it.");
        text.addClassName("pl-note-text");
        Div head = new Div(VaadinIcon.INFO_CIRCLE.create(), text);
        head.addClassName("pl-lx-prompt-head");
        Button relay = new Button("Fine", VaadinIcon.CHECK.create(), e -> notification.close());
        relay.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        relay.setTooltipText("Keep it like this: only the changed sections were laid again");
        Button keep = new Button("Keep my belts, clean up", e -> {
            notification.close();
            chosen.accept(LogisticsSections.Choice.KEEP);
        });
        keep.addThemeVariants(ButtonVariant.LUMO_SMALL);
        keep.setTooltipText("Your old belts, splitters and mergers as they were; only belts that lead nowhere any more "
                + "are removed. New machines get no belts (Lay belts again does that)");
        Button reset = new Button("Back to my last logistics layout", e -> {
            notification.close();
            chosen.accept(LogisticsSections.Choice.RESET);
        });
        reset.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        reset.setTooltipText("The factory exactly as you left the logistics mode: the changes you made in the simple "
                + "mode are undone in this factory (Undo brings them back)");
        Div buttons = new Div(relay, keep, reset);
        buttons.addClassName("pl-lx-prompt-buttons");
        Div timer = new Div();
        timer.addClassName("pl-lx-prompt-timer");
        timer.getStyle().set("animation-duration", SECONDS + "s");
        Div body = new Div(head, buttons, timer);
        body.addClassName("pl-note");
        body.addClassName("pl-note-info");
        body.addClassName("pl-lx-prompt");
        notification.add(body);
        notification.open();
    }

}
