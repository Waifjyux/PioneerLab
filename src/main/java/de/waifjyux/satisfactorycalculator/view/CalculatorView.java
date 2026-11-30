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
import com.vaadin.flow.router.OptionalParameter;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSession;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSessions;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The calculator: the whole screen is the grid. Machine palette on the left edge and world settings on the right
 * edge slide in on hover, the settings of the selected thing appear as a bar at the bottom.
 * "/" = the own world of the visitor, "/{uuid}" = a Plan together session (name + password first, see PlanLogin).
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

    private static final List<FactoryGraph.PaletteEntry> PALETTE = Arrays.stream(Machines.values())
            .map(m -> new FactoryGraph.PaletteEntry(m.name(), m.getMachine().getName(), Format.category(m)))
            .toList();

    private static final List<String> FLUIDS = Arrays.stream(Resource.values())
            .filter(Resource::isFluid).map(Resource::name).toList();

    // per visitor, survives a reload of the page (null when the server is full, see VisitorGuard, or before the
    // login of a Plan together session)
    private CalculatorState state;
    private final PlanSessions sessions;
    private final FactoryGraph graph = new FactoryGraph();
    // counts up with every model, so the client also re-renders when nothing changed (e.g. an undone move)
    private long modelVersion;
    private String shownParameter;
    private boolean shown;
    private boolean viewAttached;

    public CalculatorView(PlanSessions sessions) {
        this.sessions = sessions;
        setSizeFull();
        addClassName("pl-app");
    }

    @Override
    public void setParameter(BeforeEvent event, @OptionalParameter String parameter) {
        if (shown) {
            // another address in the same view (e.g. browser back): start fresh
            if (!java.util.Objects.equals(parameter, shownParameter)) {
                event.getUI().getPage().reload();
            }
            return;
        }
        shown = true;
        shownParameter = parameter;
        if (parameter == null) {
            if (isBusy(VaadinSession.getCurrent().getAttribute(CalculatorState.class) == null)) {
                return;
            }
            show(CalculatorState.forSession());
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
            show(existing);
        } else if (!isBusy(true)) {
            add(new PlanLogin(sessions, id, logged -> {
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
        Div stage = new Div(graph, new WorldPanel(state), new TablePanel(state), new SelectionBar(state, this::openAutoSetup, this::duplicateSelection));
        stage.addClassName("pl-stage");
        add(new TopBar(state, sessions), stage);
        getElement().getClassList().set("pl-plan-mode", state.isPlanTogether());

        graph.onMove(this::moved);
        graph.onConnect(this::connect);
        graph.onSelect(this::select);
        graph.onDelete(this::delete);
        graph.onSelectMany(this::selectMany);
        graph.onDuplicate(e -> duplicateSelection());
        graph.onDrop(this::drop);
        graph.onNewFactory(this::newFactory);
        graph.onHistory(e -> history(state, "redo".equals(e.action())));

        state.addListener(this, change -> updateGraph());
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
        machine.setPosition(Math.floor(event.x() / CELL_WIDTH) * CELL_WIDTH, Math.floor(event.y() / CELL_HEIGHT) * CELL_HEIGHT);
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

    private void moved(FactoryGraph.MoveEvent event) {
        // remember where everything was, a move onto another machine / into another factory is undone
        Map<Object, double[]> before = new java.util.HashMap<>();
        for (Factory factory : state.getSave().getFactories()) {
            before.put(factory, new double[]{factory.getX(), factory.getY()});
            factory.getMachines().forEach(m -> before.put(m, new double[]{m.getX(), m.getY()}));
        }
        for (FactoryGraph.Position position : event.nodes()) {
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
            }
            Notifications.error(problem);
        }
        // the factory boxes grow / shrink around their machines (a move can be undone like every other change)
        state.dataChanged();
    }

    // ---------- Auto setup ----------

    private void openAutoSetup(int factoryIndex) {
        Factory factory = state.getSave().getFactories().get(factoryIndex);
        String name = factory.getName();
        // the world may have been replaced while the dialog was open (Plan together, undo): the factory is looked up
        // again when the plan is built
        // the picked alternates belong to the world (live settings, the world may have been replaced meanwhile)
        new AutoSetupDialog(factory, state.getSettings(), picked -> {
            state.getSettings().setSelectedAltRecipes(new java.util.TreeSet<>(picked));
            state.dataChanged();
        }, plan -> {
            List<Factory> factories = state.getSave().getFactories();
            if (factoryIndex >= factories.size() || !java.util.Objects.equals(factories.get(factoryIndex).getName(), name)) {
                Notifications.error("The factory was changed or removed in the meantime, open Auto setup again");
                return;
            }
            buildPlan(factories.get(factoryIndex), plan);
        }).open();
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
        List<ProductionPlanner.Step> steps = plan.steps().stream().filter(s -> created.containsKey(s.item())).toList();
        List<Integer> depths = steps.stream().map(ProductionPlanner.Step::depth).distinct().sorted().toList();
        Map<Integer, List<ProductionPlanner.Step>> rows = new java.util.HashMap<>();
        steps.forEach(s -> rows.computeIfAbsent(depths.indexOf(s.depth()), k -> new ArrayList<>()).add(s));
        int width = rows.values().stream().mapToInt(List::size).max().orElse(1);

        // bottom row first, the rows above follow their consumers: a supplier goes above the input it feeds (an
        // input on the left side of the machine -> supplier more to the left), so the belts do not cross
        Map<Resource, Double> column = new java.util.EnumMap<>(Resource.class);
        // the generators of a power target sit centred below the chain, their inputs count like a consumer
        int generatorColumn = Math.max(0, (width - 1) / 2);
        List<Resource> generatorInputs = plan.generators() == null ? List.of()
                : plan.generators().inputs().keySet().stream().sorted().toList();
        for (int row = depths.size() - 1; row >= 0; row--) {
            List<ProductionPlanner.Step> line = new ArrayList<>(rows.get(row));
            line.sort(Comparator.comparingDouble(s -> {
                java.util.stream.DoubleStream.Builder at = java.util.stream.DoubleStream.builder();
                steps.stream().filter(c -> c.inputs().containsKey(s.item()) && column.containsKey(c.item()))
                        .forEach(c -> at.add(column.get(c.item()) + inputOffset(c, s.item())));
                int g = generatorInputs.indexOf(s.item());
                if (g >= 0) {
                    at.add(generatorColumn + (g + 0.5) / generatorInputs.size() - 0.5);
                }
                return at.build().average().orElse(0);
            }));
            int offset = (width - line.size()) / 2;
            for (int i = 0; i < line.size(); i++) {
                column.put(line.get(i).item(), (double) offset + i);
                created.get(line.get(i).item()).setPosition(originX + (offset + i) * CELL_WIDTH, originY + row * CELL_HEIGHT);
            }
        }

        // the generators of a power target: the bottom row of the chain (where the target item would be)
        int chainRows = depths.size();
        if (built.generators() != null) {
            built.generators().setPosition(originX + generatorColumn * CELL_WIDTH,
                    originY + chainRows * CELL_HEIGHT);
            chainRows++;
        }

        // what uses up the left overs (processing machines, AWESOME Sink): one row below the chain, centred
        List<FactoryMachine> leftoverRow = new ArrayList<>(built.processing());
        if (built.sink() != null) {
            leftoverRow.add(built.sink());
        }
        int leftoverOffset = Math.max(0, (width - leftoverRow.size()) / 2);
        for (int i = 0; i < leftoverRow.size(); i++) {
            leftoverRow.get(i).setPosition(originX + (leftoverOffset + i) * CELL_WIDTH, originY + chainRows * CELL_HEIGHT);
        }

        // machines without an item of their own (Resource Well Pressurizer) go next to their well extractors; they
        // were added in the same order as the extractors, so the n-th pressurizer belongs to the n-th well
        List<FactoryMachine> wells = factory.getMachines().stream()
                .filter(m -> created.containsValue(m) && m.getMachine() == Machines.RESOURCE_WELL_EXTRACTOR).toList();
        List<FactoryMachine> extras = factory.getMachines().stream()
                .filter(m -> !created.containsValue(m) && !placedBefore.contains(m) && !leftoverRow.contains(m)
                        && m != built.generators()).toList();
        for (int i = 0; i < extras.size(); i++) {
            FactoryMachine m = extras.get(i);
            FactoryMachine well = i < wells.size() ? wells.get(i) : null;
            double y = well != null ? well.getY() : originY;
            double x = (well != null ? well.getX() : originX) + CELL_WIDTH;
            while (occupied(factory, m, x, y)) {
                x += CELL_WIDTH;
            }
            m.setPosition(x, y);
        }

        // the factory grew: if it runs into another one, it moves to the right until there is room
        int moves = 0;
        while (!layoutValid() && moves < 200) {
            factory.getMachines().forEach(m -> m.setPosition(m.getX() + CELL_WIDTH, m.getY()));
            moves++;
        }
        // everything new, also the pressurizers
        int buildings = factory.getMachines().stream().filter(m -> !placedBefore.contains(m))
                .mapToInt(FactoryMachine::getQuantity).sum();
        String what = plan.request().power() != null ? Format.power(plan.request().power().megawatts())
                : Format.number(plan.request().amountPerMinute()) + " " + plan.request().target().getDisplayName() + " / min";
        Notifications.success("Built " + buildings + " buildings for " + what
                + (moves > 0 ? " (factory moved to make room)" : ""));
        state.dataChanged();
    }

    // where an input sits on the machine box, from -0.5 (left edge) to 0.5 (right edge): the input chips are shown in
    // the order of the Resource enum (EnumMap of FactoryMachine.getInputsPerMinute)
    private static double inputOffset(ProductionPlanner.Step consumer, Resource input) {
        List<Resource> ports = consumer.inputs().keySet().stream().sorted().toList();
        int index = ports.indexOf(input);
        return index < 0 ? 0 : (index + 0.5) / ports.size() - 0.5;
    }

    private static boolean occupied(Factory factory, FactoryMachine except, double x, double y) {
        return factory.getMachines().stream()
                .anyMatch(o -> o != except && Math.round(o.getX()) == Math.round(x) && Math.round(o.getY()) == Math.round(y));
    }

    // ---------- Overlap checks ----------

    record Rect(double x, double y, double width, double height) {
        boolean overlaps(Rect o) {
            return x < o.x + o.width && o.x < x + width && y < o.y + o.height && o.y < y + height;
        }
    }

    // the box around the machines (same as the graph shows), empty factory: its stored place with the min. size
    static Rect bounds(Factory factory) {
        if (factory.getMachines().isEmpty()) {
            return new Rect(factory.getX(), factory.getY(), MIN_FACTORY_WIDTH, MIN_FACTORY_HEIGHT);
        }
        double minX = factory.getMachines().stream().mapToDouble(FactoryMachine::getX).min().orElse(0) - PADDING;
        double minY = factory.getMachines().stream().mapToDouble(FactoryMachine::getY).min().orElse(0) - HEADER;
        double maxX = factory.getMachines().stream().mapToDouble(m -> m.getX() + CELL_WIDTH).max().orElse(0) + PADDING;
        double maxY = factory.getMachines().stream().mapToDouble(m -> m.getY() + CELL_HEIGHT).max().orElse(0) + FOOTER;
        return new Rect(minX, minY, Math.max(MIN_FACTORY_WIDTH, maxX - minX), Math.max(MIN_FACTORY_HEIGHT, maxY - minY));
    }

    // null if no two machines share a grid cell and no two factory boxes overlap, otherwise a message for the user
    private String layoutProblem() {
        List<Factory> factories = state.getSave().getFactories();
        java.util.Set<String> cells = new java.util.HashSet<>();
        for (Factory factory : factories) {
            for (FactoryMachine m : factory.getMachines()) {
                if (!cells.add(Math.round(m.getX()) + ":" + Math.round(m.getY()))) {
                    return "There is already a machine at this place";
                }
            }
        }
        for (int i = 0; i < factories.size(); i++) {
            for (int j = i + 1; j < factories.size(); j++) {
                if (bounds(factories.get(i)).overlaps(bounds(factories.get(j)))) {
                    return "Factories can not overlap, keep some space between them";
                }
            }
        }
        return null;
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
        double width = selected.stream().mapToDouble(m -> m.getX() + CELL_WIDTH).max().orElse(0)
                - selected.stream().mapToDouble(FactoryMachine::getX).min().orElse(0);
        double height = selected.stream().mapToDouble(m -> m.getY() + CELL_HEIGHT).max().orElse(0)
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
            if (edge != null) {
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
        List<FactoryGraph.FactoryBox> boxes = new ArrayList<>();
        List<FactoryGraph.MachineNode> nodes = new ArrayList<>();
        List<FactoryGraph.Edge> edges = new ArrayList<>();

        List<Factory> factories = state.getSave().getFactories();
        for (int i = 0; i < factories.size(); i++) {
            Factory factory = factories.get(i);
            boxes.add(box(i, factory, settings));
            for (FactoryMachine machine : factory.getMachines()) {
                nodes.add(node(i, factory, machine, settings));
            }
            for (Connection c : factory.getConnections()) {
                edges.add(edge(i, factory, c, settings));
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
                ++modelVersion));
    }

    // The box is wrapped around the machines (+ room for name and summary), an empty factory keeps its last place
    private FactoryGraph.FactoryBox box(int index, Factory factory, GameSettings settings) {
        Rect bounds = bounds(factory);
        factory.setPosition(bounds.x(), bounds.y());
        double width = bounds.width();
        double height = bounds.height();
        float power = factory.getPowerBalance(settings);
        // ports of the box: what it needs from other factories (top) and what it has left for them (bottom)
        List<FactoryGraph.Port> imports = sorted(factory.getPortInputs()).stream()
                .map(e -> port(e.getKey(), e.getValue(), state.getSave().linked(index, e.getKey(), false))).toList();
        List<FactoryGraph.Port> exports = sorted(factory.getPortOutputs()).stream()
                .map(e -> port(e.getKey(), e.getValue(), state.getSave().linked(index, e.getKey(), true))).toList();
        return new FactoryGraph.FactoryBox(index, factory.getName(), factory.getX(), factory.getY(), width, height,
                power == 0 ? "" : (power > 0 ? "+" : "") + Format.power(power), imports, exports,
                state.isFactorySelected() && Integer.valueOf(index).equals(state.getSelectedFactoryIndex()));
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
                Icons.pipeColor(l.resource()));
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
                missing != null ? missing : SelectionBar.describe(machine), info(machine, settings), missing != null,
                machine.getX(), machine.getY(), inputs, outputs, machine.isAcceptingAnyItem(), openInputs, openOutputs,
                selected, problem);
    }

    private static String info(FactoryMachine machine, GameSettings settings) {
        List<String> parts = new ArrayList<>();
        if (Math.abs(machine.getClockSpeed() - 1f) > EPSILON) {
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
                transport(c.resource(), c.amountPerMinute()), selected, mismatch, Icons.pipeColor(c.resource()));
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
