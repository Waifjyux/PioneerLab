package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.function.Predicate;

/**
 * Guided tour in a practice world that is never saved ({@link CalculatorState#forTutorial}, address /tutorial): a
 * small panel in the top right corner with one step at a time. Steps with a task go on by themselves as soon as the
 * world shows that it is done (checked after every change), the others have "Next". The button / field the step is
 * about glows (css class set in the browser, also on elements that are drawn later). Close = back to the own world.
 */
class Tutorial extends Div {

    // what glows: css selector, optional regex for the trimmed text of the element (buttons)
    record Target(String selector, String text) {
        static Target of(String selector) {
            return new Target(selector, null);
        }
    }

    // done == null: an explanation with "Next"
    record Step(String title, String text, Predicate<CalculatorState> done, List<Target> targets) {
    }

    private static final Target BUILD_TAB = Target.of(".pl-drawer-left .pl-drawer-tab");
    private static final Target NEW_FACTORY = Target.of(".pl-new-factory");
    private static final Target BAR_COMBO = Target.of(".pl-selection vaadin-combo-box");

    static final List<Step> STEPS = List.of(
            new Step("Welcome, pioneer!",
                    "This tutorial builds a small iron factory with you: miner, smelter, constructors, then a whole "
                            + "chain planned by Auto setup and the logistics mode. This is a practice world, nothing here "
                            + "is saved and your own world stays as it is. Close the tutorial any time with the X.",
                    null, List.of()),
            new Step("Look around",
                    "The whole screen is the grid. Drag empty space to move around, the mouse wheel zooms. Panels slide "
                            + "in from the edges: Build on the left, World on the right, Table at the bottom.",
                    null, List.of(BUILD_TAB, Target.of(".pl-drawer-tab"))),
            new Step("Make a factory",
                    "Move the mouse onto the Build tab on the left edge and click + New factory. A factory is a box on "
                            + "the grid, everything in it is one place in your game.",
                    s -> !s.getSave().getFactories().isEmpty(), List.of(BUILD_TAB, NEW_FACTORY)),
            new Step("Place a miner",
                    "Open Build again and drag a Miner Mk.1 into the factory box. Machines snap to the grid cells.",
                    s -> has(s, 0, m -> m.getMachine() == Machines.MINER_MK1 || m.getMachine() == Machines.MINER_MK2
                            || m.getMachine() == Machines.MINER_MK3),
                    List.of(BUILD_TAB, Target.of(".pl-tile[title='Miner Mk.1']"))),
            new Step("Mine iron ore",
                    "The miner is selected, its settings are in the bar at the bottom. Pick Iron Ore as the resource. "
                            + "A Miner Mk.1 on a normal node makes 60 ore per minute.",
                    s -> has(s, 0, m -> m.getExtractedResource() == Resource.IRON_ORE), List.of(BAR_COMBO)),
            new Step("Place a smelter",
                    "Drag a Smelter from Build into the cell below the miner.",
                    s -> has(s, 0, m -> m.getMachine() == Machines.SMELTER),
                    List.of(BUILD_TAB, Target.of(".pl-tile[title='Smelter']"))),
            new Step("Connect them",
                    "Drag from the ore chip at the bottom of the miner (its output) to the top of the smelter (its "
                            + "input). The amount is set for you, and the smelter picks its recipe from the belt: Iron Ingot.",
                    s -> connected(s, Resource.IRON_ORE, Machines.SMELTER), List.of()),
            new Step("Plates from ingots",
                    "Place a Constructor below the smelter and connect the ingots to it. Ingots can become plates or "
                            + "rods, so this time you choose: click the constructor and pick Iron Plate in the bar.",
                    s -> constructors(s) >= 1,
                    List.of(BUILD_TAB, Target.of(".pl-tile[title='Constructor']"), BAR_COMBO)),
            new Step("Rods too",
                    "Add a second Constructor next to the first one, connect the ingots to it as well and pick Iron Rod. "
                            + "The smelter now shares its ingots between both belts.",
                    s -> constructors(s) >= 2,
                    List.of(BUILD_TAB, Target.of(".pl-tile[title='Constructor']"), BAR_COMBO)),
            new Step("Read the colors",
                    "Chips show what goes in and out per minute. Green = fully connected, orange = only partly, yellow "
                            + "= more than needed (just a hint). One smelter makes 30 ingots, the constructors want 45, "
                            + "and the miner still has 30 ore left.",
                    null, List.of(Target.of(".pl-chip"))),
            new Step("Let Auto count",
                    "Click the miner, then the smelter, and press Auto next to Machines -> Machines + adjust clock speed. "
                            + "Auto counts from the neighbour you clicked last: all 60 ore are used, you get 2 smelters.",
                    s -> has(s, 0, m -> m.getMachine() == Machines.SMELTER && m.getQuantity() >= 2),
                    List.of(new Target(".pl-selection vaadin-button", "^Auto$"),
                            new Target("vaadin-context-menu-item", "^Machines \\+ adjust clock speed$"))),
            new Step("Send the rest out",
                    "Click the name bar of the factory and press Connect to ports. What is left goes to the output port "
                            + "at the bottom of the box, from there other factories can take it.",
                    s -> s.getSave().getFactories().get(0).hasPorts(),
                    List.of(Target.of(".pl-factory-head"), new Target(".pl-selection vaadin-button", "^Connect to ports$"))),
            new Step("Now let it plan",
                    "Building by hand is good to understand it, bigger chains are quicker with Auto setup. Make a second "
                            + "factory: Build on the left, + New factory.",
                    s -> s.getSave().getFactories().size() >= 2, List.of(BUILD_TAB, NEW_FACTORY)),
            new Step("Auto setup",
                    "With the new factory selected, click Auto setup in the bar. Pick an item, e.g. Reinforced Iron Plate, "
                            + "and how many per minute. The dialog shows every machine it will build, then press Build.",
                    s -> s.getSave().getFactories().stream().skip(1).anyMatch(f -> f.getMachines().size() >= 3),
                    List.of(new Target(".pl-selection vaadin-button", "^Auto setup$"),
                            new Target("vaadin-button", "^Build \\d+ buildings?$"))),
            new Step("Logistics mode",
                    "In the game every machine stands on its own, fed by splitters and mergers. With the factory "
                            + "selected, switch from Simple to Logistics in the bar: belts, splitters and mergers are laid "
                            + "for you and the flow is simulated like in the game.",
                    s -> s.getSave().getFactories().stream().anyMatch(Factory::isLogisticsMode),
                    List.of(new Target(".pl-selection vaadin-button", "^Logistics$"))),
            new Step("Belts have tiers",
                    "Click one of the belts. The bar shows how full it is and the belt tiers Mk.1 to Mk.6: a too small "
                            + "belt turns yellow and slows everything behind it. Splitters (orange) and mergers (green) can "
                            + "be dragged from Build and turned.",
                    s -> s.getSelectedBeltId() != null, List.of()),
            new Step("Good to know",
                    "Ctrl + Z undoes anything, also a mode switch. Drag from an output chip of one factory to the input "
                            + "chip of another to link them. Simple brings the clean view back, your logistics layout is "
                            + "kept. The ? in the top bar has all keys.",
                    null, List.of(Target.of(".pl-factory-chip"))),
            new Step("You are ready!",
                    "That was everything you need. Your own world is waiting: it is saved in this browser by itself. "
                            + "Have fun building, pioneer!",
                    null, List.of()));

    // reached after Auto setup: the view is fitted to all factories
    private static final String FIT_AT = "Logistics mode";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final CalculatorState state;
    private final Div body = new Div();
    private final Span counter = new Span();
    private final Div progress = new Div();
    private boolean minimized;

    Tutorial(CalculatorState state) {
        this.state = state;
        addClassName("pl-tut");

        Span title = new Span(VaadinIcon.ACADEMY_CAP.create(), new Span("Tutorial"));
        title.addClassName("pl-tut-name");
        counter.addClassName("pl-tut-counter");
        Button minimize = new Button(VaadinIcon.MINUS.create(), e -> {
            minimized = !minimized;
            getElement().getClassList().set("pl-tut-min", minimized);
        });
        minimize.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
        minimize.setTooltipText("Fold in / out");
        Button close = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> leave());
        close.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
        close.setTooltipText("Close the tutorial (back to your world, the practice world is thrown away)");
        Div head = new Div(title, counter, minimize, close);
        head.addClassName("pl-tut-head");
        progress.addClassName("pl-tut-progress");
        Div track = new Div(progress);
        track.addClassName("pl-tut-track");
        body.addClassName("pl-tut-body");
        add(head, track, body);

        state.addListener(this, change -> {
            if (change == CalculatorState.Change.DATA || change == CalculatorState.Change.SELECTION
                    || change == CalculatorState.Change.SAVE) {
                check();
            }
        });
        render(false);
    }

    @Override
    protected void onAttach(AttachEvent event) {
        // glow: re-applied twice a second, the graph and the selection bar draw their elements again and again
        getElement().executeJs("""
                if (!window.plTutTimer) {
                  window.plTutTimer = setInterval(() => {
                    const want = new Set();
                    // own text only: the tooltip of a Vaadin button is a child element with its text
                    const text = e => [...e.childNodes].filter(n => n.nodeName !== 'VAADIN-TOOLTIP').map(n => n.textContent).join('').trim();
                    for (const t of (window.plTutTargets || [])) {
                      const re = t.text ? new RegExp(t.text) : null;
                      document.querySelectorAll(t.selector).forEach(e => {
                        if (!re || re.test(text(e))) want.add(e);
                      });
                    }
                    document.querySelectorAll('.pl-tut-glow').forEach(e => { if (!want.has(e)) e.classList.remove('pl-tut-glow'); });
                    want.forEach(e => e.classList.add('pl-tut-glow'));
                  }, 500);
                }""");
        targets();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        getElement().executeJs("window.plTutTargets = []; clearInterval(window.plTutTimer); window.plTutTimer = null; "
                + "document.querySelectorAll('.pl-tut-glow').forEach(e => e.classList.remove('pl-tut-glow'))");
    }

    // a task step is done: go on (several at once when the world already shows the next ones, e.g. the recipe that
    // was picked by itself when connecting)
    private void check() {
        int step = state.getTutorialStep();
        int before = step;
        while (step < STEPS.size() && STEPS.get(step).done() != null && done(STEPS.get(step), state)) {
            step++;
        }
        if (step != before) {
            state.setTutorialStep(Math.min(step, STEPS.size() - 1));
            render(true);
        }
    }

    private static boolean done(Step step, CalculatorState state) {
        try {
            return step.done().test(state);
        } catch (RuntimeException ex) {
            return false;  // e.g. the factory was deleted
        }
    }

    private void go(int step) {
        state.setTutorialStep(Math.max(0, Math.min(step, STEPS.size() - 1)));
        render(false);
    }

    private void render(boolean solved) {
        int index = Math.min(state.getTutorialStep(), STEPS.size() - 1);
        Step step = STEPS.get(index);
        counter.setText((index + 1) + " / " + STEPS.size());
        progress.getStyle().set("width", (100.0 * (index + 1) / STEPS.size()) + "%");
        body.removeAll();

        Span title = new Span(step.title());
        title.addClassName("pl-tut-title");
        Span text = new Span(step.text());
        text.addClassName("pl-tut-text");
        body.add(title, text);

        Div buttons = new Div();
        buttons.addClassName("pl-tut-buttons");
        if (index > 0) {
            Button back = new Button("Back", e -> go(index - 1));
            back.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            buttons.add(back);
        }
        if (step.done() != null) {
            Span waiting = new Span(VaadinIcon.HAND.create(), new Span("Your turn, goes on by itself"));
            waiting.addClassName("pl-tut-waiting");
            Button skip = new Button("Skip", e -> go(index + 1));
            skip.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            skip.setTooltipText("Go on without doing it (later steps may need it)");
            buttons.add(waiting, skip);
        } else if (index < STEPS.size() - 1) {
            Button next = new Button("Next", VaadinIcon.ARROW_RIGHT.create(), e -> {
                go(index + 1);
                check();
            });
            next.setIconAfterText(true);
            next.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            buttons.add(next);
        } else {
            Button finish = new Button("Back to my world", VaadinIcon.CHECK.create(), e -> leave());
            finish.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            buttons.add(finish);
        }
        body.add(buttons);

        // a short green flash: the last task was done
        getElement().getClassList().remove("pl-tut-solved");
        if (solved) {
            getElement().executeJs("void this.offsetWidth; this.classList.add('pl-tut-solved')");
            if (step.title().equals(FIT_AT)) {
                // the factory Auto setup just built is usually outside the view: show everything
                getElement().executeJs("setTimeout(() => window.dispatchEvent(new Event('pl-fit-view')), 300)");
            }
            minimized = false;
            getElement().getClassList().remove("pl-tut-min");
        }
        targets();
    }

    private void targets() {
        int index = Math.min(state.getTutorialStep(), STEPS.size() - 1);
        getElement().executeJs("window.plTutTargets = JSON.parse($0)", JSON.writeValueAsString(STEPS.get(index).targets()));
    }

    // back to the own world, the practice world is gone
    private void leave() {
        CalculatorState.endTutorial();
        getUI().ifPresent(ui -> ui.getPage().setLocation("/"));
    }

    // ---------- Checks on the world ----------

    private static boolean has(CalculatorState s, int factory, Predicate<FactoryMachine> test) {
        List<Factory> factories = s.getSave().getFactories();
        return factories.size() > factory && factories.get(factory).getMachines().stream().anyMatch(test);
    }

    // a belt of this resource goes into a machine of this type (first factory)
    private static boolean connected(CalculatorState s, Resource resource, Machines target) {
        Factory f = s.getSave().getFactories().get(0);
        for (Connection c : f.getConnections()) {
            if (c.resource() == resource && c.toMachineId() >= 0) {
                FactoryMachine to = f.getMachine(c.toMachineId());
                if (to != null && to.getMachine() == target) {
                    return true;
                }
            }
        }
        return false;
    }

    // constructors in the first factory that get ingots and have a recipe
    private static long constructors(CalculatorState s) {
        Factory f = s.getSave().getFactories().get(0);
        return f.getMachines().stream()
                .filter(m -> m.getMachine() == Machines.CONSTRUCTOR && m.getRecipe() != null)
                .filter(m -> f.getConnections().stream().anyMatch(c -> c.toMachineId() == m.getId()
                        && c.resource() == Resource.IRON_INGOT))
                .count();
    }
}
