package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.dependency.NpmPackage;
import com.vaadin.flow.component.react.ReactAdapterComponent;
import com.vaadin.flow.function.SerializableConsumer;

import java.util.List;

/**
 * The full screen grid (React Flow, see src/main/frontend/factory-graph.tsx): factory boxes with machines inside,
 * connections as conveyor belts / pipes with 90° corners, machine palette on the left edge.
 * The server is the single source of truth: it sends the whole {@link Model}, the client only reports
 * what the user did and waits for the next model.
 * Node ids: factory "f:0", machine "m:0:3" (factory index : machine id), edge "0|1|2|IRON_ORE".
 */
@Tag("factory-graph")
@JsModule("./factory-graph.tsx")
@NpmPackage(value = "@xyflow/react", version = "12.3.6")
public class FactoryGraph extends ReactAdapterComponent implements HasSize {

    // ---------- Model sent to the client ----------

    // status: none (nothing connected), partial, full, over (more connected than produced / needed),
    // pending (connection to a machine that has no recipe yet). icon = picture url of the resource
    public record Port(String resource, String name, boolean fluid, String icon, String amount, String connected,
                       String status) {
    }

    // imports = what the factory needs from outside (connected = linked from other factories), exports = what it has
    // left (connected = linked to other factories)
    // logistics = the factory is in the logistics mode (port chips take belts, see Logistics)
    public record FactoryBox(int index, String name, double x, double y, double width, double height,
                             String power, List<Port> imports, List<Port> exports, boolean selected, boolean logistics) {
    }

    // Logistics mode: a group is drawn as its single machines. cells = width in grid cells, columns = connector columns
    // per machine (65 px each), offset = column of a connector inside its machine
    public record LxPort(String handle, String name, String icon, boolean fluid, int offset) {
    }

    // ratio = how fast this machine runs (0..1), status = "full" / "partial" / "stopped", tip = why
    // inputs = what comes in per minute at every input connector (same order as Lx.inputs), null = nothing shown
    public record LxMachine(int index, float ratio, String label, String status, String tip, String possible,
                            List<LxRate> inputs) {
    }

    // an amount per minute at a connector: label = what really flows, possible = what it would be at 100 % (null = same)
    public record LxRate(String label, String possible) {
    }

    public record Lx(int cells, int columns, List<LxPort> inputs, List<LxPort> outputs, List<LxMachine> machines) {
    }

    // splitter / merger / junction of the logistics mode, x / y = top left corner of its sub cell
    public record PartNode(int factory, int id, String type, String name, double x, double y, String resource,
                           String icon, String flow, boolean fluid, boolean selected, String tip, int rotation,
                           List<String> connected, List<String> spare) {
    }

    // openInputs / openOutputs: machine without recipe yet, resources it can still take / send (null otherwise)
    // title = machine name, quantity = number of machines in the group (shown in front of the name)
    public record MachineNode(int factory, int id, String type, String title, int quantity, String recipe, String info,
                              boolean missing, double x, double y,
                              List<Port> inputs, List<Port> outputs, boolean acceptsAnyItem,
                              List<String> openInputs, List<String> openOutputs,
                              boolean selected, boolean problem, Lx lx) {
    }

    // kind = "belt" (between machines of a factory), "link" (between two factories), "feed" (factory input port ->
    // machine that still misses it) or "collect" (machine with something left -> factory output port); feed / collect
    // are not stored, they follow from what is missing / left
    // transport = belts / pipes needed per tier (shown when hovering the connection)
    // kind "lbelt" = belt / pipe of the logistics mode: fromHandle / toHandle = the connectors, tier = "Mk.2",
    // load = "75 %" (problem = too small, the load is then what would go over it)
    public record Edge(String id, String kind, String from, String to, String resource, String name, String icon,
                       String label, boolean fluid, List<TransportRow> transport, boolean selected, boolean problem,
                       String color,  // color = pipe color of a fluid (null for items)
                       String fromHandle, String toHandle, String tier, String load,
                       List<double[]> route) {  // logistics belts: corners from the server router (LogisticsRouter), null = the page routes it
    }

    // e.g. "Mk.1", 2 (belts), "75 %", best = smallest tier where one belt / pipe is enough
    public record TransportRow(String name, int count, String utilization, boolean best) {
    }

    public record PaletteEntry(String type, String name, String category) {
    }

    // Plan together: somebody else changed this node (machine / factory id) just now, key = unique per change
    public record Mark(String id, String key, String name, String color) {
    }

    public record Model(List<FactoryBox> factories, List<MachineNode> machines, List<Edge> edges,
                        List<PaletteEntry> palette, List<String> images, List<String> fluids,
                        List<Mark> marks, long version, List<PartNode> parts) {
    }

    // ---------- Events from the client ----------

    public record Position(String id, double x, double y) {
    }

    // positions of all moved nodes (factory boxes and machines) after a drag
    public record MoveEvent(List<Position> nodes) {
    }

    public record ConnectEvent(String from, String to, String resource) {
    }

    // logistics mode: a belt between two connectors (node ids + handle ids)
    public record BeltEvent(String from, String fromHandle, String to, String toHandle) {
    }

    // id = node / edge id, empty = nothing selected; add = Ctrl was held (machine is added to / taken out of the selection)
    public record SelectEvent(String id, boolean add) {
    }

    // machines inside the rectangle drawn with Ctrl + drag (node ids, may also contain factories, they are ignored)
    public record SelectManyEvent(List<String> ids) {
    }

    // Ctrl+D: duplicate what is selected
    public record DuplicateEvent() {
    }

    public record DeleteEvent(List<String> ids) {
    }

    // machine from the palette dropped on the grid, factory = index of the box below or -1
    public record DropEvent(String type, int factory, double x, double y) {
    }

    // Ctrl+Z / Ctrl+Y on the grid: action = "undo" or "redo"
    public record HistoryEvent(String action) {
    }

    // "New factory" clicked, (x, y) = middle of the visible grid
    public record NewFactoryEvent(double x, double y) {
    }

    public FactoryGraph() {
        setState("model", new Model(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), 0, List.of()));
        getElement().getStyle().set("display", "block");
    }

    public void setModel(Model model) {
        setState("model", model);
    }

    public void onMove(SerializableConsumer<MoveEvent> listener) {
        listen("graph-move", MoveEvent.class, listener);
    }

    public void onConnect(SerializableConsumer<ConnectEvent> listener) {
        listen("graph-connect", ConnectEvent.class, listener);
    }

    public void onBelt(SerializableConsumer<BeltEvent> listener) {
        listen("graph-belt", BeltEvent.class, listener);
    }

    public void onSelect(SerializableConsumer<SelectEvent> listener) {
        listen("graph-select", SelectEvent.class, listener);
    }

    public void onSelectMany(SerializableConsumer<SelectManyEvent> listener) {
        listen("graph-select-many", SelectManyEvent.class, listener);
    }

    public void onDuplicate(SerializableConsumer<DuplicateEvent> listener) {
        listen("graph-duplicate", DuplicateEvent.class, listener);
    }

    public void onDelete(SerializableConsumer<DeleteEvent> listener) {
        listen("graph-delete", DeleteEvent.class, listener);
    }

    public void onDrop(SerializableConsumer<DropEvent> listener) {
        listen("graph-drop", DropEvent.class, listener);
    }

    public void onHistory(SerializableConsumer<HistoryEvent> listener) {
        listen("graph-history", HistoryEvent.class, listener);
    }

    public void onNewFactory(SerializableConsumer<NewFactoryEvent> listener) {
        listen("graph-new-factory", NewFactoryEvent.class, listener);
    }

    private <T> void listen(String event, Class<T> type, SerializableConsumer<T> listener) {
        getElement().addEventListener(event, e -> listener.accept(readFromJson(e.getEventData().get("event.detail"), type)))
                .addEventData("event.detail");
    }

}
