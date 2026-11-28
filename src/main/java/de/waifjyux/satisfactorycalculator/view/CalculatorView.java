package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineQualityPowerProduction;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The calculator: the whole screen is the grid. Machine palette on the left edge and world settings on the right
 * edge slide in on hover, the settings of the selected thing appear as a bar at the bottom.
 */
@Route("")
@PageTitle("PioneerLab")
public class CalculatorView extends Div {

    private static final float EPSILON = 0.0001f;

    // Layout (px). The grid cell is the size of one machine, machines snap cell by cell. A factory box is wrapped
    // around its machine cells (+ padding, header for the name, footer for the summary). Same values in factory-graph.tsx.
    static final int CELL_WIDTH = 260;
    static final int CELL_HEIGHT = 240;
    static final int PADDING = 20;
    static final int HEADER = 60;
    static final int FOOTER = 60;
    static final int MIN_FACTORY_WIDTH = 2 * CELL_WIDTH + 2 * PADDING;
    static final int MIN_FACTORY_HEIGHT = CELL_HEIGHT + HEADER + FOOTER;

    private static final List<FactoryGraph.PaletteEntry> PALETTE = Arrays.stream(Machines.values())
            .map(m -> new FactoryGraph.PaletteEntry(m.name(), m.getMachine().getName(), Format.category(m)))
            .toList();

    private static final List<String> FLUIDS = Arrays.stream(Resource.values())
            .filter(Resource::isFluid).map(Resource::name).toList();

    private final CalculatorState state = new CalculatorState();
    private final FactoryGraph graph = new FactoryGraph();
    // counts up with every model, so the client also re-renders when nothing changed (e.g. an undone move)
    private long modelVersion;

    public CalculatorView() {
        setSizeFull();
        addClassName("pl-app");

        graph.setSizeFull();
        // top bar, below it the grid with the drawers and the selection bar on top
        Div stage = new Div(graph, new WorldPanel(state), new SelectionBar(state));
        stage.addClassName("pl-stage");
        add(new TopBar(state), stage);

        graph.onMove(this::moved);
        graph.onConnect(this::connect);
        graph.onSelect(this::select);
        graph.onDelete(this::delete);
        graph.onDrop(this::drop);
        graph.onNewFactory(this::newFactory);

        state.addListener(change -> updateGraph());
        updateGraph();
    }

    // ---------- Graph events ----------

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
        // the factory boxes grow / shrink around their machines
        updateGraph();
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
        if (from == null || to == null || from.machine() == null || to.machine() == null) {
            return;
        }
        if (from.factory() != to.factory()) {
            Notifications.error("Connections between factories are not possible yet");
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
        NodeId node = NodeId.parse(id);
        if (node != null && node.factory() < state.getSave().getFactories().size()) {
            if (node.machine() == null) {
                state.selectFactory(node.factory());
            } else {
                state.selectMachine(node.factory(), node.machine());
            }
        }
    }

    private void delete(FactoryGraph.DeleteEvent event) {
        List<Integer> factories = new ArrayList<>();
        for (String id : event.ids()) {
            EdgeRef edge = EdgeRef.find(state, id);
            NodeId node = NodeId.parse(id);
            if (edge != null) {
                state.getSave().getFactories().get(edge.factory()).disconnect(edge.connection());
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

    static String machineId(int factory, int machine) {
        return "m:" + factory + ":" + machine;
    }

    static String edgeId(int factory, Connection c) {
        return factory + "|" + c.fromMachineId() + "|" + c.toMachineId() + "|" + c.resource().name();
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

        graph.setModel(new FactoryGraph.Model(boxes, nodes, edges, PALETTE, Icons.MACHINE_IMAGES, FLUIDS,
                ++modelVersion));
    }

    // The box is wrapped around the machines (+ room for name and summary), an empty factory keeps its last place
    private FactoryGraph.FactoryBox box(int index, Factory factory, GameSettings settings) {
        Rect bounds = bounds(factory);
        factory.setPosition(bounds.x(), bounds.y());
        double width = bounds.width();
        double height = bounds.height();
        float power = factory.getPowerBalance(settings);
        return new FactoryGraph.FactoryBox(index, factory.getName(), factory.getX(), factory.getY(), width, height,
                power == 0 ? "" : (power > 0 ? "+" : "") + Format.power(power),
                list(factory.getInputs(settings)), list(factory.getOutputs(settings)),
                state.isFactorySelected() && Integer.valueOf(index).equals(state.getSelectedFactoryIndex()));
    }

    // "60 Iron Ore, 12 m³ Water" sorted by amount
    private static String list(Map<Resource, Float> amounts) {
        return amounts.entrySet().stream()
                .sorted(Map.Entry.<Resource, Float>comparingByValue(Comparator.reverseOrder()))
                .map(e -> Format.number(e.getValue()) + (e.getKey().isFluid() ? " m³ " : " ") + e.getKey().getDisplayName())
                .collect(Collectors.joining(", "));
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
        String title = machine.getMachine().getMachine().getName() + (machine.getQuantity() > 1 ? " × " + machine.getQuantity() : "");
        boolean selected = Integer.valueOf(index).equals(state.getSelectedFactoryIndex())
                && Integer.valueOf(machine.getId()).equals(state.getSelectedMachineId());
        return new FactoryGraph.MachineNode(index, machine.getId(), machine.getMachine().name(), title,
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
        // machines without recipe have no amounts yet, so they can not be over-connected
        FactoryMachine from = factory.getMachine(c.fromMachineId());
        boolean over = !from.isOpen() && factory.getOutgoing(c.fromMachineId(), c.resource())
                > from.getOutputsPerMinute(settings).getOrDefault(c.resource(), 0f) + EPSILON;
        FactoryMachine to = factory.getMachine(c.toMachineId());
        if (!to.isAcceptingAnyItem() && !to.isOpen()) {
            over |= factory.getIncoming(c.toMachineId(), c.resource())
                    > to.getInputsPerMinute(settings).getOrDefault(c.resource(), 0f) + EPSILON;
        }
        boolean selected = Integer.valueOf(index).equals(state.getSelectedFactoryIndex()) && c.equals(state.getSelectedConnection());
        return new FactoryGraph.Edge(edgeId(index, c), machineId(index, c.fromMachineId()), machineId(index, c.toMachineId()),
                c.resource().name(), c.resource().getDisplayName(), Icons.url(c.resource()),
                Format.perMinute(c.resource(), c.amountPerMinute()), c.resource().isFluid(),
                transport(c.resource(), c.amountPerMinute()), selected, over);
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
        if (connected <= EPSILON) {
            status = "none";
        } else if (connected > total + EPSILON) {
            status = "over";
        } else if (connected >= total - EPSILON) {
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
