package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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
 * Name + password can be remembered in the browser (localStorage {@code pl-plan-<id>} = "name\npassword"): the next
 * time the saved password is checked first and only "Welcome back" with the name (changeable) is shown.
 */
class PlanLogin extends Div {

    // localStorage key of the remembered login of a session
    static String storageKey(String id) {
        return "pl-plan-" + id;
    }

    // remembers name + password of a session in this browser (null name = forget it); on the page, the component
    // may be removed in the same round trip (login card after the join)
    static void remember(Component on, String id, String name, String password) {
        if (name == null) {
            on.getUI().orElseGet(com.vaadin.flow.component.UI::getCurrent).getPage().executeJs("try { localStorage.removeItem($0) } catch (e) {}", storageKey(id));
        } else {
            on.getUI().orElseGet(com.vaadin.flow.component.UI::getCurrent).getPage().executeJs("try { localStorage.setItem($0, $1) } catch (e) {}", storageKey(id), name + "\n" + password);
        }
    }

    private boolean verified;  // the saved password was checked already (welcome back)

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

        Checkbox keep = new Checkbox("Remember name and password in this browser", true);
        keep.setTooltipText("Next time you only confirm your name. \"Leave and forget\" in the session removes it.");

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
            PlanSession.Login result = verified ? PlanSession.Login.OK : current.checkPassword(password.getValue(), client());
            switch (result) {
                case OK -> {
                    remember(this, id, keep.getValue() ? chosen : null, password.getValue());
                    loggedIn.accept(CalculatorState.joinPlan(current, chosen));
                }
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

        // "Not you?": forget the saved login, back to the normal form
        Button forget = new Button("Not you? Use another name and password");
        forget.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        forget.setVisible(false);
        Paragraph back = new Paragraph();
        back.addClassName("pl-login-text");
        back.setVisible(false);
        forget.addClickListener(e -> {
            remember(this, id, null, null);
            verified = false;
            password.clear();
            password.setVisible(true);
            keep.setVisible(true);
            PlanSession current = sessions.find(id);
            if (current != null) {
                name.setValue(current.suggestName());
            }
            name.setInvalid(false);
            back.setVisible(false);
            forget.setVisible(false);
            intro.setVisible(true);
            password.focus();
        });

        Div card = new Div(badge, title, intro, back, members, name, password, keep, join, forget, home);
        card.addClassName("pl-login-card");
        add(card);
        password.focus();

        // remembered login of this session: check the saved password, then only the name is asked
        getElement().executeJs("try { return localStorage.getItem($0) } catch (e) { return null }", storageKey(id))
                .then(String.class, saved -> {
                    int cut = saved == null ? -1 : saved.indexOf('\n');
                    PlanSession current = sessions.find(id);
                    if (cut < 0 || current == null) {
                        return;
                    }
                    String savedName = saved.substring(0, cut).trim();
                    String savedPassword = saved.substring(cut + 1);
                    if (!savedName.isEmpty()) {
                        name.setValue(current.nameTaken(savedName) ? current.suggestName() : savedName);
                    }
                    PlanSession.Login result = current.checkPassword(savedPassword, client());
                    if (result == PlanSession.Login.OK) {
                        verified = true;
                        password.setValue(savedPassword);
                        password.setVisible(false);
                        keep.setVisible(false);
                        intro.setVisible(false);
                        back.setText("Welcome back! You were here as " + savedName + ". Keep the name or pick another one.");
                        back.setVisible(true);
                        forget.setVisible(true);
                        if (current.nameTaken(savedName)) {
                            name.setErrorMessage(savedName + " is in the session right now, pick another name");
                            name.setInvalid(true);
                        }
                        name.focus();
                    } else if (result == PlanSession.Login.WRONG) {
                        // the saved entry does not fit (any more): ask again, keep the name
                        remember(this, id, null, null);
                        password.setErrorMessage("The saved password does not work any more");
                        password.setInvalid(true);
                    }
                });
    }

    // the address of the visitor (behind the proxy the real one, forward headers in the prod profile)
    private static String client() {
        String client = com.vaadin.flow.server.VaadinSession.getCurrent().getBrowser().getAddress();
        return client == null ? "?" : client;
    }

    // the link points to a session that does not exist (any more)
    static Component notFound() {
        Div card = new Div(new H2("Session not found"),
                new Paragraph("There is no Plan together session with this link. Sessions are deleted when nobody "
                        + "logged in to them for half a year. Check the link or ask for a new one."),
                new Anchor("/", "Back to PioneerLab"));
        card.addClassName("pl-login-card");
        Div page = new Div(card);
        page.addClassName("pl-login");
        return page;
    }

}
