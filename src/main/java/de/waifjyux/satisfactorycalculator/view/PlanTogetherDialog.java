package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSession;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSessions;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorlds;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Plan together" in the top bar. Own world: Host (name + session password -> new session, its link is
 * pioneer-lab.net/{uuid}) or Join (paste the link or the id). In a session: the link to share, who is in it, leave.
 */
class PlanTogetherDialog extends Dialog {

    private static final Pattern UUID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final CalculatorState state;
    private final PlanSessions sessions;
    private final PrivateWorlds worlds;

    PlanTogetherDialog(CalculatorState state, PlanSessions sessions, PrivateWorlds worlds) {
        this.state = state;
        this.sessions = sessions;
        this.worlds = worlds;
        addClassName("pl-plan-dialog");
        setHeaderTitle("Plan together");
        Button close = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> close());
        close.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        getHeader().add(close);
        setWidth("460px");
        if (state.isPlanTogether()) {
            add(sessionInfo());
        } else {
            TabSheet tabs = new TabSheet();
            tabs.add("Host", host());
            tabs.add("Join", join());
            tabs.setWidthFull();
            add(tabs);
        }
    }

    // ---------- Host ----------

    private Component host() {
        Paragraph intro = new Paragraph("Start a session and send the link to your friends. Everybody with the link "
                + "and the password can edit the world, changes show up for everybody right away.");
        intro.addClassName("pl-dialog-hint");

        TextField name = new TextField("Your name");
        name.setValue("Pioneer1");
        name.setMaxLength(PlanSession.MAX_NAME);
        name.setWidthFull();

        PasswordField password = new PasswordField("Session password");
        password.setMaxLength(PlanSession.MAX_PASSWORD);
        password.setWidthFull();

        Div warning = new Div(VaadinIcon.WARNING.create(), new Span("The password can not be changed later. Do not use "
                + "a real password of yours: it is stored on the server as plain text."));
        warning.addClassName("pl-plan-warning");

        int factories = state.getSave().getFactories().size();
        Checkbox takeWorld = new Checkbox("Start with my current world (" + factories
                + (factories == 1 ? " factory)" : " factories)"));
        takeWorld.setValue(factories > 0);
        takeWorld.setVisible(factories > 0);

        Paragraph keep = new Paragraph("The session stays on the server until nobody logged in to it for half a year. Your own "
                + "world stays as it is. You find the session again in the world menu (next to the world name).");
        keep.addClassName("pl-dialog-hint");

        Button start = new Button("Start session", VaadinIcon.USERS.create());
        start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        start.setWidthFull();
        start.addClickListener(e -> {
            name.setInvalid(false);
            password.setInvalid(false);
            if (name.getValue().isBlank()) {
                name.setErrorMessage("Enter a name");
                name.setInvalid(true);
                return;
            }
            if (password.getValue().isEmpty()) {
                password.setErrorMessage("Pick a password for the session");
                password.setInvalid(true);
                return;
            }
            FactorySave world = takeWorld.getValue() ? state.getSave() : FactorySave.newWorld("Our world");
            if (!worlds.canAddTogether(worlds.profile(Owner.key()), "")) {
                Notifications.error("You are in " + PrivateWorlds.MAX_TOGETHER + " Plan together sessions already. "
                        + "Leave one in the world menu (next to the world name) first.");
                return;
            }
            try {
                PlanSession plan = sessions.create(password.getValue(), world.toJson());
                if (!PlanLogin.addToMenu(worlds, plan, plan.getId())) {
                    return;
                }
                // the host is logged in right away (and remembered in this browser like a join)
                CalculatorState.joinPlan(plan, name.getValue());
                PlanLogin.remember(this, plan.getId(), name.getValue().trim(), password.getValue());
                UI.getCurrent().getPage().setLocation("/" + plan.getId());
            } catch (PlanSessions.FullException ex) {
                Notifications.error(ex.getMessage());
            }
        });

        Div content = new Div(intro, name, password, warning, takeWorld, keep, start);
        content.addClassName("pl-plan-form");
        return content;
    }

    // ---------- Join ----------

    private Component join() {
        Paragraph intro = new Paragraph("Paste the link or the session ID you got. Name and password come next.");
        intro.addClassName("pl-dialog-hint");
        TextField link = new TextField("Session link or ID");
        link.setPlaceholder("https://pioneer-lab.net/…");
        link.setWidthFull();
        Button go = new Button("Join", VaadinIcon.SIGN_IN.create());
        go.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        go.setWidthFull();
        go.addClickListener(e -> {
            Matcher matcher = UUID.matcher(link.getValue());
            String id = matcher.find() ? PlanSessions.normalize(matcher.group()) : null;
            if (id == null) {
                link.setErrorMessage("This is not a session link");
                link.setInvalid(true);
                return;
            }
            if (sessions.find(id) == null) {
                link.setErrorMessage("There is no session with this ID (any more)");
                link.setInvalid(true);
                return;
            }
            UI.getCurrent().getPage().setLocation("/" + id);
        });
        link.addKeyPressListener(com.vaadin.flow.component.Key.ENTER, e -> go.click());
        Div content = new Div(intro, link, go);
        content.addClassName("pl-plan-form");
        return content;
    }

    // ---------- In a session ----------

    private Component sessionInfo() {
        PlanSession plan = state.getPlan();
        TextField link = new TextField("Link for your friends");
        link.setReadOnly(true);
        link.setWidthFull();
        link.setValue("/" + plan.getId());
        UI.getCurrent().getPage().fetchCurrentURL(url ->
                link.setValue(url.getProtocol() + "://" + url.getAuthority() + "/" + plan.getId()));
        Button copy = new Button("Copy", VaadinIcon.COPY_O.create());
        copy.addClickListener(e -> {
            copy.getElement().executeJs("navigator.clipboard.writeText($0)", link.getValue());
            Notifications.success("Link copied, send it together with the password");
        });
        Div linkRow = new Div(link, copy);
        linkRow.addClassName("pl-plan-link");

        Span id = new Span("Session ID: " + plan.getId());
        id.addClassName("pl-dialog-hint");

        Div members = new Div();
        members.addClassName("pl-plan-members");
        for (PlanSession.Member m : plan.getMembers()) {
            members.add(memberChip(m.getName(), m.getColor(), m == state.getMember()));
        }

        Paragraph hint = new Paragraph("Changes of everybody show up right away, with the name of who made them. "
                + "Undo (Ctrl+Z) takes back the last change of anybody.");
        hint.addClassName("pl-dialog-hint");

        // when the session is deleted: half a year after the last use by a logged in pioneer
        String until = sessions.deleteDate(plan).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH));
        Span kept = new Span(VaadinIcon.CLOCK.create(), new Span("Kept until " + until + ". Every time somebody "
                + "is logged in here it starts again (" + sessions.deleteDays() + " days)."));
        kept.addClassName("pl-plan-kept");

        Button leave = new Button("Leave session", VaadinIcon.SIGN_OUT.create(), e -> ConfirmDialogs.confirm(
                "Leave this session?", "It leaves your world menu and the saved password is forgotten in this browser. "
                        + "The session stays for the others, you can join again with the link and the password.",
                "Leave", () -> {
                    leave(this, worlds, plan.getId());
                    UI.getCurrent().getPage().setLocation("/");
                }));
        leave.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        leave.setTooltipText("Out of your world menu, saved password forgotten. To switch to another world without "
                + "leaving, use the world menu next to the world name.");
        getFooter().add(leave);

        Span who = new Span("In the session now");
        who.addClassName("pl-settings-label");
        Div content = new Div(linkRow, id, who, members, hint, kept);
        content.addClassName("pl-plan-form");
        return content;
    }

    // leaves a session for good in this browser: out of the world menu, saved login forgotten, name free again
    static void leave(Component on, PrivateWorlds worlds, String id) {
        PlanLogin.remember(on, id, null, null);
        de.waifjyux.satisfactorycalculator.backend.session.Profile profile = worlds.profile(Owner.key());
        if (profile != null) {
            worlds.removeTogether(profile, id);
        }
        CalculatorState.leavePlan(id);
    }

    // colored dot + name (+ "you")
    static Component memberChip(String name, String color, boolean you) {
        Span dot = new Span(initials(name));
        dot.addClassName("pl-member-dot");
        dot.getStyle().set("background", color);
        Span label = new Span(name + (you ? " (you)" : ""));
        Span chip = new Span(dot, label);
        chip.addClassName("pl-member");
        return chip;
    }

    // "Pioneer2" -> "P2", "Tom Smith" -> "TS", "Georg" -> "G"
    static String initials(String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return "?";
        }
        Matcher number = Pattern.compile("(\\d{1,2})$").matcher(trimmed);
        if (number.find() && number.start() > 0) {
            return trimmed.substring(0, 1).toUpperCase() + number.group(1);
        }
        String[] words = trimmed.split("\\s+");
        return (words[0].substring(0, 1) + (words.length > 1 ? words[1].substring(0, 1) : "")).toUpperCase();
    }

}
