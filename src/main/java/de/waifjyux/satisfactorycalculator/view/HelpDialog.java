package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;

/**
 * Short explanation for the first visit (opens by itself once per browser) and behind the "?" in the top bar.
 */
class HelpDialog extends Dialog {

    private static final String EXAMPLE = "/examples/starter-world.json";

    HelpDialog(CalculatorState state) {
        setHeaderTitle("How PioneerLab works");
        setWidth("640px");
        setMaxWidth("95vw");
        addClassName("pl-help");

        Div steps = new Div(
                step(VaadinIcon.FACTORY, "1. Make a factory",
                        "Move the mouse to Build on the left edge and click + New factory. A factory is a box on the grid, "
                                + "drag it by its name bar."),
                step(VaadinIcon.COGS, "2. Add machines",
                        "Drag a machine from Build into the box. Click it: recipe, clock speed, somersloops and the number "
                                + "of machines are in the bar at the bottom. Auto there sets the number for what comes in."),
                step(VaadinIcon.CONNECT, "3. Connect them",
                        "Drag from the square at the bottom of a machine (output) to the top of another one (input). "
                                + "The amount is set for you. A machine without a recipe picks it from its belts."),
                step(VaadinIcon.MAGIC, "Or let it plan",
                        "Click an empty factory and Auto setup: pick an item and how much per minute, the whole chain "
                                + "is built for you. Uncheck a step to get it from outside instead."),
                step(VaadinIcon.EXCHANGE, "Factories together",
                        "Connect to ports (factory selected) puts what is missing on the input port (top) and what is "
                                + "left on the output port (bottom). Drag from an output port to the input port of another factory."),
                step(VaadinIcon.GLOBE, "World",
                        "World on the right edge: name, game settings, alternate recipes and save / load (file or text). "
                                + "Copy your save, the world is only kept for 10 minutes after you leave."));
        steps.addClassName("pl-help-steps");

        Div colors = new Div(
                legend("pl-full", "green", "fully connected"),
                legend("pl-partial", "orange", "partly connected"),
                legend("pl-over", "yellow", "more than needed (just a hint)"));
        colors.addClassName("pl-help-colors");

        Div keys = new Div(
                key("Ctrl + click / Ctrl + drag", "select several machines, drag one to move all"),
                key("Ctrl + D", "duplicate"),
                key("Delete", "remove what is selected"),
                key("Ctrl + Z / Ctrl + Y", "undo / redo"),
                key("Mouse wheel", "zoom"),
                key("Drag empty space", "move around"));
        keys.addClassName("pl-help-keys");

        add(steps, colors, keys);

        Anchor privacy = new Anchor("privacy", "Privacy");
        privacy.setTarget(AnchorTarget.BLANK);
        Anchor legal = new Anchor("legal-notice", "Legal notice");
        legal.setTarget(AnchorTarget.BLANK);
        Div links = new Div(privacy, legal);
        links.addClassName("pl-help-links");
        // a small finished world (iron, copper, concrete, coal + biomass power) to look around in
        Button example = new Button("Explore an example", VaadinIcon.EYE.create(), e -> {
            Runnable load = () -> {
                loadExample(state);
                close();
            };
            if (state.getSave().getFactories().isEmpty()) {
                load.run();
            } else {
                ConfirmDialogs.confirm("Load the example?", "It replaces your current world. Copy it first if you "
                        + "want to keep it (World on the right edge).", "Load example", load);
            }
        });
        example.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        example.setTooltipText("A small finished world: iron, copper, concrete, coal and biomass power");
        Button ok = new Button("Let's build", e -> close());
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        // in a Plan together session the example would replace the world of everybody
        example.setVisible(!state.isPlanTogether());
        getFooter().add(links, example, ok);
    }

    static void loadExample(CalculatorState state) {
        try (java.io.InputStream in = HelpDialog.class.getResourceAsStream(EXAMPLE)) {
            state.setSave(FactorySave.fromJson(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        // show all of it (the graph keeps the view otherwise), after the new model is drawn
        com.vaadin.flow.component.UI.getCurrent().getPage()
                .executeJs("setTimeout(() => window.dispatchEvent(new Event('pl-fit-view')), 150)");
    }

    private static Div step(VaadinIcon icon, String title, String text) {
        Span head = new Span(icon.create(), new Span(title));
        head.addClassName("pl-help-title");
        Span body = new Span(text);
        Div step = new Div(head, body);
        step.addClassName("pl-help-step");
        return step;
    }

    private static Span legend(String status, String color, String text) {
        Span dot = new Span(color);
        dot.addClassName(status);
        dot.addClassName("pl-help-color");
        return new Span(dot, new Span(" " + text));
    }

    private static Span key(String key, String text) {
        Span k = new Span(key);
        k.addClassName("pl-help-key");
        return new Span(k, new Span(" " + text));
    }

}
