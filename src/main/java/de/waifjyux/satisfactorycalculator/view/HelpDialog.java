package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;

/**
 * Short explanation for the first visit (opens by itself once per browser) and behind the "?" in the top bar.
 */
class HelpDialog extends Dialog {

    private static final String EXAMPLE = "/examples/starter-world.json";

    // setup = the top bar on the first visit (shows theme + icon choice at the top), null behind the "?"
    HelpDialog(CalculatorState state, TopBar setup) {
        setHeaderTitle(setup != null ? "Welcome to PioneerLab" : "How PioneerLab works");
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
                        "Your world is saved in this browser by itself. The world name at the top opens your worlds "
                                + "(up to 10) and Plan together sessions. World on the right edge: name, game settings, "
                                + "alternate recipes and download / load as a file."));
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

        if (setup != null) {
            add(firstSetup(state, setup));
        }
        add(tutorialBox(state), steps, colors, keys);

        // the static guide (also what search engines find), opened in a new tab
        Anchor guide = new Anchor("guide.html", "Guide");
        guide.setTarget(AnchorTarget.BLANK);
        Anchor privacy = new Anchor("privacy", "Privacy");
        privacy.setTarget(AnchorTarget.BLANK);
        Anchor legal = new Anchor("legal-notice", "Legal notice");
        legal.setTarget(AnchorTarget.BLANK);
        Div links = new Div(guide, privacy, legal);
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
        example.setVisible(!state.isPlanTogether() && !state.isTutorial());
        getFooter().add(links, example, ok);
    }

    // the guided tour: a practice world that is never saved, can be closed at any time
    private Div tutorialBox(CalculatorState state) {
        Span title = new Span(VaadinIcon.ACADEMY_CAP.create(), new Span(state.isTutorial() ? "You are in the tutorial" : "New here? Take the tutorial"));
        title.addClassName("pl-help-title");
        Span text = new Span("Build a small iron factory step by step: place machines, connect them, let Auto setup plan "
                + "a chain and switch to the logistics mode. It runs in a practice world that is not saved, your own "
                + "world stays as it is. Close it any time.");
        Button start = new Button(state.isTutorial() ? "Start again" : "Start the tutorial", VaadinIcon.PLAY.create(), e -> {
            CalculatorState.forTutorial(true);
            close();
            getUI().ifPresent(ui -> ui.getPage().setLocation("/tutorial"));
        });
        start.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        Div box = new Div(new Div(title, text), start);
        box.addClassName("pl-help-tutorial");
        return box;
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

    // ---------- First visit: theme + icon style ----------

    // samples on the icon cards: 2 items + 2 machines
    private static final Resource[] SAMPLE_ITEMS = {Resource.IRON_PLATE, Resource.MOTOR};
    private static final String[] SAMPLE_MACHINES = {"SMELTER", "CONSTRUCTOR"};

    // drawn machine icons like in the graph (machine-icons.tsx: colored box, white glyph at 62 %)
    private static final java.util.Map<String, String> DRAWN_MACHINES = java.util.Map.of(
            "SMELTER", machineSvg("#d35a2f",
                    "<path fill='#fff' d='M12 2c1 4 6 6 6 12a6 6 0 0 1-12 0c0-3 2-5 3-6 0 2 1 3 2 3 0-4-1.2-6 1-9z'/>"),
            "CONSTRUCTOR", machineSvg("#e0a030",
                    "<circle cx='12' cy='12' r='7.5' fill='none' stroke='#fff' stroke-width='4' stroke-dasharray='2.95 2.95'/>"
                            + "<circle cx='12' cy='12' r='6' fill='#fff'/><circle cx='12' cy='12' r='2.4' fill='rgba(0,0,0,0.45)'/>"));

    private static String machineSvg(String color, String glyph) {
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'>"
                + "<rect width='24' height='24' rx='4' fill='" + color + "'/>"
                + "<rect y='22' width='24' height='2' fill='rgba(0,0,0,0.25)'/>"
                + "<g transform='translate(4.56 4.56) scale(0.62)'>" + glyph + "</g></svg>";
        return "data:image/svg+xml;base64," + java.util.Base64.getEncoder().encodeToString(svg.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    // "Make it yours": two choices as cards, they change the page right away (same as the settings menu)
    private static Div firstSetup(CalculatorState state, TopBar topBar) {
        Div dark = card("Dark", swatch("pl-first-swatch-dark"));
        Div light = card("Light", swatch("pl-first-swatch-light"));
        Div drawn = card("PioneerLab", samples(Icons::drawnUrl, DRAWN_MACHINES::get));
        boolean available = Icons.gamePicturesAvailable();
        // without the game pictures on the server the card shows the drawn ones (it is disabled then anyway)
        Div game = available ? card("From the game", samples(r -> "icons/official/resources/" + r.name() + ".png",
                m -> "icons/official/machines/" + m + ".png")) : card("From the game", samples(Icons::drawnUrl, DRAWN_MACHINES::get));
        Runnable mark = () -> {
            active(dark, !topBar.isLight());
            active(light, topBar.isLight());
            active(drawn, !state.isGamePictures());
            active(game, state.isGamePictures());
        };
        dark.addClickListener(e -> { topBar.setLight(false, true); mark.run(); });
        light.addClickListener(e -> { topBar.setLight(true, true); mark.run(); });
        drawn.addClickListener(e -> { topBar.setGamePictures(false); mark.run(); });
        if (available) {
            game.addClickListener(e -> { topBar.setGamePictures(true); mark.run(); });
            game.getElement().setAttribute("title", "Item icons and building pictures from Satisfactory (© Coffee Stain Studios)");
        } else {
            game.addClassName("pl-first-disabled");
            game.getElement().setAttribute("title", "The game pictures are not installed on this server");
        }
        drawn.getElement().setAttribute("title", "Simple drawn icons");
        mark.run();

        Span title = new Span("Make it yours");
        title.addClassName("pl-help-title");
        Span hint = new Span("You can change both later with the gear in the top right corner.");
        hint.addClassName("pl-first-hint");
        Div box = new Div(title, choice("Theme", dark, light), choice("Icons", game, drawn), hint);
        box.addClassName("pl-first");
        return box;
    }

    private static Div choice(String label, Div first, Div second) {
        Span name = new Span(label);
        name.addClassName("pl-first-label");
        Div cards = new Div(first, second);
        cards.addClassName("pl-first-cards");
        Div row = new Div(name, cards);
        row.addClassName("pl-first-row");
        return row;
    }

    private static Div card(String label, com.vaadin.flow.component.Component picture) {
        Span name = new Span(label);
        name.addClassName("pl-first-name");
        Div card = new Div(picture, name);
        card.addClassName("pl-first-card");
        card.getElement().setAttribute("role", "button");
        card.getElement().setAttribute("tabindex", "0");
        // Enter / Space like a button
        card.getElement().executeJs("this.addEventListener('keydown', e => { if (e.key === 'Enter' || e.key === ' ') "
                + "{ e.preventDefault(); this.click(); } })");
        return card;
    }

    private static void active(Div card, boolean on) {
        card.getElement().getClassList().set("pl-first-active", on);
        card.getElement().setAttribute("aria-pressed", String.valueOf(on));
    }

    private static Span swatch(String className) {
        Span bar = new Span();
        bar.addClassName("pl-first-swatch-bar");
        Span box = new Span();
        box.addClassName("pl-first-swatch-box");
        Span swatch = new Span(bar, box);
        swatch.addClassNames("pl-first-swatch", className);
        return swatch;
    }

    private static Div samples(java.util.function.Function<Resource, String> item, java.util.function.Function<String, String> machine) {
        Div icons = new Div();
        icons.addClassName("pl-first-samples");
        for (Resource r : SAMPLE_ITEMS) {
            icons.add(sample(item.apply(r), r.getDisplayName()));
        }
        for (String m : SAMPLE_MACHINES) {
            icons.add(sample(machine.apply(m), m));
        }
        return icons;
    }

    private static com.vaadin.flow.component.html.Image sample(String url, String alt) {
        com.vaadin.flow.component.html.Image image = new com.vaadin.flow.component.html.Image(url, alt);
        image.setWidth("30px");
        image.setHeight("30px");
        image.addClassName("pl-first-sample");
        return image;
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
