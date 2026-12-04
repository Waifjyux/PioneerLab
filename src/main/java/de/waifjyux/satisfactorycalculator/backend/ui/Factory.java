package de.waifjyux.satisfactorycalculator.backend.ui;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

    // tolerance for float sums (amounts are shown with 2 decimals, so this is invisible)
    private static final float EPSILON = 0.001f;

    // tolerance for an amount: EPSILON or 0.001 % of it (a clock speed exact to 0.0001 % is a tiny bit off, at
    // 2500 / min that is more than EPSILON). Below that an amount counts as zero / as exactly right.
    public static float tolerance(float amount) {
        return Math.max(EPSILON, Math.abs(amount) * 1e-5f);
    }

    // machine id of the factory ports in a connection: from PORT = factory input (comes from outside / other
    // factories), to PORT = factory output. Port connections are only made on purpose (connectPorts), never automatic.
    public static final int PORT = -1;

    private String name;
    private int gridX;
    private int gridY;
    private double x;                          // top left corner of the factory box on the ui canvas
    private double y;
    private List<FactoryMachine> machines = new ArrayList<>();
    private List<Connection> connections = new ArrayList<>();
    // logistics mode (every machine on its own, belts with tiers, splitters / mergers), null = simple mode. In the
    // logistics mode the connections are derived from the simulated flow (refresh), see LogisticsSimulation
    private de.waifjyux.satisfactorycalculator.backend.logistics.Logistics logistics;
    // simple mode: the logistics mode as it was when the player left it (kept for switching back), null = none
    private LogisticsSave logisticsSave;
    // simple mode: the changed sections already laid again in the background (LogisticsPrefetch), not saved
    @JsonIgnore
    private volatile de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsSections.Prepared prepared;
    // the background job that is preparing it (cancelled by the next change), not saved
    @JsonIgnore
    private volatile java.util.concurrent.Future<?> preparing;

    public Factory(String name, int gridX, int gridY) {
        this.name = name;
        this.gridX = gridX;
        this.gridY = gridY;
    }

    public void setPosition(double x, double y) {
        this.x = x;
        this.y = y;
    }

    // removes every machine, belt and part, name / place / mode stay (links to its ports go with removeInvalidLinks);
    // returns the number of machine groups removed
    public int clear() {
        int removed = machines.size();
        machines.clear();
        connections.clear();
        if (logistics != null) {
            logistics = new de.waifjyux.satisfactorycalculator.backend.logistics.Logistics();
        }
        logisticsSave = null;
        prepared = null;
        return removed;
    }

    // the whole factory moved: the places kept for the other mode move along (simple places in the logistics mode,
    // the kept logistics layout in the simple mode)
    public void shiftKept(double dx, double dy) {
        if (logistics != null && logistics.getSimplePlaces() != null) {
            logistics.getSimplePlaces().values().forEach(p -> {
                p[0] += dx;
                p[1] += dy;
            });
        }
        if (logisticsSave != null) {
            logisticsSave.getMachines().forEach(m -> m.setPosition(m.getX() + dx, m.getY() + dy));
            if (logisticsSave.getLogistics() != null) {
                logisticsSave.getLogistics().getParts().forEach(p -> {
                    p.setX(p.getX() + dx);
                    p.setY(p.getY() + dy);
                });
            }
            prepared = null;
        }
    }

    // a deep copy (json round trip), e.g. to work on it in the background
    public Factory copy() {
        return Json.read(Json.write(this), Factory.class);
    }

    // takes over machines, connections and both logistics states of another factory (name / place stay)
    public void replaceContent(Factory other) {
        machines = other.machines;
        connections = other.connections;
        logistics = other.logistics;
        logisticsSave = other.logisticsSave;
        prepared = null;
    }

    // ---------- Logistics mode ----------

    @JsonIgnore
    public boolean isLogisticsMode() {
        return logistics != null;
    }

    // logistics mode: removes belts that no longer fit, simulates the flow and replaces the connections by it
    public void refresh(GameSettings settings) {
        if (logistics == null) {
            return;
        }
        de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsEditor.removeInvalid(this, settings);
        var result = de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsSimulation.run(this, settings);
        logistics.setResult(result);
        connections = new ArrayList<>(result.connections());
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

    // copies of the given machines with all their settings, moved by dx / dy, plus copies of the belts between them
    // (belts to other machines or to the factory ports are not copied). Returns original id -> copy, in order
    public Map<Integer, FactoryMachine> duplicate(java.util.Collection<Integer> ids, double dx, double dy) {
        Map<Integer, FactoryMachine> copies = new java.util.LinkedHashMap<>();
        for (int id : ids) {
            FactoryMachine original = getMachine(id);
            FactoryMachine copy = addMachine(original.getMachine());
            copy.setRecipe(original.getRecipe());
            copy.setExtractedResource(original.getExtractedResource());
            copy.setNodeQuality(original.getNodeQuality());
            copy.setClockSpeed(original.getClockSpeed());
            copy.setSomersloops(original.getSomersloops());
            copy.setQuantity(original.getQuantity());
            copy.setPosition(original.getX() + dx, original.getY() + dy);
            copies.put(id, copy);
        }
        for (Connection c : List.copyOf(connections)) {
            FactoryMachine from = copies.get(c.fromMachineId());
            FactoryMachine to = copies.get(c.toMachineId());
            if (from != null && to != null) {
                connections.add(new Connection(from.getId(), to.getId(), c.resource(), c.amountPerMinute()));
            }
        }
        return copies;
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
        FactoryMachine from = getMachine(fromMachineId);
        FactoryMachine to = getMachine(toMachineId);
        float amount = getSuggestedAmount(fromMachineId, toMachineId, resource, settings);
        if (amount <= EPSILON) {
            if (missing(to, resource, settings, null) <= EPSILON) {
                throw new IllegalArgumentException(name(to) + " already gets all the " + resource.getDisplayName() + " it needs");
            }
            // everything already goes to other machines: the output is shared, the new belt gets an equal part
            // (at most what the target needs) and the other belts of this output get smaller
            List<Connection> siblings = outgoing(fromMachineId, resource);
            float produced = from.getOutputsPerMinute(settings).getOrDefault(resource, 0f);
            amount = Math.min(produced / (siblings.size() + 1), missing(to, resource, settings, null));
            if (amount <= EPSILON) {
                throw new IllegalArgumentException(name(from) + " does not produce any " + resource.getDisplayName());
            }
            float sent = getOutgoing(fromMachineId, resource);
            float factor = Math.max(0f, sent - amount) / sent;
            for (Connection sibling : siblings) {
                setConnectionAmount(sibling, Math.max(0.01f, sibling.amountPerMinute() * factor));
            }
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

    // machine at one end of a connection, null for the factory port
    private FactoryMachine end(int id) {
        return id == PORT ? null : getMachine(id);
    }

    // what a machine can still send of a resource (without the given connection), open machines / port: unlimited
    private float left(FactoryMachine machine, Resource resource, GameSettings settings, Connection without) {
        if (machine == null || machine.isOpen()) {
            return Float.MAX_VALUE;
        }
        float sent = getOutgoing(machine.getId(), resource) - (without == null ? 0f : without.amountPerMinute());
        return machine.getOutputsPerMinute(settings).getOrDefault(resource, 0f) - sent;
    }

    // what a machine still needs of a resource (without the given connection), sink / open machines: unlimited
    private float missing(FactoryMachine machine, Resource resource, GameSettings settings, Connection without) {
        if (machine == null || machine.isOpen() || machine.isAcceptingAnyItem()) {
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
        // logistics mode: the connections are derived from the flow (an open machine has none), the belts at its
        // connectors count too
        if (logistics != null) {
            result.addAll(de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.beltResources(this, machineId, outgoing));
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
            float max = Math.min(left(end(c.fromMachineId()), c.resource(), settings, c),
                    missing(end(c.toMachineId()), c.resource(), settings, c));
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
    // exactly what comes in (e.g. 250 ore -> 9 smelters at 92.5926 %), like in the game (4 decimals in percent).
    public int balance(int machineId, GameSettings settings, boolean fitClock) {
        return balance(machineId, settings, fitClock, null);
    }

    // preferred: a connected machine to balance from (the one the user clicked before), null = automatic
    public int balance(int machineId, GameSettings settings, boolean fitClock, Integer preferred) {
        FactoryMachine machine = getMachine(machineId);
        float ratio = balanceSource(machineId, settings, preferred).ratio();
        if (fitClock) {
            // the clock is chosen freely up to 100 %; only an overclock the user set (> 100 %) is kept as the upper limit
            // (else an earlier fit, e.g. 83 %, would be the limit and give more machines than needed)
            float limit = Math.max(1f, machine.getClockSpeed());
            ratio = ratio * machine.getClockSpeed() / limit;
            machine.setClockSpeed(limit);
        }
        int quantity = Math.max(1, (int) Math.ceil(ratio - 0.001f));
        if (fitClock) {
            double clock = machine.getClockSpeed() * ratio / quantity;
            // 4 decimals in percent like the game (0.0001 %), rounded normally: a tiny bit more or less than needed is
            // far below what the ui shows and inside the tolerance
            clock = Math.round(clock * 1_000_000) / 1_000_000d;
            machine.setClockSpeed((float) Math.max(FactoryMachine.MIN_CLOCK_SPEED, Math.min(FactoryMachine.MAX_CLOCK_SPEED, clock)));
        }
        machine.setQuantity(quantity);
        // connections grow / shrink to the new amounts
        for (Connection c : List.copyOf(connections)) {
            if (c.fromMachineId() != machineId && c.toMachineId() != machineId) {
                continue;
            }
            float max = Math.min(left(end(c.fromMachineId()), c.resource(), settings, c),
                    missing(end(c.toMachineId()), c.resource(), settings, c));
            if (max <= EPSILON) {
                connections.remove(c);
            } else if (max < Float.MAX_VALUE / 2) {
                setConnectionAmount(c, max);
            }
        }
        return quantity;
    }

    // What Auto balance follows: the side (inputs / outputs), the one resource that decides and the machines on the
    // other end of it (PORT for a port belt), ratio = machines needed with the current clock / somersloops.
    public record BalanceSource(boolean outputs, Resource resource, List<Integer> machineIds, float ratio) {
    }

    // Inputs: the scarcest resource decides. Outputs: every consumer gets what it needs (a bit too much of a second
    // output is left over). Connected on both sides: a preferred connected machine decides (its resources only),
    // else the side whose machine was changed last (same / ports only: the inputs). Throws with a user message.
    public BalanceSource balanceSource(int machineId, GameSettings settings, Integer preferred) {
        FactoryMachine machine = getMachine(machineId);
        if (machine.isOpen()) {
            throw new IllegalArgumentException("Pick a recipe first");
        }
        List<Connection> incoming = connections.stream().filter(c -> c.toMachineId() == machineId).toList();
        List<Connection> outgoing = connections.stream().filter(c -> c.fromMachineId() == machineId).toList();
        if (incoming.isEmpty() && outgoing.isEmpty()) {
            throw new IllegalArgumentException("Connect the machine first, it is balanced against its connections");
        }
        boolean hasInputs = !incoming.isEmpty() && !machine.isAcceptingAnyItem();
        Map<Resource, Float> byInputs = !hasInputs ? Map.of() : ratios(machine.getInputsPerMinute(settings), machine.getQuantity(), incoming,
                c -> c.fromMachineId() == PORT ? c.amountPerMinute() : left(end(c.fromMachineId()), c.resource(), settings, c));
        Map<Resource, Float> byOutputs = ratios(machine.getOutputsPerMinute(settings), machine.getQuantity(), outgoing,
                c -> c.toMachineId() == PORT ? c.amountPerMinute() : missing(end(c.toMachineId()), c.resource(), settings, c));
        Boolean useOutputs = null;
        java.util.Set<Resource> candidates = null;
        if (preferred != null && preferred != PORT) {
            java.util.Set<Resource> fromIt = resourcesOf(incoming, c -> c.fromMachineId() == preferred, byInputs);
            java.util.Set<Resource> toIt = resourcesOf(outgoing, c -> c.toMachineId() == preferred, byOutputs);
            if (!fromIt.isEmpty()) {
                useOutputs = false;
                candidates = fromIt;
            } else if (!toIt.isEmpty()) {
                useOutputs = true;
                candidates = toIt;
            }
        }
        if (useOutputs == null) {
            useOutputs = byInputs.isEmpty()
                    || (!byOutputs.isEmpty() && lastChanged(outgoing, false) > lastChanged(incoming, true));
            candidates = (useOutputs ? byOutputs : byInputs).keySet();
        }
        Map<Resource, Float> ratios = useOutputs ? byOutputs : byInputs;
        Resource decides = null;
        for (Resource r : candidates) {
            if (decides == null || (useOutputs ? ratios.get(r) > ratios.get(decides) : ratios.get(r) < ratios.get(decides))) {
                decides = r;
            }
        }
        if (decides == null) {
            throw new IllegalArgumentException("Nothing to balance against, the connected machines have no recipe yet");
        }
        Resource resource = decides;
        boolean outputs = useOutputs;
        List<Integer> ends = (outputs ? outgoing : incoming).stream().filter(c -> c.resource() == resource)
                .map(c -> outputs ? c.toMachineId() : c.fromMachineId()).distinct().toList();
        return new BalanceSource(outputs, resource, ends, ratios.get(resource));
    }

    private static java.util.Set<Resource> resourcesOf(List<Connection> connected, java.util.function.Predicate<Connection> filter,
                                                       Map<Resource, Float> limited) {
        java.util.Set<Resource> result = java.util.EnumSet.noneOf(Resource.class);
        connected.stream().filter(filter).map(Connection::resource).filter(limited::containsKey).forEach(result::add);
        return result;
    }

    // when the machines on the other end of these connections were changed last (ports count as never)
    private long lastChanged(List<Connection> connected, boolean incoming) {
        return connected.stream()
                .mapToInt(c -> incoming ? c.fromMachineId() : c.toMachineId())
                .filter(id -> id != PORT)
                .mapToLong(id -> getMachine(id).getChanged())
                .max().orElse(0);
    }

    // machines needed per connected resource (available / per machine), without resources whose connected ends are
    // all unlimited (open machine / sink)
    private Map<Resource, Float> ratios(Map<Resource, Float> perMinute, int quantity, List<Connection> connected,
                                        java.util.function.ToDoubleFunction<Connection> available) {
        Map<Resource, Double> sums = new java.util.EnumMap<>(Resource.class);
        for (Connection c : connected) {
            sums.merge(c.resource(), available.applyAsDouble(c), Double::sum);
        }
        Map<Resource, Float> result = new java.util.EnumMap<>(Resource.class);
        for (Map.Entry<Resource, Double> e : sums.entrySet()) {
            float perMachine = perMinute.getOrDefault(e.getKey(), 0f) / quantity;
            if (perMachine <= EPSILON || e.getValue() >= Float.MAX_VALUE / 2) {
                continue;
            }
            result.put(e.getKey(), (float) (e.getValue() / perMachine));
        }
        return result;
    }

    // ---------- Factory ports ----------

    // Connects everything that machines still miss to the input port and everything that is left to the output port
    // (once, when the user asks for it). Returns how many port belts were added / grew.
    public int connectPorts(GameSettings settings) {
        return portWork(settings, true);
    }

    // true when connectPorts would add / grow at least one port belt (the "Connect to ports" button is shown then)
    public boolean canConnectPorts(GameSettings settings) {
        return portWork(settings, false) > 0;
    }

    private int portWork(GameSettings settings, boolean apply) {
        int changed = 0;
        for (FactoryMachine machine : machines) {
            if (machine.isOpen()) {
                continue;
            }
            if (!machine.isAcceptingAnyItem()) {
                for (Map.Entry<Resource, Float> in : machine.getInputsPerMinute(settings).entrySet()) {
                    float missing = in.getValue() - getIncoming(machine.getId(), in.getKey());
                    if (missing > tolerance(in.getValue())) {
                        if (!apply) {
                            return 1;
                        }
                        addToPort(PORT, machine.getId(), in.getKey(), missing);
                        changed++;
                    }
                }
            }
            for (Map.Entry<Resource, Float> out : machine.getOutputsPerMinute(settings).entrySet()) {
                float left = out.getValue() - getOutgoing(machine.getId(), out.getKey());
                if (left > tolerance(out.getValue())) {
                    if (!apply) {
                        return 1;
                    }
                    addToPort(machine.getId(), PORT, out.getKey(), left);
                    changed++;
                }
            }
        }
        return changed;
    }

    // Removes every belt to / from the factory ports. Returns how many were removed.
    public int removePorts() {
        int before = connections.size();
        connections.removeIf(c -> c.fromMachineId() == PORT || c.toMachineId() == PORT);
        return before - connections.size();
    }

    public boolean hasPorts() {
        return connections.stream().anyMatch(c -> c.fromMachineId() == PORT || c.toMachineId() == PORT);
    }

    private void addToPort(int from, int to, Resource resource, float amount) {
        Connection existing = findConnection(from, to, resource);
        if (existing != null) {
            setConnectionAmount(existing, existing.amountPerMinute() + amount);
        } else {
            connections.add(new Connection(from, to, resource, amount));
        }
    }

    // what goes into the factory through its input port, per resource
    @JsonIgnore // computed from the port belts, not stored
    public Map<Resource, Float> getPortInputs() {
        return portSums(true);
    }

    // what leaves the factory through its output port, per resource
    @JsonIgnore // computed from the port belts, not stored
    public Map<Resource, Float> getPortOutputs() {
        return portSums(false);
    }

    private Map<Resource, Float> portSums(boolean in) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        for (Connection c : connections) {
            if ((in ? c.fromMachineId() : c.toMachineId()) == PORT) {
                result.merge(c.resource(), c.amountPerMinute(), Float::sum);
            }
        }
        return result;
    }

    public Connection findConnection(int fromMachineId, int toMachineId, Resource resource) {
        return connections.stream()
                .filter(c -> c.fromMachineId() == fromMachineId && c.toMachineId() == toMachineId && c.resource() == resource)
                .findFirst()
                .orElse(null);
    }

    // Amount typed in by the user: the other belts of the same output share what is left (e.g. 240 produced, this one
    // 100 -> the other one 140), each at most what its target needs. More than produced is allowed, then the other
    // belts stay as they are and the source shows a problem. Returns the new connection.
    public Connection changeConnectionAmount(Connection connection, float amountPerMinute, GameSettings settings) {
        Connection changed = setConnectionAmount(connection, amountPerMinute);
        FactoryMachine from = end(changed.fromMachineId());
        if (from == null || from.isOpen()) {
            return changed;
        }
        List<Connection> siblings = outgoing(changed.fromMachineId(), changed.resource()).stream()
                .filter(c -> !c.equals(changed)).toList();
        float rest = from.getOutputsPerMinute(settings).getOrDefault(changed.resource(), 0f) - amountPerMinute;
        if (siblings.isEmpty() || rest <= EPSILON) {
            return changed;
        }
        // the rest is shared in proportion to what the other belts had, each at most what its target needs
        float before = (float) siblings.stream().mapToDouble(Connection::amountPerMinute).sum();
        for (Connection sibling : siblings) {
            float share = before > EPSILON ? rest * sibling.amountPerMinute() / before : rest / siblings.size();
            float max = missing(end(sibling.toMachineId()), sibling.resource(), settings, sibling);
            setConnectionAmount(sibling, Math.max(0.01f, Math.min(share, max)));
        }
        return changed;
    }

    private List<Connection> outgoing(int machineId, Resource resource) {
        return connections.stream().filter(c -> c.fromMachineId() == machineId && c.resource() == resource).toList();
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

    // Top to bottom (user 2026-12-04: miner copper -> smelter, then the miner could not be changed any more): after the
    // recipe / resource of a machine changed, a belt that carried something it no longer makes takes the new product
    // instead (when exactly one product of the same kind fits) and the machine on the other end follows: its recipe is
    // picked again from its belts (exactly one fits -> set, several -> it stays open). That goes on downwards. A target
    // for which no recipe would fit keeps its recipe, the old belt is then removed by removeInvalidConnections.
    // Returns the ids of the machines whose recipe was changed / cleared (simple mode only, logistics derives its
    // connections from the belts).
    public Set<Integer> follow(int machineId, GameSettings settings) {
        Set<Integer> changed = new java.util.LinkedHashSet<>();
        if (logistics != null) {
            return changed;
        }
        java.util.Deque<Integer> queue = new java.util.ArrayDeque<>(List.of(machineId));
        Set<Integer> visited = new java.util.HashSet<>();
        while (!queue.isEmpty()) {
            int id = queue.poll();
            FactoryMachine source = findMachine(id);
            if (!visited.add(id) || source == null || source.isOpen()) {
                continue;
            }
            Set<Resource> made = source.getOutputsPerMinute(settings).keySet();
            for (Connection c : List.copyOf(connections)) {
                if (c.fromMachineId() != id || made.contains(c.resource()) || !connections.contains(c)) {
                    continue;
                }
                List<Resource> candidates = made.stream()
                        .filter(r -> r.isFluid() == c.resource().isFluid())
                        .filter(r -> connections.stream().noneMatch(o -> o.fromMachineId() == id
                                && o.toMachineId() == c.toMachineId() && o.resource() == r))
                        .toList();
                if (candidates.size() != 1) {
                    continue;
                }
                Resource now = candidates.getFirst();
                Connection retyped = new Connection(id, c.toMachineId(), now, c.amountPerMinute());
                FactoryMachine target = c.toMachineId() == PORT ? null : findMachine(c.toMachineId());
                if (c.toMachineId() != PORT && target == null) {
                    continue;
                }
                connections.set(connections.indexOf(c), retyped);
                if (target == null || target.isOpen() || target.consumes(now)) {
                    continue;
                }
                // the target follows when some recipe takes everything that comes in now (its belts further down are
                // not asked: they follow in the next round or are removed)
                Set<Resource> in = connectedResources(target.getId(), false);
                List<MachineRecipe> byInputs = !target.getMachine().hasRecipes() ? List.of()
                        : target.getMachine().getRecipes().stream()
                        .filter(r -> settings == null || settings.isAllowed(r))
                        .filter(r -> resources(r.getRecipe().inputs()).containsAll(in))
                        .toList();
                if (byInputs.isEmpty()) {
                    connections.set(connections.indexOf(retyped), c);
                    continue;
                }
                MachineRecipe before = target.getRecipe();
                target.setRecipe(null);
                List<MachineRecipe> full = getMatchingRecipes(target.getId(), settings);
                // exactly one also makes what goes out -> that one; else exactly one by the inputs; else it stays open
                target.setRecipe(full.size() == 1 ? full.getFirst()
                        : full.isEmpty() && byInputs.size() == 1 ? byInputs.getFirst() : null);
                if (target.getRecipe() != before) {
                    changed.add(target.getId());
                }
                queue.add(target.getId());
            }
        }
        return changed;
    }

    // Removes connections whose resource is no longer produced / needed (e.g. after a recipe change), returns how many
    public int removeInvalidConnections() {
        int before = connections.size();
        connections.removeIf(c -> {
            // a port end is always fine, the machine end must still make / need the resource
            boolean fromOk = c.fromMachineId() == PORT || (findMachine(c.fromMachineId()) != null
                    && canSupply(findMachine(c.fromMachineId()), c.resource(), null));
            boolean toOk = c.toMachineId() == PORT || (findMachine(c.toMachineId()) != null
                    && canAccept(findMachine(c.toMachineId()), c.resource(), null));
            return !fromOk || !toOk;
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
                if (left > tolerance(amount)) {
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
                if (missing > tolerance(amount)) {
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
            if (connection.toMachineId() != PORT && getMachine(connection.toMachineId()).isAcceptingAnyItem()) {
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
                if (outgoing > produced + tolerance(produced)) {
                    problems.add(name(machine) + " sends " + format(outgoing) + " " + resource.getDisplayName()
                            + "/min but only produces " + format(produced));
                }
            });
            if (!machine.isAcceptingAnyItem()) {
                machine.getInputsPerMinute(settings).forEach((resource, needed) -> {
                    float incoming = getIncoming(machine.getId(), resource);
                    if (incoming > needed + tolerance(needed)) {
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
