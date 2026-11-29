package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSession;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSessions;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;

import java.util.function.Consumer;

/**
 * First visit of a Plan together link in this browser session: name (suggested "Pioneer2", ... by the number of
 * pioneers in the session) + session password. After that the world of the session opens.
 */
class PlanLogin extends Div {

    PlanLogin(PlanSessions sessions, String id, Consumer<CalculatorState> loggedIn) {
        addClassName("pl-login");
        PlanSession plan = sessions.find(id);

        String world;
        try {
            String name = FactorySave.fromJson(plan.getJson()).getName();
            world = name == null || name.isBlank() ? "Unnamed world" : name;
        } catch (RuntimeException ex) {
            world = "Unnamed world";
        }

        Span badge = new Span(VaadinIcon.USERS.create(), new Span("Plan together"));
        badge.addClassName("pl-login-badge");
        H2 title = new H2(world);
        Paragraph intro = new Paragraph("Somebody invited you to plan this world together. Every change shows up for "
                + "everybody right away.");
        intro.addClassName("pl-login-text");

        Div members = new Div();
        members.addClassName("pl-login-members");
        var online = plan.getMembers();
        if (online.isEmpty()) {
            members.add(new Span("Nobody is in the session right now."));
        } else {
            members.add(new Span("Planning here now:"));
            online.forEach(m -> members.add(PlanTogetherDialog.memberChip(m.getName(), m.getColor(), false)));
        }

        TextField name = new TextField("Your name");
        name.setValue(plan.suggestName());
        name.setMaxLength(PlanSession.MAX_NAME);
        name.setHelperText("Shown to the others next to what you change");
        name.setWidthFull();
        PasswordField password = new PasswordField("Session password");
        password.setMaxLength(PlanSession.MAX_PASSWORD);
        password.setWidthFull();

        Button join = new Button("Join", VaadinIcon.SIGN_IN.create());
        join.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        join.setWidthFull();
        join.addClickShortcut(Key.ENTER);
        join.addClickListener(e -> {
            // the page may have been open for a while: the session as it is loaded now
            PlanSession current = sessions.find(id);
            if (current == null) {
                Notifications.error("This session does not exist any more");
                return;
            }
            String chosen = name.getValue().trim();
            name.setInvalid(false);
            password.setInvalid(false);
            if (chosen.isEmpty()) {
                name.setErrorMessage("Enter a name");
                name.setInvalid(true);
                return;
            }
            if (current.nameTaken(chosen)) {
                name.setErrorMessage("Somebody in the session already has this name");
                name.setInvalid(true);
                return;
            }
            // the address of the visitor (behind the proxy the real one, forward headers in the prod profile)
            String client = com.vaadin.flow.server.VaadinSession.getCurrent().getBrowser().getAddress();
            switch (current.checkPassword(password.getValue(), client == null ? "?" : client)) {
                case OK -> loggedIn.accept(CalculatorState.joinPlan(current, chosen));
                case WRONG -> {
                    password.setErrorMessage("Wrong password");
                    password.setInvalid(true);
                }
                case LOCKED -> {
                    password.setErrorMessage("Too many wrong passwords, wait 30 seconds and try again");
                    password.setInvalid(true);
                }
            }
        });

        Anchor home = new Anchor("/", "Back to my own world");
        home.addClassName("pl-login-home");

        Div card = new Div(badge, title, intro, members, name, password, join, home);
        card.addClassName("pl-login-card");
        add(card);
        password.focus();
    }

    // the link points to a session that does not exist (any more)
    static Component notFound() {
        Div card = new Div(new H2("Session not found"),
                new Paragraph("There is no Plan together session with this link. Sessions are deleted when nobody "
                        + "opened them for half a year. Check the link or ask for a new one."),
                new Anchor("/", "Back to PioneerLab"));
        card.addClassName("pl-login-card");
        Div page = new Div(card);
        page.addClassName("pl-login");
        return page;
    }

}
