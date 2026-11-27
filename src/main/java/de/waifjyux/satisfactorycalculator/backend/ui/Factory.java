package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A factory: machine groups + connections (edge list) between them, placed on the ui grid at (gridX, gridY).
 * Output = everything produced that does not go into another machine,
 * Input  = everything consumed that does not come from another machine.
 */
@Getter
@Setter
@NoArgsConstructor
public class Factory {

    private static final float EPSILON = 0.0001f;

    private String name;
    private int gridX;
    private int gridY;
    private List<FactoryMachine> machines = new ArrayList<>();
    private List<Connection> connections = new ArrayList<>();

    public Factory(String name, int gridX, int gridY) {
        this.name = name;
        this.gridX = gridX;
        this.gridY = gridY;
    }

    // ---------- Machines ----------

    public FactoryMachine addMachine(Machines machine) {
        int id = machines.stream().mapToInt(FactoryMachine::getId).max().orElse(0) + 1;
        FactoryMachine factoryMachine = new FactoryMachine(id, machine);
        machines.add(factoryMachine);
        return factoryMachine;
    }

    public void removeMachine(int id) {
        machines.removeIf(machine -> machine.getId() == id);
        connections.removeIf(connection -> connection.fromMachineId() == id || connection.toMachineId() == id);
    }

    public FactoryMachine getMachine(int id) {
        return machines.stream()
                .filter(machine -> machine.getId() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Machine " + id + " does not exist in " + name));
    }

    // ---------- Connections ----------

    public Connection connect(int fromMachineId, int toMachineId, Resource resource, float amountPerMinute) {
        if (fromMachineId == toMachineId) {
            throw new IllegalArgumentException("A machine can not be connected to itself");
        }
        getMachine(fromMachineId);
        getMachine(toMachineId);
        Connection connection = new Connection(fromMachineId, toMachineId, resource, amountPerMinute);
        connections.add(connection);
        return connection;
    }

    public void disconnect(Connection connection) {
        connections.remove(connection);
    }

    // ---------- Calculations ----------

    // Everything produced that does not go into another machine (per minute)
    public Map<Resource, Float> getOutputs(GameSettings settings) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        for (FactoryMachine machine : machines) {
            machine.getOutputsPerMinute(settings).forEach((resource, amount) -> {
                float left = amount - connected(machine.getId(), resource, true);
                if (left > EPSILON) {
                    result.merge(resource, left, Float::sum);
                }
            });
        }
        return result;
    }

    // Everything consumed that does not come from another machine (per minute)
    public Map<Resource, Float> getInputs(GameSettings settings) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        for (FactoryMachine machine : machines) {
            machine.getInputsPerMinute(settings).forEach((resource, amount) -> {
                float missing = amount - connected(machine.getId(), resource, false);
                if (missing > EPSILON) {
                    result.merge(resource, missing, Float::sum);
                }
            });
        }
        return result;
    }

    private float connected(int machineId, Resource resource, boolean outgoing) {
        float sum = 0f;
        for (Connection connection : connections) {
            int id = outgoing ? connection.fromMachineId() : connection.toMachineId();
            if (id == machineId && connection.resource() == resource) {
                sum += connection.amountPerMinute();
            }
        }
        return sum;
    }

    // MW, negative = consumption
    public float getPowerConsumption(GameSettings settings) {
        return (float) machines.stream().mapToDouble(machine -> machine.getPowerConsumption(settings)).sum();
    }

    // MW, positive = production
    public float getPowerProduction(GameSettings settings) {
        return (float) machines.stream().mapToDouble(machine -> machine.getPowerProduction(settings)).sum();
    }

    public float getPowerBalance(GameSettings settings) {
        return getPowerProduction(settings) + getPowerConsumption(settings);
    }

    // ---------- Json ----------

    public String toJson() {
        return Json.write(this);
    }

    public static Factory fromJson(String json) {
        return Json.read(json, Factory.class);
    }

}
