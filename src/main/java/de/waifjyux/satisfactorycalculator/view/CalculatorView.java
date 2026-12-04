package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.server.VaadinSession;
import de.waifjyux.satisfactorycalculator.VisitorGuard;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.WildcardParameter;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSession;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSessions;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorld;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorlds;
import de.waifjyux.satisfactorycalculator.backend.session.Profile;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineQualityPowerProduction;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLink;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.logistics.Belt;
import de.waifjyux.satisfactorycalculator.backend.logistics.End;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsBuilder;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsSections;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsEditor;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsSimulation;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsRouter;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsRoutes;
import de.waifjyux.satisfactorycalculator.backend.logistics.Part;
import de.waifjyux.satisfactorycalculator.backend.logistics.PartType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The calculator: the whole screen is the grid. Machine palette on the left edge and world settings on the right
 * edge slide in on hover, the settings of the selected thing appear as a bar at the bottom.
 * "/" = the private world of this browser used last (an unsaved one if there is none, stored with its first change),
 * "/w/{uuid}" = a private world (only for the browser that owns it, see Owner), "/{uuid}" = a Plan together session
 * (name + password first, see PlanLogin).
 */
@Route("")
@PageTitle("PioneerLab")
public class CalculatorView extends Div implements HasUrlParameter<String> {

    private static final float EPSILON = 0.001f;

    // Layout (px). The grid cell is the size of one machine, machines snap cell by cell. A factory box is wrapped
    // around its machine cells (+ padding, header for the name, footer for the summary). Same values in factory-graph.tsx.
    static final int CELL_WIDTH = 260;
    static final int CELL_HEIGHT = 240;
    static final int PADDING = 60;
    static final int HEADER = 60;
    static final int FOOTER = 60;
    static final int MIN_FACTORY_WIDTH = CELL_WIDTH + 2 * PADDING;
    static final int MIN_FACTORY_HEIGHT = CELL_HEIGHT + HEADER + FOOTER;
    // logistics mode: free cells are split into 4 x 3 sub cells for splitters / mergers / junctions
    static final int SUB_WIDTH = LogisticsGrid.SUB_WIDTH;
    static final int SUB_HEIGHT = LogisticsGrid.SUB_HEIGHT;
    static final String PART_TYPE = "PART:";

    private static final List<FactoryGraph.PaletteEntry> PALETTE = java.util.stream.Stream.concat(
            Arrays.stream(Machines.values())
                    .map(m -> new FactoryGraph.PaletteEntry(m.name(), m.getMachine().getName(), Format.category(m))),
            Arrays.stream(PartType.values())
                    .map(t -> new FactoryGraph.PaletteEntry(PART_TYPE + t.name(), t.getDisplayName(), "Logistics mode")))
            .toList();

    private static final List<String> FLUIDS = Arrays.stream(Resource.values())
            .filter(Resource::isFluid).map(Resource::name).toList();

    // per visitor, survives a reload of the page (null when the server is full, see VisitorGuard, or before the
    // login of a Plan together session)
    private CalculatorState state;
    private final PlanSessions sessions;
    private final PrivateWorlds worlds;
    private final FactoryGraph graph = new FactoryGraph();
    // counts up with every model, so the client also re-renders when nothing changed (e.g. an undone move)
    private long modelVersion;
    private String shownParameter;
    private boolean shown;
    private boolean viewAttached;

    public CalculatorView(PlanSessions sessions, PrivateWorlds worlds) {
        this.sessions = sessions;
        this.worlds = worlds;
        setSizeFull();
        addClassName("pl-app");
    }

    @Override
    public void setParameter(BeforeEvent event, @WildcardParameter String path) {
        String parameter = path == null || path.isEmpty() ? null : path;
        // the unsaved world became a private world: only the address changed (replaceState), nothing to do
        if (shown && state != null && state.getWorld() != null && ("w/" + state.getWorld().getId()).equals(parameter)) {
            shownParameter = parameter;
            return;
        }
        if (shown) {
            // another address in the same view (e.g. browser back, "Back to PioneerLab" on "Session not found"): start
            // fresh at that address. Not reload(): after a router link the address bar still shows the old address
            // at this moment, the page came back with "Session not found" again
            if (!java.util.Objects.equals(parameter, shownParameter)) {
                event.getUI().getPage().setLocation("/" + event.getLocation().getPathWithQueryParameters());
            }
            return;
        }
        Profile profile = worlds.profile(Owner.key());
        if (parameter == null) {
            // the world used last; "/" stays the address of the unsaved world when there is none
            String last = profile == null ? null : profile.getWorlds().stream().map(Profile.Entry::id)
                    .filter(id -> worlds.open(profile, id) != null).findFirst().orElse(null);
            if (last != null) {
                event.forwardTo("w/" + last);
                return;
            }
            shown = true;
            shownParameter = null;
            if (isBusy(VaadinSession.getCurrent().getAttribute(CalculatorState.class) == null)) {
                return;
            }
            show(CalculatorState.unsaved(worlds, profile));
            return;
        }
        shown = true;
        shownParameter = parameter;
        if ("tutorial".equals(parameter)) {
            // practice world, never stored (help dialog -> Start the tutorial)
            show(CalculatorState.forTutorial(false));
            return;
        }
        if (parameter.startsWith("w/")) {
            String worldId = PlanSessions.normalize(parameter.substring(2));
            PrivateWorld world = worldId == null ? null : worlds.open(profile, worldId);
            if (world == null) {
                add(PlanLogin.worldNotFound());
                return;
            }
            show(CalculatorState.forWorld(worlds, profile, world));
            return;
        }
        String id = PlanSessions.normalize(parameter);
        if (id == null) {
            event.rerouteToError(NotFoundException.class);
            return;
        }
        PlanSession plan = sessions.find(id);
        if (plan == null) {
            add(PlanLogin.notFound());
            return;
        }
        CalculatorState existing = CalculatorState.forPlan(id);
        if (existing != null && existing.isStale(plan)) {
            // the session left the memory in between (or this visitor left it): same name again if it is free
            String name = existing.getMember().getName();
            existing.leavePlan();
            existing = CalculatorState.joinPlan(plan, plan.nameTaken(name) ? plan.suggestName() : name);
        }
        if (existing != null) {
            worlds.touchTogether(profile, id, null);
        }
        if (existing != null) {
            show(existing);
        } else if (!isBusy(true)) {
            add(new PlanLogin(sessions, worlds, id, logged -> {
                removeAll();
                show(logged);
            }));
        }
    }

    // new visitors wait when the server is full, visitors that already work go on
    private boolean isBusy(boolean newVisitor) {
        if (newVisitor && VisitorGuard.isFull()) {
            Div busy = new Div(new H2("PioneerLab is busy right now"),
                    new Paragraph("A lot of people are planning factories at the moment. Please try again in a few minutes."));
            busy.addClassName("pl-busy");
            add(busy);
            return true;
        }
        return false;
    }

    @Override
    protected void onAttach(AttachEvent event) {
        // the key of this browser is renewed; when only localStorage still had it (cookie gone), the page is loaded
        // again, now with the worlds of this browser
        Owner.refresh(event.getUI(), () -> {
            if (worlds.profile(Owner.key()) != null) {
                event.getUI().getPage().reload();
            }
        });
        if (state != null && !viewAttached) {
            viewAttached = true;
            state.attachView(event.getUI());
        }
    }

    @Override
    protected void onDetach(DetachEvent event) {
        if (state != null && viewAttached) {
            viewAttached = false;
            state.detachView(event.getUI());
        }
    }

    private void show(CalculatorState state) {
        this.state = state;
        if (isAttached() && !viewAttached) {
            viewAttached = true;
            state.attachView(getUI().orElseThrow());
        }

        graph.setSizeFull();
        // top bar, below it the grid with the drawers and the selection bar on top
        Div stage = new Div(graph, new WorldPanel(state), new TablePanel(state), new SelectionBar(state, this::openAutoSetup, this::duplicateSelection, this::logisticsAction));
        stage.addClassName("pl-stage");
        if (state.isTutorial()) {
            stage.add(new Tutorial(state));
        }
        add(new TopBar(state, sessions, worlds), stage);
        getElement().getClassList().set("pl-plan-mode", state.isPlanTogether());

        graph.onMove(this::moved);
        graph.onConnect(this::connect);
        graph.onBelt(this::belt);
        graph.onSelect(this::select);
        graph.onDelete(this::delete);
        graph.onSelectMany(this::selectMany);
        graph.onDuplicate(e -> duplicateSelection());
        graph.onDrop(this::drop);
        graph.onNewFactory(this::newFactory);
        graph.onHistory(e -> history(state, "redo".equals(e.action())));

        state.addListener(this, change -> {
            // the prompt after switching back to a kept logistics layout goes with the next change (a belt, Lay belts
            // again, anything): its choices would throw that change away
            if (lxPrompt != null && (change == CalculatorState.Change.DATA || change == CalculatorState.Change.SAVE)) {
                lxPrompt.close();
                lxPrompt = null;
            }
            updateGraph();
        });
        updateGraph();
    }

    // ---------- Graph events ----------

    // undo / redo (keyboard on the grid and the buttons in the top bar)
    static void history(CalculatorState state, boolean redo) {
        if (!(redo ? state.redo() : state.undo())) {
            Notifications.info(redo ? "Nothing to redo" : "Nothing to undo");
        }
    }

    private void newFactory(FactoryGraph.NewFactoryEvent event) {
        List<Factory> factories = state.getSave().getFactories();
        Factory factory = state.getSave().addFactory("Factory " + (factories.size() + 1), 0, 0);
        // the inside of the box starts on a grid cell; moved to the right until it does not overlap another factory
        factory.setPosition(Math.round((event.x() - MIN_FACTORY_WIDTH / 2.0 + PADDING) / CELL_WIDTH) * CELL_WIDTH - PADDING,
                Math.round((event.y() - MIN_FACTORY_HEIGHT / 2.0 + HEADER) / CELL_HEIGHT) * CELL_HEIGHT - HEADER);
        while (!layoutValid()) {
            factory.setPosition(factory.getX() + CELL_WIDTH, factory.getY());
        }
        state.dataChanged();
        state.selectFactory(factories.size() - 1);
    }

    private void drop(FactoryGraph.DropEvent event) {
        if (event.type().startsWith(PART_TYPE)) {
            dropPart(event);
            return;
        }
        Machines type;
        try {
            type = Machines.valueOf(event.type());
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (event.factory() < 0 || event.factory() >= state.getSave().getFactories().size()) {
            Notifications.error(state.getSave().getFactories().isEmpty()
                    ? "Create a factory first, then drag machines into it"
                    : "Drop the machine into a factory box");
            return;
        }
        Factory factory = state.getSave().getFactories().get(event.factory());
        FactoryMachine machine = factory.addMachine(type);
        // the grid cell below the mouse, must be free and the factory must not grow into another one
        if (factory.isLogisticsMode()) {
            // logistics mode: on the sub grid, the box starts at the sub cell under the mouse
            machine.setPosition(Math.floor(event.x() / SUB_WIDTH) * SUB_WIDTH, Math.floor(event.y() / SUB_HEIGHT) * SUB_HEIGHT);
        } else {
            machine.setPosition(Math.floor(event.x() / CELL_WIDTH) * CELL_WIDTH, Math.floor(event.y() / CELL_HEIGHT) * CELL_HEIGHT);
        }
        String problem = layoutProblem();
        if (problem != null) {
            factory.removeMachine(machine.getId());
            Notifications.error(problem);
            return;
        }

        // sensible defaults so a new machine works right away where there is only one choice
        if (type.is(MachineResourceExtraction.class)) {
            List<Resource> valid = type.as(MachineResourceExtraction.class).getValidResources();
            if (valid.size() == 1) {
                machine.setExtractedResource(valid.getFirst());
            }
        }
        if (type.is(MachineResourceExtraction.class) || type.is(MachineQualityPowerProduction.class)) {
            machine.setNodeQuality(ResourceQuality.NORMAL);
        }
        state.dataChanged();
        state.selectMachine(event.factory(), machine.getId());
    }

    // splitter / merger / junction from the palette: only in the logistics mode, on a free sub cell
    private void dropPart(FactoryGraph.DropEvent event) {
        PartType type;
        try {
            type = PartType.valueOf(event.type().substring(PART_TYPE.length()));
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (event.factory() < 0 || event.factory() >= state.getSave().getFactories().size()) {
            Notifications.error("Drop it into a factory box");
            return;
        }
        Factory factory = state.getSave().getFactories().get(event.factory());
        if (!factory.isLogisticsMode()) {
            Notifications.info("Splitters and mergers are part of the logistics mode: select the factory and switch "
                    + "it to Logistics first");
            return;
        }
        Part part = LogisticsEditor.addPart(factory, type, Math.floor(event.x() / SUB_WIDTH) * SUB_WIDTH,
                Math.floor(event.y() / SUB_HEIGHT) * SUB_HEIGHT);
        String problem = layoutProblem();
        if (problem != null) {
            LogisticsEditor.removePart(factory, part.getId());
            Notifications.error(problem);
            return;
        }
        state.dataChanged();
        state.selectPart(event.factory(), part.getId());
    }

    private void moved(FactoryGraph.MoveEvent event) {
        // remember where everything was, a move onto another machine / into another factory is undone
        Map<Object, double[]> before = new java.util.HashMap<>();
        for (Factory factory : state.getSave().getFactories()) {
            before.put(factory, new double[]{factory.getX(), factory.getY()});
            factory.getMachines().forEach(m -> before.put(m, new double[]{m.getX(), m.getY()}));
            if (factory.isLogisticsMode()) {
                factory.getLogistics().getParts().forEach(p -> before.put(p, new double[]{p.getX(), p.getY()}));
            }
        }
        for (FactoryGraph.Position position : event.nodes()) {
            PartRef part = PartRef.find(state, position.id());
            if (part != null) {
                part.part().setX(Math.round(position.x() / SUB_WIDTH) * (double) SUB_WIDTH);
                part.part().setY(Math.round(position.y() / SUB_HEIGHT) * (double) SUB_HEIGHT);
                continue;
            }
            NodeId id = NodeId.parse(position.id());
            if (id == null || id.factory() >= state.getSave().getFactories().size()) {
                continue;
            }
            Factory factory = state.getSave().getFactories().get(id.factory());
            if (id.machine() == null) {
                factory.setPosition(position.x(), position.y());
            } else {
                factory.getMachines().stream()
                        .filter(m -> m.getId() == id.machine())
                        .findFirst()
                        .ifPresent(m -> m.setPosition(position.x(), position.y()));
            }
        }
        java.util.Set<String> movedParts = new java.util.HashSet<>();
        event.nodes().forEach(n -> movedParts.add(n.id()));
        for (int i = 0; i < state.getSave().getFactories().size(); i++) {
            Factory factory = state.getSave().getFactories().get(i);
            if (factory.isLogisticsMode()) {
                takeParts(i, factory, before, movedParts);
            }
        }
        String problem = layoutProblem();
        if (problem != null) {
            for (Factory factory : state.getSave().getFactories()) {
                double[] f = before.get(factory);
                factory.setPosition(f[0], f[1]);
                factory.getMachines().forEach(m -> {
                    double[] p = before.get(m);
                    if (p != null) {
                        m.setPosition(p[0], p[1]);
                    }
                });
                if (factory.isLogisticsMode()) {
                    factory.getLogistics().getParts().forEach(part -> {
                        double[] p = before.get(part);
                        if (p != null) {
                            part.setX(p[0]);
                            part.setY(p[1]);
                        }
                    });
                }
            }
            Notifications.error(problem);
        } else {
            // a whole factory dragged by its header: the places kept for the other mode move along
            for (Factory factory : state.getSave().getFactories()) {
                double[] f = before.get(factory);
                if (factory.getMachines().isEmpty() || (f[0] == factory.getX() && f[1] == factory.getY())) {
                    continue;
                }
                double[] first = before.get(factory.getMachines().getFirst());
                double dx = factory.getMachines().getFirst().getX() - first[0];
                double dy = factory.getMachines().getFirst().getY() - first[1];
                boolean together = (dx != 0 || dy != 0) && factory.getMachines().stream().allMatch(m ->
                        Math.abs(m.getX() - before.get(m)[0] - dx) < 0.5 && Math.abs(m.getY() - before.get(m)[1] - dy) < 0.5);
                if (together) {
                    factory.shiftKept(dx, dy);
                }
            }
        }
        // the factory boxes grow / shrink around their machines (a move can be undone like every other change)
        state.dataChanged();
    }

    // Logistics mode: a moved machine takes its own splitters / mergers along (user 2026-12-02: "select several and
    // move does not work" - the machines moved, their manifold parts stayed behind and the belts ran across the whole
    // factory). Its own = wired to it and right above / below it (the free rows of its manifold, within its width).
    // Parts the user dragged himself stay where he put them.
    private static void takeParts(int index, Factory factory, Map<Object, double[]> before, java.util.Set<String> dragged) {
        de.waifjyux.satisfactorycalculator.backend.logistics.Logistics lx = factory.getLogistics();
        for (FactoryMachine m : factory.getMachines()) {
            double[] old = before.get(m);
            if (old == null || (old[0] == m.getX() && old[1] == m.getY())) {
                continue;
            }
            double dx = m.getX() - old[0];
            double dy = m.getY() - old[1];
            double width = LogisticsGrid.width(m);
            double height = LogisticsGrid.height();
            for (Part p : lx.getParts()) {
                double[] was = before.get(p);
                if (was == null || was[0] != p.getX() || was[1] != p.getY() || dragged.contains("p:" + index + ":" + p.getId())) {
                    continue;  // already moved (by the user or with another machine)
                }
                boolean under = was[0] + SUB_WIDTH > old[0] && was[0] < old[0] + width
                        && ((was[1] >= old[1] - LogisticsGrid.FREE_ROWS * SUB_HEIGHT && was[1] < old[1])
                        || (was[1] >= old[1] + height && was[1] < old[1] + height + LogisticsGrid.FREE_ROWS * SUB_HEIGHT));
                if (under && wired(lx, p.getId(), m.getId())) {
                    p.setX(was[0] + dx);
                    p.setY(was[1] + dy);
                }
            }
        }
    }

    // the part has a belt from / to the machine
    private static boolean wired(de.waifjyux.satisfactorycalculator.backend.logistics.Logistics lx, int part, int machine) {
        for (Belt b : lx.getBelts()) {
            boolean partEnd = (b.from().kind() == End.Kind.PART && b.from().id() == part) || (b.to().kind() == End.Kind.PART && b.to().id() == part);
            boolean machineEnd = (b.from().kind() == End.Kind.MACHINE && b.from().id() == machine) || (b.to().kind() == End.Kind.MACHINE && b.to().id() == machine);
            if (partEnd && machineEnd) {
                return true;
            }
        }
        return false;
    }

    // ---------- Auto setup ----------

    private void openAutoSetup(int factoryIndex) {
        Factory factory = state.getSave().getFactories().get(factoryIndex);
        String name = factory.getName();
        // the world may have been replaced while the dialog was open (Plan together, undo): the factory is looked up
        // again when the plan is built
        // the picked alternates belong to the world (live settings, the world may have been replaced meanwhile)
        AutoSetupDialog[] dialog = new AutoSetupDialog[1];
        dialog[0] = new AutoSetupDialog(factory, state.getSettings(), picked -> {
            state.getSettings().setSelectedAltRecipes(new java.util.TreeSet<>(picked));
            state.dataChanged();
        }, (belt, pipe) -> {
            SelectionBar.setWorldTiers(state.getSettings(), belt, pipe);
            state.dataChanged();
        }, plan -> {
            List<Factory> factories = state.getSave().getFactories();
            if (factoryIndex >= factories.size() || !java.util.Objects.equals(factories.get(factoryIndex).getName(), name)) {
                Notifications.error("The factory was changed or removed in the meantime, open Auto setup again");
                return;
            }
            Factory target = factories.get(factoryIndex);
            buildPlan(target, plan);
        });
        dialog[0].open();
    }

    // puts the plan into the factory below the machines that are already there, one row per step of the chain
    // (extractors on top, the target at the bottom), every row centred, each row sorted by where its consumers are
    private void buildPlan(Factory factory, ProductionPlanner.Plan plan) {
        boolean empty = factory.getMachines().isEmpty();
        double originX = empty ? factory.getX() + PADDING
                : factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double originY = empty ? factory.getY() + HEADER
                : factory.getMachines().stream().mapToDouble(FactoryMachine::getY).max().orElse(0) + CELL_HEIGHT;

        java.util.Set<FactoryMachine> placedBefore = new java.util.HashSet<>(factory.getMachines());
        PlanBuilder.Built built = PlanBuilder.buildAll(factory, plan);
        Map<Resource, FactoryMachine> created = built.steps();
        // auto setup is done on purpose: what comes from outside / the product go to the factory ports right away
        factory.connectPorts(state.getSettings());
        if (created.isEmpty() && built.generators() == null) {
            Notifications.info("Nothing to build, the machines in the factory already make enough");
            return;
        }
        // every new machine (chain, generators, what uses the left overs, pressurizers) arranged by its belts: rows
        // follow the flow, few crossings, short belts (FactoryLayout)
        List<FactoryMachine> fresh = factory.getMachines().stream().filter(m -> !placedBefore.contains(m)).toList();
        Map<FactoryMachine, de.waifjyux.satisfactorycalculator.backend.ui.FactoryLayout.Place> places =
                de.waifjyux.satisfactorycalculator.backend.ui.FactoryLayout.arrange(fresh, factory.getConnections(),
                        state.getSettings(), m -> 1, m -> 1, 0);
        places.forEach((m, p) -> m.setPosition(originX + p.x() * CELL_WIDTH, originY + p.row() * CELL_HEIGHT));

        // logistics mode: every machine on its own, belts as manifolds (a plan with too many machines stays simple)
        if (factory.isLogisticsMode()) {
            String tooBig = de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.logisticsProblem(factory);
            if (tooBig != null) {
                LogisticsBuilder.toSimple(factory, false);
                Notifications.info(tooBig + ". The factory stays in the simple mode.");
            } else {
                SelectionBar.applyWorldTiers(factory, state.getSettings());
                LogisticsBuilder.toLogistics(factory, state.getSettings(), true);
            }
        }
        // the factory grew: if it runs into another one, it moves to the right until there is room
        int moves = makeRoom(factory);
        // everything new, also the pressurizers
        int buildings = factory.getMachines().stream().filter(m -> !placedBefore.contains(m))
                .mapToInt(FactoryMachine::getQuantity).sum();
        String what = plan.request().power() != null ? Format.power(plan.request().power().megawatts())
                : Format.number(plan.request().amountPerMinute()) + " " + plan.request().target().getDisplayName() + " / min";
        Notifications.success("Built " + buildings + " buildings for " + what
                + (moves > 0 ? " (factory moved to make room)" : ""));
        state.dataChanged();
    }

    // moves the factory to the right until it does not overlap another one, returns how many cells it moved
    private int makeRoom(Factory factory) {
        int moves = 0;
        while (!layoutValid() && moves < 200) {
            shift(factory, CELL_WIDTH);
            moves++;
        }
        return moves;
    }

    // a group got wider (logistics mode): the machines right of it in the same row (and the parts in their columns of
    // the rows next to it) move right until nothing overlaps
    private static void makeRoomInRow(Factory factory, FactoryMachine grown) {
        // what lies right of the group in its rows (machines and parts whose box reaches into its height) moves right
        // as far as the group now covers it, on the grid of the mode
        double right = grown.getX() + width(factory, grown);
        double top = grown.getY();
        double bottom = top + height(factory, grown);
        double step = factory.isLogisticsMode() ? SUB_WIDTH : CELL_WIDTH;
        java.util.function.BiPredicate<Double, Double> inBand = (y, h) -> y < bottom - 1 && y + h > top + 1;
        double overlap = 0;
        for (FactoryMachine m : factory.getMachines()) {
            if (m != grown && inBand.test(m.getY(), height(factory, m)) && m.getX() > grown.getX() - 1 && m.getX() < right - 1) {
                overlap = Math.max(overlap, right - m.getX());
            }
        }
        if (factory.isLogisticsMode()) {
            for (Part p : factory.getLogistics().getParts()) {
                if (inBand.test(p.getY(), (double) SUB_HEIGHT) && p.getX() > grown.getX() - 1 && p.getX() < right - 1) {
                    overlap = Math.max(overlap, right - p.getX());
                }
            }
        }
        if (overlap <= 0) {
            return;
        }
        double dx = Math.ceil(overlap / step - 0.001) * step;
        double from = grown.getX() + 1;
        for (FactoryMachine m : factory.getMachines()) {
            if (m != grown && inBand.test(m.getY(), height(factory, m)) && m.getX() > from) {
                m.setPosition(m.getX() + dx, m.getY());
            }
        }
        if (factory.isLogisticsMode()) {
            for (Part p : factory.getLogistics().getParts()) {
                if (inBand.test(p.getY(), (double) SUB_HEIGHT) && p.getX() > from) {
                    p.setX(p.getX() + dx);
                }
            }
        }
    }

    // factories that overlap: the one further right moves right a cell at a time, until every box is free (a box
    // that grew pushes its neighbours away instead of jumping over them)
    private void pushOthers(int grown) {
        List<Factory> factories = state.getSave().getFactories();
        for (int guard = 0; guard < 2000; guard++) {
            boolean moved = false;
            for (int i = 0; i < factories.size() && !moved; i++) {
                for (int j = i + 1; j < factories.size() && !moved; j++) {
                    Rect a = bounds(factories.get(i));
                    Rect b = bounds(factories.get(j));
                    if (a.overlaps(b)) {
                        int move = b.x() > a.x() || (b.x() == a.x() && i == grown) ? j : i;
                        shift(factories.get(move), CELL_WIDTH);
                        moved = true;
                    }
                }
            }
            if (!moved) {
                return;
            }
        }
    }

    private static void shift(Factory factory, double dx) {
        factory.setPosition(factory.getX() + dx, factory.getY());  // an empty box is placed by its stored position
        factory.shiftKept(dx, 0);
        factory.getMachines().forEach(m -> m.setPosition(m.getX() + dx, m.getY()));
        if (factory.isLogisticsMode()) {
            factory.getLogistics().getParts().forEach(p -> p.setX(p.getX() + dx));
        }
    }

    // ---------- Logistics mode ----------

    // factory bar: "logistics" / "simple" switches the mode, "rebuild" lays all belts of the factory again
    void logisticsAction(int index, String action) {
        if (index >= state.getSave().getFactories().size()) {
            return;
        }
        Factory factory = state.getSave().getFactories().get(index);
        GameSettings settings = state.getSettings();
        if (action.startsWith("resized:")) {
            int id = Integer.parseInt(action.substring("resized:".length()));
            if (factory.getMachines().stream().anyMatch(m -> m.getId() == id)) {
                makeRoomInRow(factory, factory.getMachine(id));
            }
            pushOthers(index);
            state.dataChanged();
            return;
        }
        switch (action) {
            case "logistics" -> {
                String tooBig = de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.logisticsProblem(factory);
                if (tooBig != null) {
                    Notifications.error(tooBig);
                    return;
                }
                if (factory.getLogisticsSave() != null) {
                    backToLogistics(index, factory);
                    checkTiers(index, factory, null);
                    return;
                }
                Factory simple = factory.copy();
                LogisticsBuilder.toLogistics(factory, settings, true);
                factory.refresh(settings);
                int moves = makeRoom(factory);
                long parts = factory.getLogistics().getParts().size();
                Notifications.success("Logistics mode: " + factory.getLogistics().getBelts().size() + " belts / pipes"
                        + (parts > 0 ? ", " + parts + " splitters / mergers" : "")
                        + (moves > 0 ? " (factory moved to make room)" : ""));
                state.dataChanged();
                state.selectFactory(index);
                checkTiers(index, factory, simple);
                return;
            }
            case "simple" -> {
                factory.refresh(settings);
                LogisticsBuilder.toSimple(factory);
                makeRoom(factory);
                Notifications.success("Simple mode: belts, splitters and mergers are kept for the logistics mode");
            }
            case "balanced" -> {
                // after Auto balance: the connections hold the balanced amounts (not simulated again before), the
                // belts are laid from them so the new machines are connected too
                FactoryMachine selected = state.getSelectedMachine();
                SelectionBar.applyWorldTiers(factory, settings);
                LogisticsBuilder.rebuild(factory, settings);
                factory.refresh(settings);
                pushOthers(index);
                state.dataChanged();
                if (selected != null) {
                    state.selectMachine(index, selected.getId());
                }
                return;
            }
            case "rebuild" -> {
                factory.refresh(settings);
                SelectionBar.applyWorldTiers(factory, settings);
                LogisticsBuilder.rebuild(factory, settings);
                factory.refresh(settings);
                int moves = makeRoom(factory);
                Notifications.success("Belts laid again" + (moves > 0 ? " (factory moved to make room)" : ""));
                state.dataChanged();
                state.selectFactory(index);
                // the picked tiers may still be too slow (user 2026-12-04): the same check as after the switch
                checkTiers(index, factory, null);
                return;
            }
            default -> {
                return;
            }
        }
        state.dataChanged();
        state.selectFactory(index);
    }

    // After switching to the logistics mode (user 2026-12-04): are the belts / pipes the factory was laid with fast
    // enough? (a single machine connector needs more than the tier carries, or some belt is too small). If not, a
    // dialog offers the faster tiers (too slow ones greyed out); "Lay belts" lays the factory again with them, cancel
    // keeps it as it is. simple = the factory before the switch (laid again from it, arranged like a fresh switch),
    // null = a kept layout (laid again in place like "Lay belts again")
    private void checkTiers(int index, Factory factory, Factory simple) {
        GameSettings settings = state.getSettings();
        if (!factory.isLogisticsMode() || factory.getMachines().isEmpty()) {
            return;
        }
        var lx = factory.getLogistics();
        Transport beltLimit = lx.getMaxBelt() == null ? Transport.BELT_MK6 : lx.getMaxBelt();
        Transport pipeLimit = lx.getMaxPipe() == null ? Transport.PIPE_MK2 : lx.getMaxPipe();
        var beltNeed = de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsTiers.belt(factory, settings);
        var pipeNeed = de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsTiers.pipe(factory, settings);
        boolean beltShort = de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsTiers.tooSmall(beltNeed, beltLimit);
        boolean pipeShort = de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsTiers.tooSmall(pipeNeed, pipeLimit);
        if (lx.getResult() != null) {
            for (LogisticsSimulation.BeltFlow flow : lx.getResult().belts().values()) {
                if (flow.tooSmall() && flow.resource() != null) {
                    if (flow.resource().isFluid()) {
                        pipeShort = true;
                    } else {
                        beltShort = true;
                    }
                }
            }
        }
        // the fastest tier is short too: nothing to pick
        beltShort &= beltLimit != Transport.BELT_MK6;
        pipeShort &= pipeLimit != Transport.PIPE_MK2;
        if (!beltShort && !pipeShort) {
            return;
        }
        new TierCheckDialog(beltNeed, pipeNeed, beltLimit, pipeLimit, beltShort, pipeShort, (belt, pipe) -> {
            int at = state.getSave().getFactories().indexOf(factory);
            if (at < 0 || !factory.isLogisticsMode()) {
                Notifications.info("The factory changed meanwhile, nothing was done");
                return;
            }
            SelectionBar.setWorldTiers(settings, belt, pipe);
            if (lxPrompt != null) {
                lxPrompt.close();
                lxPrompt = null;
            }
            if (simple == null) {
                logisticsAction(at, "rebuild");
                return;
            }
            factory.replaceContent(simple.copy());
            LogisticsBuilder.toLogistics(factory, settings, true);
            factory.refresh(settings);
            int moves = makeRoom(factory);
            Notifications.success("Belts laid again with " + belt.getShortName() + " belts / " + pipe.getShortName()
                    + " pipes" + (moves > 0 ? " (factory moved to make room)" : ""));
            state.dataChanged();
            state.selectFactory(at);
        }).open();
    }

    // Back to a kept logistics layout (user 2026-12-03): the changed sections are laid again right away (prepared in
    // the background while the factory was simple, LogisticsPrefetch); when something changed, a prompt offers the
    // other ways for 30 s: keep the belts and clean up, or back to the layout as it was left
    private com.vaadin.flow.component.notification.Notification lxPrompt;

    private void backToLogistics(int index, Factory factory) {
        GameSettings settings = state.getSettings();
        boolean changes = LogisticsSections.hasChanges(factory);
        Factory before = changes ? factory.copy() : null;
        if (before != null) {
            before.setPrepared(null);
        }
        LogisticsSections.restore(factory, settings, LogisticsSections.Choice.RELAY);
        factory.refresh(settings);
        int moves = makeRoom(factory);
        state.dataChanged();
        state.selectFactory(index);
        if (!changes) {
            Notifications.success("Logistics mode: your belts, splitters and mergers are back"
                    + (moves > 0 ? " (factory moved to make room)" : ""));
            return;
        }
        if (lxPrompt != null) {
            lxPrompt.close();
        }
        lxPrompt = LogisticsPrompt.show(choice -> {
            lxPrompt = null;
            int at = state.getSave().getFactories().indexOf(factory);
            if (at < 0 || !factory.isLogisticsMode()) {
                Notifications.info("The factory changed meanwhile, nothing was done");
                return;
            }
            Factory fresh = before.copy();
            factory.replaceContent(fresh);
            LogisticsSections.restore(factory, settings, choice);
            factory.refresh(settings);
            int moved = makeRoom(factory);
            state.dataChanged();
            state.selectFactory(at);
            Notifications.success((choice == LogisticsSections.Choice.KEEP ? "Your belts are kept, unused ones removed"
                    : "Back to the logistics layout as you left it") + (moved > 0 ? " (factory moved to make room)" : ""));
        });
    }

    // a belt dragged between two connectors (logistics mode)
    private void belt(FactoryGraph.BeltEvent event) {
        Integer fromFactory = factoryOf(event.from());
        Integer toFactory = factoryOf(event.to());
        if (fromFactory == null || !fromFactory.equals(toFactory)) {
            Notifications.error("Belts stay inside their factory, factories connect with the ports on their box");
            updateGraph();
            return;
        }
        Factory factory = state.getSave().getFactories().get(fromFactory);
        try {
            End from = end(factory, event.from(), event.fromHandle());
            End to = end(factory, event.to(), event.toHandle());
            if (from == null || to == null) {
                throw new IllegalArgumentException("These two do not fit together");
            }
            // a free port chip ("+ from outside"): the resource comes from the other end
            if (from.kind() == End.Kind.PORT && End.ANY.equals(from.handle())) {
                from = End.port(resourceAt(factory, to));
            }
            if (to.kind() == End.Kind.PORT && End.ANY.equals(to.handle())) {
                to = End.port(resourceAt(factory, from));
            }
            // the free connector of a machine without recipe: the same
            if (openAny(factory, from)) {
                from = End.machine(from.id(), from.instance(), resourceAt(factory, to));
            }
            if (openAny(factory, to)) {
                to = End.machine(to.id(), to.instance(), resourceAt(factory, from));
            }
            FactoryMachine source = from.kind() == End.Kind.MACHINE ? factory.getMachine(from.id()) : null;
            FactoryMachine target = to.kind() == End.Kind.MACHINE ? factory.getMachine(to.id()) : null;
            boolean sourceOpen = source != null && source.isOpen();
            boolean targetOpen = target != null && target.isOpen();
            Belt belt = LogisticsEditor.connect(factory, from, to, state.getSettings());
            if (source != null) {
                autoChosenNotice(sourceOpen, source);
            }
            if (target != null) {
                autoChosenNotice(targetOpen, target);
            }
            state.dataChanged();
            // a machine that still has no recipe is selected, so the recipes that fit can be picked right away
            if (target != null && LogisticsGrid.open(target)) {
                state.selectMachine(fromFactory, target.getId());
            } else if (source != null && LogisticsGrid.open(source)) {
                state.selectMachine(fromFactory, source.getId());
            } else {
                state.selectBelt(fromFactory, belt.id());
            }
        } catch (IllegalArgumentException ex) {
            Notifications.error(ex.getMessage());
            updateGraph();
        }
    }

    private static Integer factoryOf(String nodeId) {
        try {
            String[] parts = nodeId.split(":");
            return Integer.parseInt(parts[1]);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // node id + handle id -> end of a belt: "lout:RES:2" / "lin:RES:2" (machine), "pout:R" / "pin:L" (part),
    // "ffeed:RES" / "fcollect:RES" (factory port, RES may be ANY)
    private static End end(Factory factory, String nodeId, String handle) {
        String[] node = nodeId.split(":");
        String[] h = handle == null ? new String[0] : handle.split(":");
        try {
            if (node[0].equals("m") && h.length == 3 && (h[0].equals("lout") || h[0].equals("lin"))) {
                return End.machine(Integer.parseInt(node[2]), Integer.parseInt(h[2]), h[1]);
            }
            if (node[0].equals("p") && h.length == 2 && (h[0].equals("pout") || h[0].equals("pin"))) {
                return End.part(Integer.parseInt(node[2]), h[1]);
            }
            if (node[0].equals("f") && h.length == 2 && (h[0].equals("ffeed") || h[0].equals("fcollect"))) {
                return End.port(h[1]);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return null;
    }

    private static boolean openAny(Factory factory, End end) {
        return end.kind() == End.Kind.MACHINE && End.ANY.equals(end.handle())
                && factory.getMachines().stream().anyMatch(m -> m.getId() == end.id() && LogisticsGrid.open(m));
    }

    // what the other end of a belt to a free port chip carries
    private static String resourceAt(Factory factory, End end) {
        if (end.kind() == End.Kind.MACHINE && !End.ANY.equals(end.handle())) {
            return end.handle();
        }
        if (end.kind() == End.Kind.PART && factory.getLogistics().getResult() != null) {
            Resource r = factory.getLogistics().getResult().partResources().get(end.id());
            if (r != null) {
                return r.name();
            }
        }
        throw new IllegalArgumentException("Connect the other side first, so it is clear what goes in / out here");
    }

    // ---------- Overlap checks ----------

    record Rect(double x, double y, double width, double height) {
        boolean overlaps(Rect o) {
            return x < o.x + o.width && o.x < x + width && y < o.y + o.height && o.y < y + height;
        }
    }

    // the box around the machines (same as the graph shows), empty factory: its stored place with the min. size
    static Rect bounds(Factory factory) {
        boolean parts = factory.isLogisticsMode() && !factory.getLogistics().getParts().isEmpty();
        if (factory.getMachines().isEmpty() && !parts) {
            return new Rect(factory.getX(), factory.getY(), MIN_FACTORY_WIDTH, MIN_FACTORY_HEIGHT);
        }
        // (only splitters / mergers: the box goes around them)
        double minX = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(Double.MAX_VALUE);
        double minY = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(Double.MAX_VALUE);
        double maxX = factory.getMachines().stream().mapToDouble(m -> m.getX() + width(factory, m)).max().orElse(-Double.MAX_VALUE);
        double maxY = factory.getMachines().stream().mapToDouble(m -> m.getY() + height(factory, m)).max().orElse(-Double.MAX_VALUE);
        if (factory.isLogisticsMode()) {
            for (Part p : factory.getLogistics().getParts()) {
                minX = Math.min(minX, p.getX());
                minY = Math.min(minY, p.getY());
                maxX = Math.max(maxX, p.getX() + SUB_WIDTH);
                maxY = Math.max(maxY, p.getY() + SUB_HEIGHT);
            }
        }
        minX -= PADDING;
        minY -= HEADER;
        maxX += PADDING;
        // logistics: one more sub row below the machines, the belts to the output port need room around its chips
        maxY += FOOTER + (factory.isLogisticsMode() ? SUB_HEIGHT : 0);
        return new Rect(minX, minY, Math.max(MIN_FACTORY_WIDTH, maxX - minX), Math.max(MIN_FACTORY_HEIGHT, maxY - minY));
    }

    // Problems of the layout that were already there when the world was drawn the last time (e.g. a save from an
    // older version, machines stacked before the free row rule): they do not block other changes, only problems a
    // change creates newly are refused (before, one old problem anywhere refused every move in the whole world)
    private java.util.Set<String> knownProblems = java.util.Set.of();

    // null if the change made no new layout problem, otherwise a message for the user
    private String layoutProblem() {
        for (Map.Entry<String, String> p : layoutProblems().entrySet()) {
            if (!knownProblems.contains(p.getKey())) {
                return p.getValue();
            }
        }
        return null;
    }

    // every problem with a key that does not depend on positions (ids), so moving a factory keeps its old problems
    // known. Simple mode: one machine group per cell. Logistics mode: machines, splitters and mergers on the sub
    // cells, one free sub row above and below a machine. Factory boxes do not overlap.
    private Map<String, String> layoutProblems() {
        Map<String, String> problems = new java.util.LinkedHashMap<>();
        List<Factory> factories = state.getSave().getFactories();
        for (int f = 0; f < factories.size(); f++) {
            Factory factory = factories.get(f);
            Map<String, String> owner = new java.util.HashMap<>();
            if (factory.isLogisticsMode()) {
                for (FactoryMachine m : factory.getMachines()) {
                    for (String c : LogisticsGrid.subCells(m)) {
                        String other = owner.putIfAbsent(c, "m" + m.getId());
                        if (other != null) {
                            problems.put("cell:" + f + ":" + other + ":m" + m.getId(), "There is already a machine at this place");
                        }
                    }
                }
                for (Part p : factory.getLogistics().getParts()) {
                    String other = owner.putIfAbsent(LogisticsGrid.subCell(p.getX(), p.getY()), "p" + p.getId());
                    if (other != null) {
                        problems.put("cell:" + f + ":" + other + ":p" + p.getId(), "There is already something at this place");
                    }
                }
                // machines one directly on top of the other leave no room for the belts: at least one free sub row
                for (FactoryMachine m : factory.getMachines()) {
                    long cx = Math.round(m.getX() / SUB_WIDTH);
                    long cy = Math.round(m.getY() / SUB_HEIGHT);
                    for (int i = 0; i < LogisticsGrid.subColumns(m); i++) {
                        for (long row : new long[]{cy - 1, cy + LogisticsGrid.MACHINE_ROWS}) {
                            String other = owner.get((cx + i) + ":" + row);
                            if (other != null && other.startsWith("m")) {
                                problems.put("stack:" + f + ":" + other + ":m" + m.getId(),
                                        "Leave at least one free row above and below a machine for the belts");
                            }
                        }
                    }
                }
                continue;
            }
            for (FactoryMachine m : factory.getMachines()) {
                String other = owner.putIfAbsent(Math.round(m.getX() / CELL_WIDTH) + ":" + Math.round(m.getY() / CELL_HEIGHT), "m" + m.getId());
                if (other != null) {
                    problems.put("cell:" + f + ":" + other + ":m" + m.getId(), "There is already a machine at this place");
                }
            }
        }
        for (int i = 0; i < factories.size(); i++) {
            for (int j = i + 1; j < factories.size(); j++) {
                if (bounds(factories.get(i)).overlaps(bounds(factories.get(j)))) {
                    problems.put("boxes:" + i + ":" + j, "Factories can not overlap, keep some space between them");
                }
            }
        }
        return problems;
    }

    // size of a machine group on the canvas: one cell, in the logistics mode as wide as its machines (sub grid)
    static double width(Factory factory, FactoryMachine machine) {
        return factory.isLogisticsMode() ? LogisticsGrid.width(machine) : CELL_WIDTH;
    }

    static double height(Factory factory, FactoryMachine machine) {
        return factory.isLogisticsMode() ? LogisticsGrid.height() : CELL_HEIGHT;
    }

    private boolean layoutValid() {
        return layoutProblem() == null;
    }

    private void connect(FactoryGraph.ConnectEvent event) {
        NodeId from = NodeId.parse(event.from());
        NodeId to = NodeId.parse(event.to());
        if (from == null || to == null) {
            return;
        }
        // factory -> factory: link what one has left to what the other needs
        if (from.machine() == null && to.machine() == null) {
            try {
                FactoryLink link = state.getSave().link(from.factory(), to.factory(), Resource.valueOf(event.resource()));
                state.dataChanged();
                state.selectLink(link);
            } catch (IllegalArgumentException ex) {
                Notifications.error(ex.getMessage());
                updateGraph();
            }
            return;
        }
        if (from.machine() == null || to.machine() == null || from.factory() != to.factory()) {
            Notifications.error("Machines connect inside their factory, factories connect with the ports on their box");
            updateGraph();
            return;
        }
        try {
            Factory factory = state.getSave().getFactories().get(from.factory());
            FactoryMachine source = factory.getMachine(from.machine());
            FactoryMachine target = factory.getMachine(to.machine());
            boolean sourceOpen = source.isOpen();
            boolean targetOpen = target.isOpen();
            Connection connection = factory.connect(from.machine(), to.machine(), Resource.valueOf(event.resource()),
                    state.getSettings());
            autoChosenNotice(sourceOpen, source);
            autoChosenNotice(targetOpen, target);
            state.dataChanged();
            // a machine that still has no recipe is selected, so the recipes that fit can be picked right away
            if (target.isOpen()) {
                state.selectMachine(from.factory(), target.getId());
            } else if (source.isOpen()) {
                state.selectMachine(from.factory(), source.getId());
            } else if (connection != null) {
                state.selectConnection(from.factory(), connection);
            }
        } catch (IllegalArgumentException ex) {
            Notifications.error(ex.getMessage());
            updateGraph();
        }
    }

    private static void autoChosenNotice(boolean wasOpen, FactoryMachine machine) {
        if (wasOpen && !machine.isOpen()) {
            Notifications.info(machine.getMachine().getMachine().getName() + ": " + SelectionBar.describe(machine)
                    + " chosen, it is the only one that fits");
        }
    }

    private void select(FactoryGraph.SelectEvent event) {
        String id = event.id();
        if (id == null || id.isEmpty()) {
            state.clearSelection();
            return;
        }
        EdgeRef edge = EdgeRef.find(state, id);
        if (edge != null) {
            state.selectConnection(edge.factory(), edge.connection());
            return;
        }
        BeltRef belt = BeltRef.find(state, id);
        if (belt != null) {
            state.selectBelt(belt.factory(), belt.belt().id());
            return;
        }
        PartRef part = PartRef.find(state, id);
        if (part != null) {
            state.selectPart(part.factory(), part.part().getId());
            return;
        }
        FactoryLink link = findLink(id);
        if (link != null) {
            state.selectLink(link);
            return;
        }
        NodeId node = NodeId.parse(id);
        if (node != null && node.factory() < state.getSave().getFactories().size()) {
            if (node.machine() == null) {
                state.selectFactory(node.factory());
            } else if (event.add()) {
                state.toggleMachine(node.factory(), node.machine());
            } else {
                state.selectMachine(node.factory(), node.machine());
            }
        }
    }

    // rectangle (Ctrl + drag): the machines of the factory that has the most of them in it (a selection stays in one
    // factory). Nothing inside: the selection stays as it was
    private void selectMany(FactoryGraph.SelectManyEvent event) {
        Map<Integer, List<Integer>> byFactory = new java.util.TreeMap<>();
        for (String id : event.ids()) {
            NodeId node = NodeId.parse(id);
            if (node != null && node.machine() != null && node.factory() < state.getSave().getFactories().size()) {
                byFactory.computeIfAbsent(node.factory(), k -> new ArrayList<>()).add(node.machine());
            }
        }
        byFactory.entrySet().stream()
                .max(Comparator.comparingInt((Map.Entry<Integer, List<Integer>> e) -> e.getValue().size()))
                .ifPresent(e -> state.selectMachines(e.getKey(), e.getValue()));
    }

    // Ctrl+D / Duplicate button: copies of the selected machines (with the belts between them) on free cells next to
    // them - to the right, otherwise below. The copies are selected, so they can be dragged where they belong
    void duplicateSelection() {
        List<FactoryMachine> selected = state.getSelectedMachines();
        if (selected.isEmpty()) {
            Notifications.info("Select machines first (Ctrl + click or Ctrl + drag for several)");
            return;
        }
        int factoryIndex = state.getSelectedFactoryIndex();
        Factory factory = state.getFactory();
        double width = selected.stream().mapToDouble(m -> m.getX() + width(factory, m)).max().orElse(0)
                - selected.stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double height = selected.stream().mapToDouble(m -> m.getY() + height(factory, m)).max().orElse(0)
                - selected.stream().mapToDouble(FactoryMachine::getY).min().orElse(0);
        List<double[]> offsets = new ArrayList<>();
        for (int k = 0; k < 30; k++) {
            offsets.add(new double[]{width + k * CELL_WIDTH, 0});
        }
        for (int k = 0; k < 30; k++) {
            offsets.add(new double[]{0, height + k * CELL_HEIGHT});
        }
        Map<Integer, FactoryMachine> copies = factory.duplicate(selected.stream().map(FactoryMachine::getId).toList(), 0, 0);
        for (double[] offset : offsets) {
            copies.forEach((id, copy) -> {
                FactoryMachine original = factory.getMachine(id);
                copy.setPosition(original.getX() + offset[0], original.getY() + offset[1]);
            });
            if (layoutValid()) {
                int buildings = copies.values().stream().mapToInt(FactoryMachine::getQuantity).sum();
                Notifications.success("Duplicated " + copies.size() + (copies.size() == 1 ? " machine" : " machines")
                        + (buildings > copies.size() ? " (" + buildings + " buildings)" : "") + ", drag them where they belong");
                state.dataChanged();
                state.selectMachines(factoryIndex, copies.values().stream().map(FactoryMachine::getId).toList());
                return;
            }
        }
        copies.values().forEach(c -> factory.removeMachine(c.getId()));
        Notifications.error("No room next to the selection, move the factory away from the others first");
    }

    private void delete(FactoryGraph.DeleteEvent event) {
        List<Integer> factories = new ArrayList<>();
        for (String id : event.ids()) {
            EdgeRef edge = EdgeRef.find(state, id);
            NodeId node = NodeId.parse(id);
            FactoryLink link = findLink(id);
            BeltRef belt = BeltRef.find(state, id);
            PartRef part = PartRef.find(state, id);
            if (belt != null) {
                LogisticsEditor.removeBelt(state.getSave().getFactories().get(belt.factory()), belt.belt().id());
            } else if (part != null) {
                LogisticsEditor.removePart(state.getSave().getFactories().get(part.factory()), part.part().getId());
            } else if (edge != null) {
                state.getSave().getFactories().get(edge.factory()).disconnect(edge.connection());
            } else if (link != null) {
                state.getSave().unlink(link);
            } else if (node != null && node.factory() < state.getSave().getFactories().size()) {
                if (node.machine() == null) {
                    factories.add(node.factory());
                } else {
                    state.getSave().getFactories().get(node.factory()).removeMachine(node.machine());
                }
            }
        }
        state.dataChanged();
        if (!factories.isEmpty()) {
            SelectionBar.deleteFactories(state, factories);
        }
    }

    // ---------- Ids ----------

    // "f:0" = factory 0, "m:0:3" = machine 3 in factory 0
    record NodeId(int factory, Integer machine) {
        static NodeId parse(String id) {
            try {
                String[] parts = id.split(":");
                if (parts[0].equals("f") && parts.length == 2) {
                    return new NodeId(Integer.parseInt(parts[1]), null);
                }
                if (parts[0].equals("m") && parts.length == 3) {
                    return new NodeId(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                }
            } catch (NumberFormatException ignored) {
                // not a node id
            }
            return null;
        }
    }

    static String factoryId(int factory) {
        return "f:" + factory;
    }

    // the factory port is the factory node itself
    static String machineId(int factory, int machine) {
        return machine == Factory.PORT ? "f:" + factory : "m:" + factory + ":" + machine;
    }

    static String edgeId(int factory, Connection c) {
        return factory + "|" + c.fromMachineId() + "|" + c.toMachineId() + "|" + c.resource().name();
    }

    // "L|0|2|IRON_INGOT" = link from factory 0 to factory 2
    static String linkId(FactoryLink l) {
        return "L|" + l.fromFactory() + "|" + l.toFactory() + "|" + l.resource().name();
    }

    private FactoryLink findLink(String id) {
        return state.getSave().getLinks().stream().filter(l -> linkId(l).equals(id)).findFirst().orElse(null);
    }

    // "B|0|12" = belt 12 of factory 0 (logistics mode)
    static String beltId(int factory, Belt belt) {
        return "B|" + factory + "|" + belt.id();
    }

    // "p:0:5" = splitter / merger 5 of factory 0
    static String partId(int factory, Part part) {
        return "p:" + factory + ":" + part.getId();
    }

    record BeltRef(int factory, Belt belt) {
        static BeltRef find(CalculatorState state, String id) {
            String[] p = id.split("\\|");
            if (p.length != 3 || !p[0].equals("B")) {
                return null;
            }
            try {
                int f = Integer.parseInt(p[1]);
                List<Factory> factories = state.getSave().getFactories();
                if (f < 0 || f >= factories.size() || !factories.get(f).isLogisticsMode()) {
                    return null;
                }
                Belt belt = factories.get(f).getLogistics().findBelt(Integer.parseInt(p[2]));
                return belt == null ? null : new BeltRef(f, belt);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }

    record PartRef(int factory, Part part) {
        static PartRef find(CalculatorState state, String id) {
            String[] p = id.split(":");
            if (p.length != 3 || !p[0].equals("p")) {
                return null;
            }
            try {
                int f = Integer.parseInt(p[1]);
                List<Factory> factories = state.getSave().getFactories();
                if (f < 0 || f >= factories.size() || !factories.get(f).isLogisticsMode()) {
                    return null;
                }
                Part part = factories.get(f).getLogistics().findPart(Integer.parseInt(p[2]));
                return part == null ? null : new PartRef(f, part);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }

    record EdgeRef(int factory, Connection connection) {
        static EdgeRef find(CalculatorState state, String id) {
            List<Factory> factories = state.getSave().getFactories();
            for (int i = 0; i < factories.size(); i++) {
                for (Connection c : factories.get(i).getConnections()) {
                    if (edgeId(i, c).equals(id)) {
                        return new EdgeRef(i, c);
                    }
                }
            }
            return null;
        }
    }

    // ---------- Model for the graph ----------

    private void updateGraph() {
        GameSettings settings = state.getSettings();
        knownProblems = layoutProblems().keySet();
        List<FactoryGraph.FactoryBox> boxes = new ArrayList<>();
        List<FactoryGraph.MachineNode> nodes = new ArrayList<>();
        List<FactoryGraph.Edge> edges = new ArrayList<>();

        List<FactoryGraph.PartNode> parts = new ArrayList<>();
        List<Factory> factories = state.getSave().getFactories();
        for (int i = 0; i < factories.size(); i++) {
            Factory factory = factories.get(i);
            if (factory.isLogisticsMode() && factory.getLogistics().getResult() == null) {
                factory.refresh(settings);  // loaded / restored: the flow is simulated once
            }
            boxes.add(box(i, factory, settings));
            for (FactoryMachine machine : factory.getMachines()) {
                nodes.add(node(i, factory, machine, settings));
            }
            if (factory.isLogisticsMode()) {
                LogisticsSimulation.Result result = factory.getLogistics().getResult();
                // what is drawn: idle safety overflows and parts that only pass on are left out (LogisticsRoutes),
                // the belts between machines / parts are routed here (the same router turned the parts)
                LogisticsRoutes.Drawing drawing = LogisticsRoutes.drawing(factory.getLogistics(), result, r -> shownOutput(factory, r));
                Map<Integer, LogisticsRouter.Route> routes = routes(i, factory, settings, drawing);
                for (Part part : factory.getLogistics().getParts()) {
                    if (!drawing.hiddenParts().contains(part.getId())) {
                        parts.add(partNode(i, part, result));
                    }
                }
                List<Belt> belts = factory.getLogistics().getBelts();
                for (LogisticsRoutes.Drawn d : drawing.belts()) {
                    Belt belt = belts.get(d.to());
                    Belt drawn = d.from() == d.to() ? belt
                            : new Belt(belt.id(), belts.get(d.from()).from(), belt.to(), belt.tier(), belt.limit());
                    LogisticsRouter.Route route = routes.get(belt.id());
                    edges.add(beltEdge(i, drawn, result, route == null ? null : route.points()));
                }
            } else {
                for (Connection c : factory.getConnections()) {
                    edges.add(edge(i, factory, c, settings));
                }
            }
        }

        for (FactoryLink link : state.getSave().getLinks()) {
            edges.add(linkEdge(link));
        }

        // what the others changed in the last seconds: their name floats at it
        List<FactoryGraph.Mark> marks = new ArrayList<>();
        for (CalculatorState.RemoteMark r : state.getRecentMarks()) {
            PlanSession.Mark m = r.mark();
            String id = m.machine() == null ? factoryId(m.factory()) : machineId(m.factory(), m.machine());
            marks.add(new FactoryGraph.Mark(id, r.version() + "|" + id, m.name(), m.color()));
        }

        graph.setModel(new FactoryGraph.Model(boxes, nodes, edges, PALETTE, Icons.machineImages(), FLUIDS, marks,
                ++modelVersion, parts));
    }

    // The box is wrapped around the machines (+ room for name and summary), an empty factory keeps its last place
    private FactoryGraph.FactoryBox box(int index, Factory factory, GameSettings settings) {
        Rect bounds = bounds(factory);
        factory.setPosition(bounds.x(), bounds.y());
        double width = bounds.width();
        double height = bounds.height();
        float power = factory.getPowerBalance(settings);
        // ports of the box: what it needs from other factories (top) and what it has left for them (bottom)
        Map<Resource, Float> in = new java.util.EnumMap<>(factory.getPortInputs());
        Map<Resource, Float> out = new java.util.EnumMap<>(factory.getPortOutputs());
        if (factory.isLogisticsMode()) {
            // every port belt has its chip, also when nothing flows on it right now - except the safety overflows to
            // the output port where nothing flows (they end at "+ to outside", see shownOutput)
            for (Belt b : factory.getLogistics().getBelts()) {
                if (b.from().kind() == End.Kind.PORT) {
                    in.putIfAbsent(Resource.valueOf(b.from().handle()), 0f);
                }
            }
            out.keySet().removeIf(r -> !shownOutput(factory, r));
        }
        List<FactoryGraph.Port> imports = sorted(in).stream()
                .map(e -> port(e.getKey(), e.getValue(), state.getSave().linked(index, e.getKey(), false))).toList();
        List<FactoryGraph.Port> exports = sorted(out).stream()
                .map(e -> port(e.getKey(), e.getValue(), state.getSave().linked(index, e.getKey(), true))).toList();
        return new FactoryGraph.FactoryBox(index, factory.getName(), factory.getX(), factory.getY(), width, height,
                power == 0 ? "" : (power > 0 ? "+" : "") + Format.power(power), imports, exports,
                state.isFactorySelected() && Integer.valueOf(index).equals(state.getSelectedFactoryIndex()),
                factory.isLogisticsMode());
    }

    // a safety overflow to the output port where nothing flows (the builder adds them to byproduct lines): not
    // drawn, it would only be a long empty belt down to the port; it shows up once something flows on it
    private static boolean idleOverflow(Factory factory, Belt belt, LogisticsSimulation.Result result) {
        return LogisticsRoutes.idleOverflow(belt, result, r -> shownOutput(factory, r));
    }

    // routes of the logistics belts of a factory, kept while nothing they depend on changed (selection, hover, ...)
    private final Map<Integer, Map.Entry<String, Map<Integer, LogisticsRouter.Route>>> routeCache = new java.util.HashMap<>();

    private Map<Integer, LogisticsRouter.Route> routes(int index, Factory factory, GameSettings settings, LogisticsRoutes.Drawing drawing) {
        String key = LogisticsRoutes.key(factory, settings, drawing);
        Map.Entry<String, Map<Integer, LogisticsRouter.Route>> cached = routeCache.get(index);
        if (cached != null && cached.getKey().equals(key)) {
            return cached.getValue();
        }
        Map<Integer, LogisticsRouter.Route> routes = LogisticsRoutes.route(factory, settings, drawing, 400);
        routeCache.put(index, Map.entry(key, routes));
        return routes;
    }

    // logistics mode: the output port shows a chip for a resource only when something really goes out
    private static boolean shownOutput(Factory factory, Resource resource) {
        return factory.getPortOutputs().getOrDefault(resource, 0f) >= 0.01f;
    }

    private static List<Map.Entry<Resource, Float>> sorted(Map<Resource, Float> amounts) {
        return amounts.entrySet().stream()
                .sorted(Map.Entry.<Resource, Float>comparingByValue(Comparator.reverseOrder())).toList();
    }

    // a link between two factories: more than the source has left / the target needs is a hint (yellow)
    private FactoryGraph.Edge linkEdge(FactoryLink l) {
        FactorySave save = state.getSave();
        boolean over = save.getLeft(l.fromFactory(), l.resource()) < -EPSILON
                || save.getMissing(l.toFactory(), l.resource()) < -EPSILON;
        return new FactoryGraph.Edge(linkId(l), "link", "f:" + l.fromFactory(), "f:" + l.toFactory(),
                l.resource().name(), l.resource().getDisplayName(), Icons.url(l.resource()),
                Format.perMinute(l.resource(), l.amountPerMinute()), l.resource().isFluid(),
                transport(l.resource(), l.amountPerMinute()), l.equals(state.getSelectedLink()), over,
                Icons.pipeColor(l.resource()), null, null, null, null, null);
    }

    private FactoryGraph.MachineNode node(int index, Factory factory, FactoryMachine machine, GameSettings settings) {
        List<FactoryGraph.Port> inputs = new ArrayList<>();
        List<FactoryGraph.Port> outputs = new ArrayList<>();
        List<String> openInputs = null;
        List<String> openOutputs = null;
        boolean problem = false;
        if (machine.isOpen()) {
            // no recipe yet: one port per connected resource + a free port for everything that still fits
            for (Connection c : factory.getConnections()) {
                if (c.toMachineId() == machine.getId() && inputs.stream().noneMatch(p -> p.resource().equals(c.resource().name()))) {
                    inputs.add(pending(c.resource(), factory.getIncoming(machine.getId(), c.resource())));
                }
                if (c.fromMachineId() == machine.getId() && outputs.stream().noneMatch(p -> p.resource().equals(c.resource().name()))) {
                    outputs.add(pending(c.resource(), factory.getOutgoing(machine.getId(), c.resource())));
                }
            }
            openInputs = factory.getPossibleInputs(machine.getId(), settings).stream().map(Enum::name).toList();
            openOutputs = factory.getPossibleOutputs(machine.getId(), settings).stream().map(Enum::name).toList();
        } else {
            if (!machine.isAcceptingAnyItem()) {
                for (Map.Entry<Resource, Float> in : machine.getInputsPerMinute(settings).entrySet()) {
                    FactoryGraph.Port port = port(in.getKey(), in.getValue(), factory.getIncoming(machine.getId(), in.getKey()));
                    problem |= port.status().equals("over");
                    inputs.add(port);
                }
            }
            for (Map.Entry<Resource, Float> out : machine.getOutputsPerMinute(settings).entrySet()) {
                FactoryGraph.Port port = port(out.getKey(), out.getValue(), factory.getOutgoing(machine.getId(), out.getKey()));
                problem |= port.status().equals("over");
                outputs.add(port);
            }
        }

        String missing = SelectionBar.missingSetting(machine);
        // in the game the extractors of a well only work with a Resource Well Pressurizer (it also needs the power)
        if (missing == null && machine.getMachine() == Machines.RESOURCE_WELL_EXTRACTOR
                && factory.getMachines().stream().noneMatch(m -> m.getMachine() == Machines.RESOURCE_WELL_PRESSURIZER)) {
            missing = "Needs a Resource Well Pressurizer";
        }
        String title = machine.getMachine().getMachine().getName();
        boolean selected = state.isMachineSelected(index, machine.getId());
        return new FactoryGraph.MachineNode(index, machine.getId(), machine.getMachine().name(), title, machine.getQuantity(),
                missing != null ? missing : SelectionBar.describe(machine), info(machine, settings, factory.isLogisticsMode()), missing != null,
                machine.getX(), machine.getY(), inputs, outputs, machine.isAcceptingAnyItem(), openInputs, openOutputs,
                selected, problem, factory.isLogisticsMode() ? lx(factory, machine, settings) : null);
    }

    // logistics mode: the single machines of the group with their connectors and how fast each one runs
    private static FactoryGraph.Lx lx(Factory factory, FactoryMachine machine, GameSettings settings) {
        Machines type = machine.getMachine();
        List<String> ins = LogisticsGrid.inputs(factory, machine, settings);
        List<String> outs = LogisticsGrid.outputs(factory, machine, settings);
        boolean open = LogisticsGrid.open(machine);
        List<FactoryGraph.LxPort> inputs = new ArrayList<>();
        for (int k = 0; k < ins.size(); k++) {
            inputs.add(lxPort(ins.get(k), LogisticsGrid.column(type, 0, k, ins.size()), open));
        }
        List<FactoryGraph.LxPort> outputs = new ArrayList<>();
        for (int k = 0; k < outs.size(); k++) {
            outputs.add(lxPort(outs.get(k), LogisticsGrid.column(type, 0, k, outs.size()), open));
        }
        LogisticsSimulation.Result result = factory.getLogistics().getResult();
        float[] ratios = result == null ? null : result.instances().get(machine.getId());
        // what flows on the belt of every connector
        Map<String, Float> flows = new java.util.HashMap<>();
        if (result != null) {
            for (Belt b : factory.getLogistics().getBelts()) {
                LogisticsSimulation.BeltFlow f = result.belts().get(b.id());
                if (b.to().kind() == End.Kind.MACHINE && b.to().id() == machine.getId()) {
                    flows.put("in:" + b.to().instance() + ":" + b.to().handle(), f == null ? 0 : f.flow());
                }
                if (b.from().kind() == End.Kind.MACHINE && b.from().id() == machine.getId()) {
                    flows.put("out:" + b.from().instance() + ":" + b.from().handle(), f == null ? 0 : f.flow());
                }
            }
        }
        Map<Resource, Float> need = machine.getInputsPerMinute(settings);
        Map<Resource, Float> make = machine.getOutputsPerMinute(settings);
        List<FactoryGraph.LxMachine> machines = new ArrayList<>();
        boolean noPorts = ins.isEmpty() && outs.isEmpty();
        for (int i = 0; i < machine.getQuantity(); i++) {
            if (machine.isOpen()) {
                machines.add(new FactoryGraph.LxMachine(i, 0, "", "stopped",
                        "No recipe yet: connect a belt, the recipe follows from it (or pick one below)", null, null));
                continue;
            }
            if (noPorts) {
                machines.add(new FactoryGraph.LxMachine(i, 1, "", "full", "Runs (no belts needed)", null, null));
                continue;
            }
            if (machine.isAcceptingAnyItem()) {
                Float sunk = flows.get("in:" + i + ":" + End.ANY);
                boolean connected = sunk != null;
                // a sink: what the belt brings (it takes everything)
                List<FactoryGraph.LxRate> taken = ins.stream()
                        .map(h -> End.ANY.equals(h) && sunk != null ? new FactoryGraph.LxRate(Format.number(sunk), null) : null)
                        .toList();
                machines.add(new FactoryGraph.LxMachine(i, connected ? 1 : 0, "", connected ? "full" : "stopped",
                        connected ? "Takes everything that comes in" : "No belt into this sink", null, taken));
                continue;
            }
            float ratio = ratios == null || i >= ratios.length ? 0 : ratios[i];
            String status = ratio >= 0.999f ? "full" : ratio <= 0.001f ? "stopped" : "partial";
            List<String> why = new ArrayList<>();
            for (String r : ins) {
                Resource res = Resource.valueOf(r);
                float perMachine = need.getOrDefault(res, 0f) / machine.getQuantity();
                Float got = flows.get("in:" + i + ":" + r);
                if (got == null) {
                    why.add("no belt brings " + res.getDisplayName());
                } else if (got < perMachine * 0.999f) {
                    why.add("gets " + Format.number(got) + " of " + Format.perMinute(res, perMachine) + " " + res.getDisplayName());
                }
            }
            for (String r : outs) {
                Resource res = Resource.valueOf(r);
                float perMachine = make.getOrDefault(res, 0f) / machine.getQuantity();
                Float sent = flows.get("out:" + i + ":" + r);
                if (sent == null) {
                    why.add(res.getDisplayName() + " has no belt yet (counted as taken away)");
                } else if (sent < perMachine * 0.999f && ratio < 0.999f) {
                    why.add("can get rid of " + Format.number(sent) + " of " + Format.perMinute(res, perMachine) + " "
                            + res.getDisplayName());
                }
            }
            String tip = "Machine " + (i + 1) + ": runs at " + Format.number(ratio * 100) + " %"
                    + (why.isEmpty() || status.equals("full") ? "" : "\n" + String.join("\n", why));
            // label = what this machine really makes per minute (main output, or what it uses when it makes nothing,
            // e.g. a generator) like the amounts of the simple mode; the % is in the tooltip and the selection bar
            String shown = !outs.isEmpty() ? outs.getFirst() : ins.getFirst();
            Resource shownRes = Resource.valueOf(shown);
            float rate = (!outs.isEmpty() ? make : need).getOrDefault(shownRes, 0f) / machine.getQuantity();
            String label = Format.number(ratio * rate);
            tip += "\n" + (!outs.isEmpty() ? "Makes " : "Uses ") + Format.perMinute(shownRes, ratio * rate) + " "
                    + shownRes.getDisplayName() + " (" + Format.perMinute(shownRes, rate) + " at 100 %)";
            // below 100 %: what it makes (status color) / what it could make (grey)
            // what each input connector takes in per minute (what it uses at the speed it runs)
            List<FactoryGraph.LxRate> taken = new ArrayList<>();
            for (String r : ins) {
                if (End.ANY.equals(r)) {
                    taken.add(null);
                    continue;
                }
                float perMachine = need.getOrDefault(Resource.valueOf(r), 0f) / machine.getQuantity();
                taken.add(new FactoryGraph.LxRate(Format.number(ratio * perMachine),
                        status.equals("full") ? null : Format.number(perMachine)));
            }
            machines.add(new FactoryGraph.LxMachine(i, ratio, label, status, tip,
                    status.equals("full") ? null : Format.number(rate), taken));
        }
        return new FactoryGraph.Lx(LogisticsGrid.subColumns(machine), LogisticsGrid.columnsPerMachine(type), inputs, outputs, machines);
    }

    private static FactoryGraph.LxPort lxPort(String handle, int offset, boolean open) {
        if (End.ANY.equals(handle)) {
            return new FactoryGraph.LxPort(handle, open ? "Free: drag a belt here, the recipe follows from it" : "Any item",
                    null, false, offset);
        }
        Resource r = Resource.valueOf(handle);
        return new FactoryGraph.LxPort(handle, r.getDisplayName(), Icons.url(r), r.isFluid(), offset);
    }

    private FactoryGraph.PartNode partNode(int factory, Part part, LogisticsSimulation.Result result) {
        Resource r = result == null ? null : result.partResources().get(part.getId());
        float flow = result == null ? 0 : result.partFlows().getOrDefault(part.getId(), 0f);
        boolean selected = Integer.valueOf(factory).equals(state.getSelectedFactoryIndex())
                && Integer.valueOf(part.getId()).equals(state.getSelectedPartId());
        return new FactoryGraph.PartNode(factory, part.getId(), part.getType().name(), part.getType().getDisplayName(),
                part.getX(), part.getY(), r == null ? null : r.name(), r == null ? null : Icons.url(r),
                r == null ? "" : Format.perMinute(r, flow), part.getType().isFluid(), selected, partTip(part.getType()),
                part.getRotation(), connectedSides(factory, part), spareSides(factory, part));
    }

    // sides of a part with a safety overflow to the output port where nothing flows (belt not drawn, a short stub)
    private List<String> spareSides(int factory, Part part) {
        Factory f = state.getSave().getFactories().get(factory);
        List<String> sides = new ArrayList<>();
        for (Belt b : f.getLogistics().getBelts()) {
            if (b.from().kind() == End.Kind.PART && b.from().id() == part.getId() && idleOverflow(f, b, f.getLogistics().getResult())) {
                sides.add(b.from().handle());
            }
        }
        return sides;
    }

    // sides of a part that have a belt (the others are drawn faint until the mouse is on the part)
    private List<String> connectedSides(int factory, Part part) {
        List<String> sides = new ArrayList<>();
        Factory f = state.getSave().getFactories().get(factory);
        for (Belt b : f.getLogistics().getBelts()) {
            if (idleOverflow(f, b, f.getLogistics().getResult())) {
                continue;  // not drawn: its side looks free
            }
            for (End end : List.of(b.from(), b.to())) {
                if (end.kind() == End.Kind.PART && end.id() == part.getId()) {
                    sides.add(end.handle());
                }
            }
        }
        return sides;
    }

    static String partTip(PartType type) {
        return switch (type) {
            case SPLITTER -> "Splitter: in at the back of the arrow, out on the other three sides. Shares evenly, what "
                    + "one side can not take goes to the others.";
            case OVERFLOW_SPLITTER -> "Smart Splitter set to overflow: in at the back of the arrow. Fills the two "
                    + "sides first, only the rest goes on straight ahead.";
            case MERGER -> "Merger: in on three sides, out where the arrow points. Takes evenly from all inputs.";
            case JUNCTION -> "Pipeline Junction: in at the back and the left side of the arrow, out ahead and right. "
                    + "Fills the side output first, the rest flows on.";
        };
    }

    private FactoryGraph.Edge beltEdge(int factory, Belt belt, LogisticsSimulation.Result result, List<double[]> route) {
        LogisticsSimulation.BeltFlow f = result == null ? null : result.belts().get(belt.id());
        Resource r = f == null ? null : f.resource();
        float flow = f == null ? 0 : f.flow();
        boolean tooSmall = f != null && f.tooSmall();
        float cap = belt.tier().getPerMinute();
        float load = (tooSmall ? f.wanted() : flow) / cap;
        boolean selected = Integer.valueOf(factory).equals(state.getSelectedFactoryIndex())
                && Integer.valueOf(belt.id()).equals(state.getSelectedBeltId());
        return new FactoryGraph.Edge(beltId(factory, belt), "lbelt", endNode(factory, belt.from()), endNode(factory, belt.to()),
                r == null ? "" : r.name(), r == null ? "Nothing yet" : r.getDisplayName(), r == null ? null : Icons.url(r),
                r == null ? "0" : Format.perMinute(r, flow), belt.tier().isFluid(),
                r == null ? List.of() : transport(r, tooSmall ? f.wanted() : flow), selected, tooSmall,
                r == null ? null : Icons.pipeColor(r), handle(belt.from(), true),
                belt.to().kind() == End.Kind.PORT && LogisticsGrid.resource(belt.to().handle()) != null
                        && !shownOutput(state.getSave().getFactories().get(factory), LogisticsGrid.resource(belt.to().handle()))
                        ? "fcollect:" + End.ANY : handle(belt.to(), false),
                belt.tier().getShortName(), Format.number(load * 100) + " %", route);
    }

    private static String endNode(int factory, End end) {
        return switch (end.kind()) {
            case MACHINE -> "m:" + factory + ":" + end.id();
            case PART -> "p:" + factory + ":" + end.id();
            case PORT -> "f:" + factory;
        };
    }

    private static String handle(End end, boolean source) {
        return switch (end.kind()) {
            case MACHINE -> (source ? "lout:" : "lin:") + end.handle() + ":" + end.instance();
            case PART -> (source ? "pout:" : "pin:") + end.handle();
            case PORT -> (source ? "ffeed:" : "fcollect:") + end.handle();
        };
    }

    // clock speed (logistics mode: always, user 2026-12-01), somersloops, power of the group
    private static String info(FactoryMachine machine, GameSettings settings, boolean alwaysClock) {
        List<String> parts = new ArrayList<>();
        if (alwaysClock && !machine.isOpen() || Math.abs(machine.getClockSpeed() - 1f) > EPSILON) {
            parts.add(Format.percent(machine.getClockSpeed()));
        }
        if (machine.getSomersloops() > 0) {
            parts.add(machine.getSomersloops() + " sloop" + (machine.getSomersloops() > 1 ? "s" : ""));
        }
        float power = machine.getPower(settings);
        if (power != 0) {
            parts.add((power > 0 ? "+" : "") + Format.power(power));
        }
        return String.join(" · ", parts);
    }

    private FactoryGraph.Edge edge(int index, Factory factory, Connection c, GameSettings settings) {
        // yellow hint when the belts do not match the machines: the source sends more / less than it makes, or the
        // target gets more / less than it needs. Machines without recipe have no amounts yet, port ends are unlimited.
        boolean mismatch = false;
        if (c.fromMachineId() != Factory.PORT) {
            FactoryMachine from = factory.getMachine(c.fromMachineId());
            float produced = from.getOutputsPerMinute(settings).getOrDefault(c.resource(), 0f);
            mismatch = !from.isOpen()
                    && Math.abs(factory.getOutgoing(c.fromMachineId(), c.resource()) - produced) > Factory.tolerance(produced);
        }
        if (c.toMachineId() != Factory.PORT) {
            FactoryMachine to = factory.getMachine(c.toMachineId());
            if (!to.isAcceptingAnyItem() && !to.isOpen()) {
                float needed = to.getInputsPerMinute(settings).getOrDefault(c.resource(), 0f);
                mismatch |= Math.abs(factory.getIncoming(c.toMachineId(), c.resource()) - needed) > Factory.tolerance(needed);
            }
        }
        // belts from the input port / to the output port of the box are drawn as feed / collect belts
        String kind = c.fromMachineId() == Factory.PORT ? "feed" : c.toMachineId() == Factory.PORT ? "collect" : "belt";
        boolean selected = Integer.valueOf(index).equals(state.getSelectedFactoryIndex()) && c.equals(state.getSelectedConnection());
        return new FactoryGraph.Edge(edgeId(index, c), kind, machineId(index, c.fromMachineId()), machineId(index, c.toMachineId()),
                c.resource().name(), c.resource().getDisplayName(), Icons.url(c.resource()),
                Format.perMinute(c.resource(), c.amountPerMinute()), c.resource().isFluid(),
                transport(c.resource(), c.amountPerMinute()), selected, mismatch, Icons.pipeColor(c.resource()),
                null, null, null, null, null);
    }

    // belts / pipes needed for an amount, per tier
    static List<FactoryGraph.TransportRow> transport(Resource resource, float amount) {
        List<FactoryGraph.TransportRow> rows = new ArrayList<>();
        boolean bestFound = false;
        for (Transport t : Transport.forResource(resource)) {
            int count = t.count(amount);
            boolean best = !bestFound && count == 1;
            bestFound |= best;
            rows.add(new FactoryGraph.TransportRow(t.getShortName(), count, Format.number(t.utilization(amount) * 100) + " %", best));
        }
        return rows;
    }

    private static FactoryGraph.Port port(Resource resource, float total, float connected) {
        String status;
        float tolerance = Factory.tolerance(total);
        if (connected <= EPSILON) {
            status = "none";
        } else if (connected > total + tolerance) {
            status = "over";
        } else if (connected >= total - tolerance) {
            status = "full";
        } else {
            status = "partial";
        }
        return new FactoryGraph.Port(resource.name(), resource.getDisplayName(), resource.isFluid(), Icons.url(resource),
                Format.number(total), Format.number(connected), status);
    }

    private static FactoryGraph.Port pending(Resource resource, float connected) {
        return new FactoryGraph.Port(resource.name(), resource.getDisplayName(), resource.isFluid(), Icons.url(resource),
                Format.number(connected), Format.number(connected), "pending");
    }

}
