package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.logistics.Logistics;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The logistics mode of a factory as it was when the player switched to the simple mode (user 2026-12-03: "switching
 * to simple must not delete the splitter / merger configuration, I want to switch between the clean look and the build
 * plan"): the machines with their places in the logistics view, the (simulated) connections and all belts / parts.
 * Saved with the factory; switching back uses it (LogisticsSections: lay the changed sections again, keep and clean
 * up, or back to exactly this). id: changes with every park (the background preparation is keyed by it).
 */
@Getter
@Setter
@NoArgsConstructor
public class LogisticsSave {

    private String id = UUID.randomUUID().toString();
    private List<FactoryMachine> machines = new ArrayList<>();
    private List<Connection> connections = new ArrayList<>();
    private Logistics logistics;

    // the factory as it is now (in the logistics mode), as deep copies
    public static LogisticsSave of(Factory factory) {
        LogisticsSave save = new LogisticsSave();
        save.machines = new ArrayList<>(factory.getMachines());
        save.connections = new ArrayList<>(factory.getConnections());
        save.logistics = factory.getLogistics();
        return save.copy();
    }

    // what the sections laid again in the background depend on: the simple state of the factory (machines with their
    // places, connections), the world settings and which kept layout (its id). Cheap: the kept layout itself is not
    // written
    public static String fingerprint(Factory factory, GameSettings settings) {
        LogisticsSave save = factory.getLogisticsSave();
        return (save == null ? "-" : save.id) + "|" + Json.write(factory.getMachines()) + "|"
                + Json.write(factory.getConnections()) + "|" + settings.toJson();
    }

    // a copy of the simple state (machines, connections) with this kept layout (shared, it is only read), for the
    // background: the live factory may change meanwhile
    public static Factory simpleCopy(Factory factory) {
        Factory light = new Factory(factory.getName(), factory.getGridX(), factory.getGridY());
        light.setMachines(factory.getMachines());
        light.setConnections(factory.getConnections());
        Factory copy = light.copy();
        copy.setLogisticsSave(factory.getLogisticsSave());
        return copy;
    }

    // a deep copy (json round trip: machines, belts and parts are mutable)
    public LogisticsSave copy() {
        LogisticsSave copy = Json.read(Json.write(this), LogisticsSave.class);
        copy.id = id;
        return copy;
    }

}
