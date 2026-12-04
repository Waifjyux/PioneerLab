package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ClientCallable;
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
import java.util.Map;
import java.util.function.Predicate;

/**
 * Guided tour in a practice world that is never saved ({@link CalculatorState#forTutorial}, address /tutorial): a
 * small panel in the top right corner with one short step at a time. The thing the step is about glows and is the
 * only thing that can be clicked (user 2026-12-04: "nothing else can be selected than what is highlighted"): a click
 * guard in the browser swallows every press outside the glowing elements, the step's extra allowed places and the
 * tutorial panel (the mouse wheel and dragging empty space to move around still work). A step goes on by itself when
 * the world shows that it is done (checked after every change) or, for things only the browser knows (a drawer that
 * was opened), when the browser reports it. Close = back to the own world.
 */
class Tutorial extends Div {

    // what glows (and can be clicked): css selector, optional regex for the element's own text (buttons)
    record Target(String selector, String text) {
        static Target of(String selector) {
            return new Target(selector, null);
        }
    }

    // done: checked on the world after every change; seen: css selector the browser reports once it matched for a
    // moment (e.g. the World drawer is open); allow: more places that can be pressed without glowing (handles, ...);
    // neither done nor seen = the last step
    record Step(String title, String text, Predicate<CalculatorState> done, String seen, List<Target> targets,
                List<String> allow) {
    }

    private static final Target BUILD_TAB = Target.of(".pl-drawer-left .pl-drawer-tab");
    private static final Target NEW_FACTORY = Target.of(".pl-new-factory");
    private static final Target BAR_COMBO = Target.of(".pl-selection vaadin-combo-box");
    private static final String HANDLES = ".react-flow__node .react-flow__handle";

    // an entry in an open dropdown (the others can not be clicked)
    private static Target item(String name) {
        return new Target("vaadin-combo-box-item", "^" + name);  // plain names, no regex characters
    }

    private static Target tile(String name) {
        return Target.of(".pl-tile[title='" + name + "']");
    }

    static final List<Step> STEPS = List.of(
            new Step("Welcome, pioneer!",
                    "A quick practice round, nothing here is saved. First: move the mouse onto World on the right edge. "
                            + "Your game settings live there: which miners, belts and pipes you have unlocked.",
                    null, ".pl-drawer-right:hover", List.of(Target.of(".pl-drawer-right .pl-drawer-tab")), List.of()),
            new Step("Make a factory",
                    "Now Build on the left edge: click + New factory.",
                    s -> !s.getSave().getFactories().isEmpty(), null, List.of(BUILD_TAB, NEW_FACTORY), List.of()),
            new Step("Place a miner",
                    "Drag the Miner Mk.1 from Build into the box.",
                    s -> has(s, m -> m.getMachine() == Machines.MINER_MK1), null,
                    List.of(BUILD_TAB, tile("Miner Mk.1")), List.of()),
            new Step("Mine iron",
                    "Pick Iron Ore in the bar at the bottom.",
                    s -> has(s, m -> m.getExtractedResource() == Resource.IRON_ORE), null,
                    List.of(BAR_COMBO, item("Iron Ore")), List.of()),
            new Step("Place a smelter",
                    "Drag a Smelter into the cell below the miner.",
                    s -> has(s, m -> m.getMachine() == Machines.SMELTER), null,
                    List.of(BUILD_TAB, tile("Smelter")), List.of()),
            new Step("Connect them",
                    "Drag from the dot at the bottom of the miner to the top of the smelter. It picks Iron Ingot by itself.",
                    s -> connected(s, Resource.IRON_ORE, Machines.SMELTER), null, List.of(Target.of(HANDLES)), List.of()),
            new Step("Make plates",
                    "Drag a Constructor below the smelter, connect it the same way and pick Iron Plate.",
                    s -> constructors(s) >= 1, null,
                    List.of(BUILD_TAB, tile("Constructor"), Target.of(HANDLES), BAR_COMBO, item("Iron Plate")), List.of()),
            new Step("More smelters",
                    "The miner makes 60 ore, one smelter only uses 30. Click the smelter and set Machines to 2 with + "
                            + "in the bar.",
                    s -> has(s, m -> m.getMachine() == Machines.SMELTER && m.getQuantity() >= 2), null,
                    List.of(new Target(".react-flow__node[data-id^='m:0:'] .pl-machine", "Smelter"),
                            new Target(".pl-selection vaadin-integer-field", "^Machines")),
                    List.of()),
            new Step("Let Auto count",
                    "Now 60 ingots come out, the constructor uses 30. Click the constructor and press Auto -> "
                            + "Machines + adjust clock speed: it counts the machines for you.",
                    s -> has(s, m -> m.getMachine() == Machines.CONSTRUCTOR && m.getQuantity() >= 2), null,
                    List.of(new Target(".react-flow__node[data-id^='m:0:'] .pl-machine", "Constructor"),
                            new Target(".pl-selection vaadin-button", "^Auto$"),
                            new Target("vaadin-context-menu-item", "^Machines \\+ adjust clock speed$")),
                    List.of()),
            new Step("Like in the game",
                    "Click the name bar of the factory and switch it to Logistics: every machine on its own, with "
                            + "belts, splitters and mergers like you build them.",
                    s -> s.getSave().getFactories().getFirst().isLogisticsMode(), null,
                    List.of(Target.of(".react-flow__node[data-id='f:0'] .pl-factory-head"),
                            new Target(".pl-selection vaadin-button", "^Logistics$")), List.of()),
            new Step("Let it plan",
                    "Bigger chains are quicker: make a second factory (+ New factory), click Auto setup, pick an item "
                            + "and press Build.",
                    s -> s.getSave().getFactories().stream().skip(1).anyMatch(f -> f.getMachines().size() >= 3), null,
                    List.of(BUILD_TAB, NEW_FACTORY, new Target(".pl-selection vaadin-button", "^Auto setup$"),
                            new Target("vaadin-button", "^Build \\d+ buildings?$")),
                    // any item in the Auto setup dialog
                    List.of("vaadin-dialog-overlay", "vaadin-dialog", "vaadin-combo-box-item")),
            new Step("You are ready!",
                    "Ctrl + Z undoes anything, the ? at the top explains the rest. Your own world is saved by itself. "
                            + "Have fun building!",
                    null, null, List.of(), List.of()));

    // reached at these steps the view is fitted to everything (the constructor was below the selection bar, the
    // factory Auto setup built is usually outside the view)
    private static final java.util.Set<String> FIT_AT = java.util.Set.of("More smelters", "You are ready!");

    // when these steps are done nothing stays selected (user 2026-12-04: after "Make plates" and "More smelters" no machine is selected)
    private static final java.util.Set<String> DESELECT_AFTER = java.util.Set.of("Make plates", "More smelters");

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
        // glow + click guard + "seen", all from window.plTut (set with every step)
        getElement().executeJs("""
                const panel = this;
                const own = e => [...e.childNodes].filter(n => (n.nodeType === 1 || n.nodeType === 3) && n.nodeName !== 'VAADIN-TOOLTIP').map(n => n.textContent).join('').trim();
                // always fine: the tutorial, dropdowns of fields, menus, notifications, zoom buttons
                const always = ['.pl-tut', 'vaadin-combo-box-overlay', 'vaadin-select-overlay',
                    'vaadin-select-item', 'vaadin-context-menu-overlay', 'vaadin-context-menu-item', 'vaadin-notification-card',
                    '.react-flow__controls'];
                const allowed = (e, pan) => {
                    const t = window.plTut || {allow: []};
                    const list = always.concat(t.allow || []).concat(pan ? ['.react-flow__pane'] : []);
                    const path = e.composedPath();
                    const matches = n => list.some(s => { try { return n.matches(s) } catch (x) { return false } });
                    // an entry of a dropdown counts on its own (the list sits inside the glowing field)
                    const item = path.find(n => n instanceof Element && n.nodeName === 'VAADIN-COMBO-BOX-ITEM');
                    if (item) return item.classList.contains('pl-tut-glow') || matches(item);
                    return path.some(n => n instanceof Element
                        && (n.classList.contains('pl-tut-glow') || list.some(s => { try { return n.matches(s) } catch (x) { return false } })));
                };
                const nudge = () => {
                    panel.classList.remove('pl-tut-nudge'); void panel.offsetWidth; panel.classList.add('pl-tut-nudge');
                };
                if (window.plTutGuard) {
                    window.plTutGuard.forEach(([type, fn]) => window.removeEventListener(type, fn, true));
                }
                window.plTutGuard = [];
                const guard = (type, pan) => {
                    const fn = e => {
                        if (!window.plTut || allowed(e, pan)) return;
                        e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
                        if (type === 'pointerdown') nudge();
                    };
                    window.addEventListener(type, fn, {capture: true, passive: false});
                    window.plTutGuard.push([type, fn]);
                };
                // pressing on empty space moves the view (allowed), a click there would select / deselect (not)
                ['pointerdown', 'mousedown', 'touchstart'].forEach(type => guard(type, true));
                ['click', 'dblclick', 'contextmenu', 'dragstart'].forEach(type => guard(type, false));
                // keys: delete, undo, copy ... only while typing in a field
                const keys = e => {
                    if (!window.plTut) return;
                    const typing = e.composedPath().some(n => n instanceof Element && (n.matches('input, textarea')));
                    if (!typing && (e.key === 'Delete' || e.key === 'Backspace' || e.ctrlKey || e.metaKey)) {
                        e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
                    }
                };
                window.addEventListener('keydown', keys, true);
                window.plTutGuard.push(['keydown', keys]);

                clearInterval(window.plTutTimer);
                let seenFor = 0;
                window.plTutTimer = setInterval(() => {
                    const t = window.plTut || {targets: []};
                    const want = new Set();
                    for (const target of t.targets) {
                        const re = target.text ? new RegExp(target.text) : null;
                        document.querySelectorAll(target.selector).forEach(e => { if (!re || re.test(own(e))) want.add(e); });
                    }
                    document.querySelectorAll('.pl-tut-glow').forEach(e => { if (!want.has(e)) e.classList.remove('pl-tut-glow'); });
                    want.forEach(e => e.classList.add('pl-tut-glow'));
                    // a step the browser has to report: matched for about half a second
                    seenFor = t.seen && document.querySelector(t.seen) ? seenFor + 1 : 0;
                    if (seenFor === 2) panel.$server.seen(t.step);
                }, 250);""");
        sendStep();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        getElement().executeJs("window.plTut = null; clearInterval(window.plTutTimer); window.plTutTimer = null; "
                + "(window.plTutGuard || []).forEach(([type, fn]) => window.removeEventListener(type, fn, true)); "
                + "window.plTutGuard = null; "
                + "document.querySelectorAll('.pl-tut-glow').forEach(e => e.classList.remove('pl-tut-glow'))");
    }

    // the browser saw what the step asked for (e.g. the World drawer was opened)
    @ClientCallable
    private void seen(int step) {
        if (step == state.getTutorialStep() && STEPS.get(step).seen() != null) {
            state.setTutorialStep(Math.min(step + 1, STEPS.size() - 1));
            render(true);
            check();
        }
    }

    // a task step is done: go on (several at once when the world already shows the next ones)
    private void check() {
        int step = state.getTutorialStep();
        int before = step;
        while (step < STEPS.size() - 1 && STEPS.get(step).done() != null && done(STEPS.get(step), state)) {
            step++;
        }
        if (step != before) {
            boolean deselect = STEPS.subList(before, step).stream().anyMatch(s -> DESELECT_AFTER.contains(s.title()));
            state.setTutorialStep(step);
            render(true);
            if (deselect) {
                // after the change that finished the step (not inside its event): nothing selected, the next step
                // starts with a click on the next machine
                getUI().ifPresent(ui -> ui.access(state::clearSelection));
            }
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
        if (index > 0 && index < STEPS.size() - 1) {
            Button back = new Button("Back", e -> go(index - 1));
            back.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            buttons.add(back);
        }
        if (index < STEPS.size() - 1) {
            Button skip = new Button("Skip", e -> {
                go(index + 1);
                check();
            });
            skip.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            skip.setTooltipText("Go on without doing it (later steps may need it)");
            buttons.add(skip);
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
            minimized = false;
            getElement().getClassList().remove("pl-tut-min");
            if (FIT_AT.contains(step.title())) {
                // the factory Auto setup just built is usually outside the view: show everything
                getElement().executeJs("setTimeout(() => window.dispatchEvent(new Event('pl-fit-view')), 300)");
            }
        }
        sendStep();
    }

    // what the browser needs for this step; the last step guards nothing (the world is free to look at)
    private void sendStep() {
        int index = Math.min(state.getTutorialStep(), STEPS.size() - 1);
        Step step = STEPS.get(index);
        boolean last = index == STEPS.size() - 1;
        String json = last ? "null" : JSON.writeValueAsString(Map.of("step", index, "targets", step.targets(),
                "allow", step.allow(), "seen", step.seen() == null ? "" : step.seen()));
        getElement().executeJs("window.plTut = JSON.parse($0)", json);
    }

    // back to the own world, the practice world is gone
    private void leave() {
        CalculatorState.endTutorial();
        getUI().ifPresent(ui -> ui.getPage().setLocation("/"));
    }

    // ---------- Checks on the world ----------

    // a machine in the first factory
    private static boolean has(CalculatorState s, Predicate<FactoryMachine> test) {
        List<Factory> factories = s.getSave().getFactories();
        return !factories.isEmpty() && factories.getFirst().getMachines().stream().anyMatch(test);
    }

    // a belt of this resource goes into a machine of this type (first factory)
    private static boolean connected(CalculatorState s, Resource resource, Machines target) {
        Factory f = s.getSave().getFactories().getFirst();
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
        Factory f = s.getSave().getFactories().getFirst();
        return f.getMachines().stream()
                .filter(m -> m.getMachine() == Machines.CONSTRUCTOR && m.getRecipe() != null)
                .filter(m -> f.getConnections().stream().anyMatch(c -> c.toMachineId() == m.getId()
                        && c.resource() == Resource.IRON_INGOT))
                .count();
    }
}
