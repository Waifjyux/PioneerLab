package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private double x;                          // top left corner of the factory box on the ui canvas
    private double y;
    private List<FactoryMachine> machines = new ArrayList<>();
    private List<Connection> connections = new ArrayList<>();

    public Factory(String name, int gridX, int gridY) {
        this.name = name;
        this.gridX = gridX;
        this.gridY = gridY;
    }

    public void setPosition(double x, double y) {
        this.x = x;
        this.y = y;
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

    // Connects two machines with a fixed amount per minute (throws if the connection is not possible)
    public Connection connect(int fromMachineId, int toMachineId, Resource resource, float amountPerMinute) {
        String problem = checkConnection(fromMachineId, toMachineId, resource);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        if (amountPerMinute <= 0) {
            throw new IllegalArgumentException("The amount of a connection must be greater than 0");
        }
        Connection connection = new Connection(fromMachineId, toMachineId, resource, amountPerMinute);
        connections.add(connection);
        return connection;
    }

    // Connects two machines with as much as possible: min(what the source has left, what the target still needs).
    // Returns the connection (null in the rare case that it had to be removed after a recipe was chosen automatically)
    public Connection connect(int fromMachineId, int toMachineId, Resource resource, GameSettings settings) {
        String problem = checkConnection(fromMachineId, toMachineId, resource, settings);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        float amount = getSuggestedAmount(fromMachineId, toMachineId, resource, settings);
        if (amount <= EPSILON) {
            FactoryMachine from = getMachine(fromMachineId);
            FactoryMachine to = getMachine(toMachineId);
            boolean sourceEmpty = from.getOutputsPerMinute(settings).getOrDefault(resource, 0f)
                    - getOutgoing(fromMachineId, resource) <= EPSILON;
            throw new IllegalArgumentException(sourceEmpty
                    ? name(from) + " has no " + resource.getDisplayName() + " left, all of it already goes to other machines"
                    : name(to) + " already gets all the " + resource.getDisplayName() + " it needs");
        }
        connect(fromMachineId, toMachineId, resource, amount);
        // an open machine (no recipe yet) gets its recipe once only one fits, the amount is then corrected
        autoChoose(fromMachineId, settings);
        autoChoose(toMachineId, settings);
        return findConnection(fromMachineId, toMachineId, resource);
    }

    // null if the connection is possible, otherwise a message for the user why not.
    // Open machines (no recipe yet) accept everything at least one of their recipes still fits.
    public String checkConnection(int fromMachineId, int toMachineId, Resource resource) {
        return checkConnection(fromMachineId, toMachineId, resource, null);
    }

    // settings: only the allowed (alternate) recipes count for open machines, null = all recipes
    public String checkConnection(int fromMachineId, int toMachineId, Resource resource, GameSettings settings) {
        if (fromMachineId == toMachineId) {
            return "A machine can not be connected to itself";
        }
        FactoryMachine from = findMachine(fromMachineId);
        FactoryMachine to = findMachine(toMachineId);
        if (from == null || to == null) {
            return "Machine does not exist";
        }
        if (resource == null) {
            return "No resource selected";
        }
        if (from.isOpen() && to.isOpen()) {
            return "Pick a recipe for one of the two machines first";
        }
        if (!canSupply(from, resource, settings)) {
            return name(from) + (from.isOpen() ? " has no recipe that makes " : " does not produce ") + resource.getDisplayName();
        }
        if (!canAccept(to, resource, settings)) {
            return name(to) + (to.isOpen() ? " has no recipe that uses " : " does not need ") + resource.getDisplayName();
        }
        if (findConnection(fromMachineId, toMachineId, resource) != null) {
            return "These machines are already connected with " + resource.getDisplayName();
        }
        return null;
    }

    // min(what the source has left, what the target still needs); the AWESOME Sink and open machines take everything
    // that is left, an open source sends what the target still needs
    public float getSuggestedAmount(int fromMachineId, int toMachineId, Resource resource, GameSettings settings) {
        return Math.max(0f, Math.min(left(getMachine(fromMachineId), resource, settings, null),
                missing(getMachine(toMachineId), resource, settings, null)));
    }

    // what a machine can still send of a resource (without the given connection), open machines: unlimited
    private float left(FactoryMachine machine, Resource resource, GameSettings settings, Connection without) {
        if (machine.isOpen()) {
            return Float.MAX_VALUE;
        }
        float sent = getOutgoing(machine.getId(), resource) - (without == null ? 0f : without.amountPerMinute());
        return machine.getOutputsPerMinute(settings).getOrDefault(resource, 0f) - sent;
    }

    // what a machine still needs of a resource (without the given connection), sink / open machines: unlimited
    private float missing(FactoryMachine machine, Resource resource, GameSettings settings, Connection without) {
        if (machine.isOpen() || machine.isAcceptingAnyItem()) {
            return Float.MAX_VALUE;
        }
        float got = getIncoming(machine.getId(), resource) - (without == null ? 0f : without.amountPerMinute());
        return machine.getInputsPerMinute(settings).getOrDefault(resource, 0f) - got;
    }

    // ---------- Open machines: recipes that fit the connections ----------

    // Recipes of the machine that use everything going in and make everything going out (all recipes if unconnected)
    public List<MachineRecipe> getMatchingRecipes(int machineId) {
        return getMatchingRecipes(machineId, null);
    }

    // only the recipes the settings allow (alternate recipes), settings null = all
    public List<MachineRecipe> getMatchingRecipes(int machineId, GameSettings settings) {
        return matchingRecipes(getMachine(machineId), null, null, settings);
    }

    // Resources an extractor can extract that fit its outgoing connections
    public List<Resource> getMatchingResources(int machineId) {
        return matchingResources(getMachine(machineId), null);
    }

    // Resources an open machine can still take on a new port (union over the matching recipes, without the connected ones)
    public Set<Resource> getPossibleInputs(int machineId) {
        return getPossibleInputs(machineId, null);
    }

    public Set<Resource> getPossibleInputs(int machineId, GameSettings settings) {
        Set<Resource> result = EnumSet.noneOf(Resource.class);
        matchingRecipes(getMachine(machineId), null, null, settings)
                .forEach(r -> r.getRecipe().inputs().forEach(t -> result.add(t.resource())));
        // already connected resources have their own port (more belts of them can go there)
        result.removeAll(connectedResources(machineId, false));
        return result;
    }

    // Resources an open machine can still send on a new port (union over the matching recipes / extractable resources)
    public Set<Resource> getPossibleOutputs(int machineId) {
        return getPossibleOutputs(machineId, null);
    }

    public Set<Resource> getPossibleOutputs(int machineId, GameSettings settings) {
        FactoryMachine machine = getMachine(machineId);
        Set<Resource> result = EnumSet.noneOf(Resource.class);
        matchingRecipes(machine, null, null, settings).forEach(r -> r.getRecipe().outputs().forEach(t -> result.add(t.resource())));
        result.addAll(matchingResources(machine, null));
        result.removeAll(connectedResources(machineId, true));
        return result;
    }

    private List<MachineRecipe> matchingRecipes(FactoryMachine machine, Resource extraInput, Resource extraOutput,
                                                GameSettings settings) {
        Set<Resource> in = connectedResources(machine.getId(), false);
        Set<Resource> out = connectedResources(machine.getId(), true);
        if (extraInput != null) {
            in.add(extraInput);
        }
        if (extraOutput != null) {
            out.add(extraOutput);
        }
        return machine.getMachine().getRecipes().stream()
                .filter(r -> settings == null || settings.isAllowed(r))
                .filter(r -> resources(r.getRecipe().inputs()).containsAll(in)
                        && resources(r.getRecipe().outputs()).containsAll(out))
                .sorted(Comparator.comparing((MachineRecipe r) -> r.getRecipe().isAltRecipe())
                        .thenComparing(r -> r.getRecipe().name()))
                .toList();
    }

    private List<Resource> matchingResources(FactoryMachine machine, Resource extraOutput) {
        if (!machine.getMachine().is(MachineResourceExtraction.class) || !connectedResources(machine.getId(), false).isEmpty()) {
            return List.of();
        }
        Set<Resource> out = connectedResources(machine.getId(), true);
        if (extraOutput != null) {
            out.add(extraOutput);
        }
        return machine.getMachine().as(MachineResourceExtraction.class).getValidResources().stream()
                .filter(r -> out.stream().allMatch(r::equals))
                .toList();
    }

    private static Set<Resource> resources(List<Recipe.RecipeThroughput> throughputs) {
        Set<Resource> result = EnumSet.noneOf(Resource.class);
        throughputs.forEach(t -> result.add(t.resource()));
        return result;
    }

    private Set<Resource> connectedResources(int machineId, boolean outgoing) {
        Set<Resource> result = EnumSet.noneOf(Resource.class);
        for (Connection c : connections) {
            if ((outgoing ? c.fromMachineId() : c.toMachineId()) == machineId) {
                result.add(c.resource());
            }
        }
        return result;
    }

    private boolean canSupply(FactoryMachine machine, Resource resource, GameSettings settings) {
        if (!machine.isOpen()) {
            return machine.produces(resource);
        }
        return !matchingRecipes(machine, null, resource, settings).isEmpty() || !matchingResources(machine, resource).isEmpty();
    }

    private boolean canAccept(FactoryMachine machine, Resource resource, GameSettings settings) {
        if (!machine.isOpen()) {
            return machine.consumes(resource);
        }
        return !matchingRecipes(machine, resource, null, settings).isEmpty();
    }

    // If exactly one recipe / resource fits the connections of an open machine it is chosen. Returns true if chosen.
    public boolean autoChoose(int machineId, GameSettings settings) {
        FactoryMachine machine = getMachine(machineId);
        if (!machine.isOpen()) {
            return false;
        }
        List<MachineRecipe> recipes = getMatchingRecipes(machineId, settings);
        List<Resource> resources = getMatchingResources(machineId);
        if (machine.getMachine().hasRecipes() && recipes.size() == 1) {
            machine.setRecipe(recipes.getFirst());
        } else if (!machine.getMachine().hasRecipes() && resources.size() == 1) {
            machine.setExtractedResource(resources.getFirst());
        } else {
            return false;
        }
        fitConnections(machineId, settings);
        return true;
    }

    // After a recipe change: connections of the machine that are now too big are reduced to what is possible
    // (removed if nothing is possible), so a connection made to an open machine gets the right amount
    public void fitConnections(int machineId, GameSettings settings) {
        for (Connection c : List.copyOf(connections)) {
            if (c.fromMachineId() != machineId && c.toMachineId() != machineId) {
                continue;
            }
            float max = Math.min(left(getMachine(c.fromMachineId()), c.resource(), settings, c),
                    missing(getMachine(c.toMachineId()), c.resource(), settings, c));
            if (max <= EPSILON) {
                connections.remove(c);
            } else if (c.amountPerMinute() > max + EPSILON) {
                setConnectionAmount(c, max);
            }
        }
    }

    // Auto balance: sets the number of machines so the machine uses everything its suppliers have (or, without
    // incoming connections, makes everything its consumers need), with the current clock speed / somersloops.
    // Afterwards the connections of the machine are set to what is possible now. Returns the new number of machines,
    // throws with a message for the user if there is nothing to balance against.
    public int balance(int machineId, GameSettings settings) {
        return balance(machineId, settings, false);
    }

    // fitClock: the number of machines is rounded up and then the clock speed of all of them is lowered so they use
    // exactly what comes in (e.g. 250 ore -> 9 smelters at 92.59 %), like in the game. Rounded down to 0.01 %.
    public int balance(int machineId, GameSettings settings, boolean fitClock) {
        FactoryMachine machine = getMachine(machineId);
        if (machine.isOpen()) {
            throw new IllegalArgumentException("Pick a recipe first");
        }
        List<Connection> incoming = connections.stream().filter(c -> c.toMachineId() == machineId).toList();
        List<Connection> outgoing = connections.stream().filter(c -> c.fromMachineId() == machineId).toList();
        float ratio;
        if (!incoming.isEmpty() && !machine.isAcceptingAnyItem()) {
            // the scarcest input decides
            ratio = ratio(machine.getInputsPerMinute(settings), machine.getQuantity(), incoming,
                    c -> left(getMachine(c.fromMachineId()), c.resource(), settings, c), false);
        } else if (!outgoing.isEmpty()) {
            // every consumer gets what it needs, a bit too much of a second output is left over
            ratio = ratio(machine.getOutputsPerMinute(settings), machine.getQuantity(), outgoing,
                    c -> missing(getMachine(c.toMachineId()), c.resource(), settings, c), true);
        } else {
            throw new IllegalArgumentException("Connect the machine first, it is balanced against its connections");
        }
        if (Float.isNaN(ratio)) {
            throw new IllegalArgumentException("Nothing to balance against, the connected machines have no recipe yet");
        }
        int quantity = Math.max(1, (int) Math.ceil(ratio - 0.001f));
        if (fitClock) {
            double clock = machine.getClockSpeed() * ratio / quantity;
            clock = Math.floor(clock * 10000 + 0.01) / 10000;
            machine.setClockSpeed((float) Math.max(FactoryMachine.MIN_CLOCK_SPEED, Math.min(FactoryMachine.MAX_CLOCK_SPEED, clock)));
        }
        machine.setQuantity(quantity);
        // connections grow / shrink to the new amounts
        for (Connection c : List.copyOf(connections)) {
            if (c.fromMachineId() != machineId && c.toMachineId() != machineId) {
                continue;
            }
            float max = Math.min(left(getMachine(c.fromMachineId()), c.resource(), settings, c),
                    missing(getMachine(c.toMachineId()), c.resource(), settings, c));
            if (max <= EPSILON) {
                connections.remove(c);
            } else if (max < Float.MAX_VALUE / 2) {
                setConnectionAmount(c, max);
            }
        }
        return quantity;
    }

    // machines needed per connected resource (available / per machine); min over the resources (inputs) or max
    // (outputs), NaN if every connected end is unlimited (open machine / sink)
    private float ratio(Map<Resource, Float> perMinute, int quantity, List<Connection> connected,
                        java.util.function.ToDoubleFunction<Connection> available, boolean max) {
        Map<Resource, Double> sums = new java.util.EnumMap<>(Resource.class);
        for (Connection c : connected) {
            sums.merge(c.resource(), available.applyAsDouble(c), Double::sum);
        }
        float result = Float.NaN;
        for (Map.Entry<Resource, Double> e : sums.entrySet()) {
            float perMachine = perMinute.getOrDefault(e.getKey(), 0f) / quantity;
            if (perMachine <= EPSILON || e.getValue() >= Float.MAX_VALUE / 2) {
                continue;
            }
            float r = (float) (e.getValue() / perMachine);
            result = Float.isNaN(result) ? r : (max ? Math.max(result, r) : Math.min(result, r));
        }
        return result;
    }

    public Connection findConnection(int fromMachineId, int toMachineId, Resource resource) {
        return connections.stream()
                .filter(c -> c.fromMachineId() == fromMachineId && c.toMachineId() == toMachineId && c.resource() == resource)
                .findFirst()
                .orElse(null);
    }

    // Replaces the amount of an existing connection, returns the new connection
    public Connection setConnectionAmount(Connection connection, float amountPerMinute) {
        if (amountPerMinute <= 0) {
            throw new IllegalArgumentException("The amount of a connection must be greater than 0");
        }
        int index = connections.indexOf(connection);
        if (index < 0) {
            throw new IllegalArgumentException("Connection does not exist");
        }
        Connection changed = new Connection(connection.fromMachineId(), connection.toMachineId(),
                connection.resource(), amountPerMinute);
        connections.set(index, changed);
        return changed;
    }

    public void disconnect(Connection connection) {
        connections.remove(connection);
    }

    // Removes connections whose resource is no longer produced / needed (e.g. after a recipe change), returns how many
    public int removeInvalidConnections() {
        int before = connections.size();
        connections.removeIf(c -> {
            FactoryMachine from = findMachine(c.fromMachineId());
            FactoryMachine to = findMachine(c.toMachineId());
            return from == null || to == null || !canSupply(from, c.resource(), null) || !canAccept(to, c.resource(), null);
        });
        return before - connections.size();
    }

    // Sum of everything a machine sends away of a resource (per minute)
    public float getOutgoing(int machineId, Resource resource) {
        return connected(machineId, resource, true);
    }

    // Sum of everything a machine receives of a resource (per minute)
    public float getIncoming(int machineId, Resource resource) {
        return connected(machineId, resource, false);
    }

    private FactoryMachine findMachine(int id) {
        return machines.stream().filter(machine -> machine.getId() == id).findFirst().orElse(null);
    }

    private static String name(FactoryMachine machine) {
        return machine.getMachine().getMachine().getName() + " #" + machine.getId();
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

    // Everything produced inside the factory (per minute)
    public Map<Resource, Float> getProduced(GameSettings settings) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        for (FactoryMachine machine : machines) {
            machine.getOutputsPerMinute(settings).forEach((resource, amount) -> result.merge(resource, amount, Float::sum));
        }
        return result;
    }

    // Everything consumed inside the factory (per minute), the AWESOME Sink consumes what goes into it
    public Map<Resource, Float> getConsumed(GameSettings settings) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        for (FactoryMachine machine : machines) {
            machine.getInputsPerMinute(settings).forEach((resource, amount) -> result.merge(resource, amount, Float::sum));
        }
        for (Connection connection : connections) {
            if (getMachine(connection.toMachineId()).isAcceptingAnyItem()) {
                result.merge(connection.resource(), connection.amountPerMinute(), Float::sum);
            }
        }
        return result;
    }

    // Connections that do not add up: a machine sends more than it produces or gets more than it needs
    public List<String> getProblems(GameSettings settings) {
        List<String> problems = new ArrayList<>();
        for (FactoryMachine machine : machines) {
            machine.getOutputsPerMinute(settings).forEach((resource, produced) -> {
                float outgoing = getOutgoing(machine.getId(), resource);
                if (outgoing > produced + EPSILON) {
                    problems.add(name(machine) + " sends " + format(outgoing) + " " + resource.getDisplayName()
                            + "/min but only produces " + format(produced));
                }
            });
            if (!machine.isAcceptingAnyItem()) {
                machine.getInputsPerMinute(settings).forEach((resource, needed) -> {
                    float incoming = getIncoming(machine.getId(), resource);
                    if (incoming > needed + EPSILON) {
                        problems.add(name(machine) + " gets " + format(incoming) + " " + resource.getDisplayName()
                                + "/min but only needs " + format(needed));
                    }
                });
            }
        }
        return problems;
    }

    private static String format(float value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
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
