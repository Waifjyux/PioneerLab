package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSessions;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorlds;
import de.waifjyux.satisfactorycalculator.backend.session.Profile;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The world menu (button next to the world name in the top bar): the private worlds of this browser (max 10, new /
 * delete) and its Plan together sessions (max 20, leave), a click switches. At the bottom the device code: copy it to
 * open the same worlds in another browser, use a code from another browser, or replace it.
 * Built again every time the menu opens.
 */
class WorldMenu extends Div {

    private final CalculatorState state;
    private final PlanSessions sessions;
    private final PrivateWorlds worlds;
    private final Runnable rebuild;

    WorldMenu(CalculatorState state, PlanSessions sessions, PrivateWorlds worlds, Runnable rebuild) {
        this.state = state;
        this.sessions = sessions;
        this.worlds = worlds;
        this.rebuild = rebuild;
        addClassName("pl-wm");

        Profile profile = worlds.profile(Owner.key());
        if (profile != null) {
            worlds.cleanup(profile, sessions::exists);
        }
        List<Profile.Entry> own = profile == null ? List.of() : profile.getWorlds();
        List<Profile.Entry> together = profile == null ? List.of() : profile.getTogether();
        String currentWorld = state.getWorld() == null ? null : state.getWorld().getId();
        String currentPlan = state.getPlan() == null ? null : state.getPlan().getId();

        // ---------- My worlds ----------
        add(header(VaadinIcon.GLOBE_WIRE, "My worlds", own.size(), PrivateWorlds.MAX_WORLDS));
        Div list = new Div();
        list.addClassName("pl-wm-list");
        if (!state.isPlanTogether() && state.getWorld() == null) {
            // "/" before the first change: not stored yet
            Div row = row(VaadinIcon.FILE_O, name(state.getSave().getName()), "Saved as soon as you change something",
                    true, null);
            list.add(row);
        }
        for (Profile.Entry e : own) {
            Button delete = icon(VaadinIcon.TRASH, "Delete this world", () -> ConfirmDialogs.confirm(
                    "Delete " + name(e.name()) + "?", "The world is removed from the server for good, undo can not "
                            + "bring it back. Download it first (World → Save) if you want to keep a copy.", "Delete",
                    () -> deleteWorld(profile, e.id(), e.id().equals(currentWorld))));
            delete.addThemeVariants(ButtonVariant.LUMO_ERROR);
            list.add(row(VaadinIcon.GLOBE_WIRE, name(e.name()), ago(e.used()), e.id().equals(currentWorld),
                    e.id().equals(currentWorld) ? null : () -> go("/w/" + e.id()), delete));
        }
        add(list);
        Button newWorld = new Button("New world", VaadinIcon.PLUS.create(), e -> newWorld());
        newWorld.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        newWorld.addClassName("pl-wm-add");
        boolean full = own.size() >= PrivateWorlds.MAX_WORLDS;
        newWorld.setEnabled(!full);
        newWorld.setTooltipText(full ? "You have " + PrivateWorlds.MAX_WORLDS + " worlds. Delete one to make room."
                : "An empty world, your other worlds stay as they are");
        add(newWorld);

        // ---------- Plan together ----------
        add(header(VaadinIcon.USERS, "Plan together", together.size(), PrivateWorlds.MAX_TOGETHER));
        Div sessionList = new Div();
        sessionList.addClassName("pl-wm-list");
        if (together.isEmpty()) {
            Span none = new Span("No sessions yet. Host one or join with a link from a friend.");
            none.addClassName("pl-wm-empty");
            sessionList.add(none);
        }
        for (Profile.Entry e : together) {
            Button leave = icon(VaadinIcon.SIGN_OUT, "Leave this session", () -> ConfirmDialogs.confirm(
                    "Leave " + name(e.name()) + "?", "It leaves your world menu and the saved password is forgotten "
                            + "in this browser. The session stays for the others, you can join again with the link "
                            + "and the password.", "Leave", () -> {
                        PlanTogetherDialog.leave(this, worlds, e.id());
                        if (e.id().equals(currentPlan)) {
                            go("/");
                        } else {
                            rebuild.run();
                        }
                    }));
            sessionList.add(row(VaadinIcon.USERS, name(e.name()), ago(e.used()), e.id().equals(currentPlan),
                    e.id().equals(currentPlan) ? null : () -> go("/" + e.id()), leave));
        }
        add(sessionList);
        Button host = new Button("Host or join", VaadinIcon.PLUS.create(),
                e -> new PlanTogetherDialog(state, sessions, worlds).open());
        host.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        host.addClassName("pl-wm-add");
        boolean sessionsFull = together.size() >= PrivateWorlds.MAX_TOGETHER;
        host.setVisible(!state.isPlanTogether());
        host.setEnabled(!sessionsFull);
        host.setTooltipText(sessionsFull ? "You are in " + PrivateWorlds.MAX_TOGETHER + " sessions. Leave one to "
                + "join another." : "Plan one world together with friends, live");
        add(host);

        add(deviceCode(profile));

        Span kept = new Span("Worlds are kept " + worlds.deleteDays() / 365 + " years after you last opened them, "
                + "Plan together sessions half a year after anybody was in them.");
        kept.addClassName("pl-wm-note");
        add(kept);
    }

    // ---------- Device code ----------

    private Component deviceCode(Profile profile) {
        Div body = new Div();
        body.addClassName("pl-wm-code");
        String key = Owner.key();
        if (profile != null && key != null) {
            Span explain = new Span("Your worlds belong to this browser. To open them on another computer or browser, "
                    + "enter this code there. Keep it secret: whoever has it can open and change your worlds.");
            explain.addClassName("pl-wm-note");
            TextField code = new TextField();
            code.setValue(key);
            code.setReadOnly(true);
            code.setWidthFull();
            code.setAriaLabel("Device code");
            code.addClassName("pl-wm-key");
            Button copy = icon(VaadinIcon.COPY_O, "Copy the code", () -> {
                getElement().executeJs("navigator.clipboard.writeText($0)", key);
                Notifications.success("Code copied");
            });
            Div codeRow = new Div(code, copy);
            codeRow.addClassName("pl-wm-code-row");
            Button replace = new Button("New code", VaadinIcon.REFRESH.create(), e -> ConfirmDialogs.confirm(
                    "Make a new code?", "The old code stops working: other browsers that use it lose your worlds "
                            + "(this browser keeps them). Use this when somebody else got your code.", "New code",
                    () -> {
                        Profile current = worlds.profile(Owner.key());
                        if (current == null) {
                            return;
                        }
                        try {
                            Owner.use(worlds.changeKey(current));
                            Notifications.success("New code made, the old one does not work any more");
                            rebuild.run();
                        } catch (PrivateWorlds.LimitException ex) {
                            Notifications.error(ex.getMessage());
                        }
                    }));
            replace.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            body.add(explain, codeRow, replace);
        }

        TextField other = new TextField("Code from another browser");
        other.setWidthFull();
        other.setPlaceholder("Paste the code");
        Button use = new Button("Use", e -> useCode(other));
        use.addThemeVariants(ButtonVariant.LUMO_SMALL);
        Div useRow = new Div(other, use);
        useRow.addClassName("pl-wm-code-row");
        Span hint = new Span(profile == null ? "Opens the worlds of that browser here."
                : "Your worlds here move to that code, so both browsers have all of them.");
        hint.addClassName("pl-wm-note");
        body.add(useRow, hint);

        Details details = new Details(new Span(VaadinIcon.KEY_O.create(), new Span("Your worlds on another device")), body);
        details.addClassName("pl-wm-details");
        return details;
    }

    private void useCode(TextField field) {
        String key = PrivateWorlds.cleanKey(field.getValue());
        field.setInvalid(false);
        if (key == null) {
            field.setErrorMessage("This is not a PioneerLab code");
            field.setInvalid(true);
            return;
        }
        try {
            Profile target = worlds.merge(worlds.profile(Owner.key()), key);
            if (target == null) {
                field.setErrorMessage("No worlds belong to this code");
                field.setInvalid(true);
                return;
            }
        } catch (PrivateWorlds.LimitException ex) {
            field.setErrorMessage(ex.getMessage());
            field.setInvalid(true);
            return;
        }
        Owner.use(key);
        go("/");
    }

    // ---------- Actions ----------

    private void newWorld() {
        try {
            go("/w/" + CalculatorState.createWorld(worlds, state));
        } catch (PrivateWorlds.LimitException ex) {
            Notifications.error(ex.getMessage());
        }
    }

    private void deleteWorld(Profile profile, String id, boolean current) {
        if (profile == null || !worlds.delete(profile, id)) {
            return;
        }
        CalculatorState.forgetWorld(id);
        Notifications.success("World deleted");
        if (current) {
            go("/");
        } else {
            rebuild.run();
        }
    }

    private static void go(String location) {
        UI.getCurrent().getPage().setLocation(location);
    }

    // ---------- Parts ----------

    private static Component header(VaadinIcon icon, String title, int count, int max) {
        Span name = new Span(title);
        name.addClassName("pl-wm-title");
        Span counter = new Span(count + " / " + max);
        counter.addClassName("pl-wm-count");
        counter.getElement().getClassList().set("pl-wm-full", count >= max);
        Div header = new Div(icon.create(), name, counter);
        header.addClassName("pl-wm-header");
        return header;
    }

    private static Div row(VaadinIcon icon, String name, String detail, boolean current, Runnable open, Component... tools) {
        Span title = new Span(name);
        title.addClassName("pl-wm-name");
        title.getElement().setAttribute("title", name);
        Span sub = new Span(current ? (detail == null ? "Open now" : "Open now · " + detail) : detail);
        sub.addClassName("pl-wm-sub");
        Div text = new Div(title, sub);
        text.addClassName("pl-wm-text");
        Div row = new Div(icon.create(), text);
        row.add(tools);
        row.addClassName("pl-wm-row");
        row.getElement().getClassList().set("pl-wm-current", current);
        if (open != null) {
            row.addClickListener(e -> open.run());
            row.getElement().setAttribute("title", "Open " + name);
        }
        return row;
    }

    private static Button icon(VaadinIcon icon, String tooltip, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
        button.setTooltipText(tooltip);
        button.setAriaLabel(tooltip);
        // the row opens the world on click, the tool must not
        button.getElement().executeJs("this.addEventListener('click', e => e.stopPropagation())");
        return button;
    }

    static String name(String name) {
        return name == null || name.isBlank() ? "Unnamed world" : name;
    }

    // "Used today" / "yesterday" / "3 days ago" / "12 Mar 2026"
    static String ago(Instant used) {
        long days = Duration.between(used, Instant.now()).toDays();
        if (days < 1) {
            return "Used today";
        }
        if (days < 2) {
            return "Used yesterday";
        }
        if (days < 30) {
            return "Used " + days + " days ago";
        }
        return "Used " + DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
                .format(used.atZone(java.time.ZoneId.systemDefault()));
    }

}
