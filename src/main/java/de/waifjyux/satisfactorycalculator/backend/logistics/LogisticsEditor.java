package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Changes in the logistics mode: belts between connectors (one belt per connector, factory ports take any number),
 * parts, tiers. A belt carries one resource: a part takes the resource of the belts at it, mixing is refused.
 */
public final class LogisticsEditor {

    private LogisticsEditor() {
    }

    // ---------- Resources of belts / parts ----------

    // what flows on every belt and through every part (null = not known yet), conflicts = belts that would mix
    public record Resolved(Map<Integer, Resource> belts, Map<Integer, Resource> parts, Set<Integer> conflicts) {
    }

    // All belts that meet at a part carry the same resource (a part never mixes): union find over the belts, the parts
    // join them. A group takes the resource of its oldest belt that has one (machine connector / port), every belt of
    // the group with another one is a conflict. Linear in the number of belts.
    public static Resolved resolve(List<Belt> belts) {
        int n = belts.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        Map<Integer, Integer> partBelt = new HashMap<>();  // part id -> first belt at it
        for (int i = 0; i < n; i++) {
            for (End end : List.of(belts.get(i).from(), belts.get(i).to())) {
                if (end.kind() == End.Kind.PART) {
                    Integer other = partBelt.putIfAbsent(end.id(), i);
                    if (other != null) {
                        union(parent, other, i);
                    }
                }
            }
        }
        Map<Integer, Resource> groupRes = new HashMap<>();
        Set<Integer> conflicts = new HashSet<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            Resource from = fixed(b.from());
            Resource to = fixed(b.to());
            if (from != null && to != null && from != to) {
                conflicts.add(b.id());
                continue;
            }
            Resource r = from != null ? from : to;
            if (r == null) {
                continue;
            }
            Resource group = groupRes.putIfAbsent(find(parent, i), r);
            if (group != null && group != r) {
                conflicts.add(b.id());
            }
        }
        Map<Integer, Resource> beltRes = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Belt b = belts.get(i);
            Resource from = fixed(b.from());
            Resource to = fixed(b.to());
            Resource own = from != null ? from : to;
            Resource r = own != null ? own : groupRes.get(find(parent, i));
            if (r != null) {
                beltRes.put(b.id(), r);
            }
        }
        Map<Integer, Resource> partRes = new HashMap<>();
        partBelt.forEach((part, i) -> {
            Resource r = groupRes.get(find(parent, i));
            if (r != null) {
                partRes.put(part, r);
            }
        });
        return new Resolved(beltRes, partRes, conflicts);
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static void union(int[] parent, int a, int b) {
        int ra = find(parent, a);
        int rb = find(parent, b);
        if (ra != rb) {
            // the older belt (smaller index) stays the root
            if (ra < rb) {
                parent[rb] = ra;
            } else {
                parent[ra] = rb;
            }
        }
    }

    // the resource a machine connector / port stands for (null for parts and the AWESOME Sink)
    private static Resource fixed(End end) {
        return end.kind() == End.Kind.PART ? null : LogisticsGrid.resource(end.handle());
    }

    // ---------- Belts ----------

    // null if the belt is possible, otherwise a message for the user
    public static String check(Factory factory, End from, End to, GameSettings settings) {
        Logistics lx = factory.getLogistics();
        if (lx == null) {
            return "Switch the factory to the logistics mode first";
        }
        String problem = checkEnd(factory, from, true, settings);
        if (problem == null) {
            problem = checkEnd(factory, to, false, settings);
        }
        if (problem != null) {
            return problem;
        }
        if (from.kind() == End.Kind.PORT && to.kind() == End.Kind.PORT) {
            return "A belt from the input port straight to the output port does nothing";
        }
        if (from.kind() == to.kind() && from.id() == to.id() && from.instance() == to.instance() && from.kind() != End.Kind.PORT) {
            return "A belt can not go back into the same " + (from.kind() == End.Kind.PART ? "part" : "machine");
        }
        for (Belt b : lx.getBelts()) {
            if (from.kind() != End.Kind.PORT && b.from().sameHandle(from)) {
                return "Only one belt per connector, put a splitter behind it to send it to several places";
            }
            if (to.kind() != End.Kind.PORT && b.to().sameHandle(to)) {
                return "Only one belt per connector, put a merger in front of it to bring several belts together";
            }
            if (from.kind() == End.Kind.PORT && to.kind() != End.Kind.PORT && b.from().sameHandle(from) && b.to().sameHandle(to)) {
                return "This is already connected";
            }
        }
        List<Belt> with = new ArrayList<>(lx.getBelts());
        Belt tentative = new Belt(-1, from, to, Transport.BELT_MK1);
        with.add(tentative);
        Resolved resolved = resolve(with);
        Set<Integer> mixedBefore = resolve(lx.getBelts()).conflicts();
        if (!mixedBefore.containsAll(resolved.conflicts())) {
            Resource a = resolved.belts().get(-1);
            return "A belt carries one item only" + (a != null ? " (this one carries " + a.getDisplayName() + ")" : "")
                    + ", mixing is not supported";
        }
        Resource r = resolved.belts().get(-1);
        // splitters / mergers (and the AWESOME Sink) can be wired before anything with a resource is connected: the
        // line gets its resource from the first machine / port belt; items and fluids still do not mix
        if (r == null) {
            Boolean fluid = null;
            for (End end : List.of(from, to)) {
                if (end.kind() == End.Kind.PART) {
                    boolean f = lx.findPart(end.id()).getType().isFluid();
                    if (fluid != null && fluid != f) {
                        return "A Pipeline Junction is for fluids, splitters / mergers for items";
                    }
                    fluid = f;
                } else if (end.kind() == End.Kind.MACHINE && factory.getMachine(end.id()).isAcceptingAnyItem()) {
                    if (Boolean.TRUE.equals(fluid)) {
                        return "The AWESOME Sink only takes items";
                    }
                    fluid = false;
                } else {
                    return "Connect the other side first, so it is clear what it carries";
                }
            }
            return null;
        }
        for (End end : List.of(from, to)) {
            if (end.kind() == End.Kind.PART) {
                PartType type = lx.findPart(end.id()).getType();
                if (type.isFluid() != r.isFluid()) {
                    return r.isFluid() ? r.getDisplayName() + " needs a Pipeline Junction, not a " + type.getDisplayName()
                            : r.getDisplayName() + " needs a splitter / merger, a Pipeline Junction is for fluids";
                }
            }
            if (end.kind() == End.Kind.MACHINE && factory.getMachine(end.id()).isAcceptingAnyItem() && r.isFluid()) {
                return "The AWESOME Sink only takes items";
            }
        }
        return null;
    }

    private static String checkEnd(Factory factory, End end, boolean source, GameSettings settings) {
        Logistics lx = factory.getLogistics();
        switch (end.kind()) {
            case MACHINE -> {
                FactoryMachine m = factory.getMachines().stream().filter(x -> x.getId() == end.id()).findFirst().orElse(null);
                if (m == null) {
                    return "Machine does not exist";
                }
                if (end.instance() < 0 || end.instance() >= m.getQuantity()) {
                    return "Machine does not exist";
                }
                if (LogisticsGrid.open(m) && End.ANY.equals(end.handle())) {
                    return "Connect the other side first, so it is clear what goes in / out here";
                }
                if (!LogisticsGrid.accepts(factory, m, end.handle(), source, settings)) {
                    Resource r = LogisticsGrid.resource(end.handle());
                    if (LogisticsGrid.open(m) && r != null) {
                        return m.getMachine().getMachine().getName() + (source ? " has no recipe that makes " : " has no recipe that uses ")
                                + r.getDisplayName() + (source ? "" : " together with what is already connected");
                    }
                    return source ? "This is not an output of the machine" : "This is not an input of the machine";
                }
            }
            case PART -> {
                Part part = lx.findPart(end.id());
                if (part == null) {
                    return "Part does not exist";
                }
                List<String> sides = source ? part.getType().getOutputs() : part.getType().getInputs();
                if (!sides.contains(end.handle())) {
                    return source ? "This side of the " + part.getType().getDisplayName() + " is an input"
                            : "This side of the " + part.getType().getDisplayName() + " is an output";
                }
            }
            case PORT -> {
                if (LogisticsGrid.resource(end.handle()) == null) {
                    return "Unknown resource";
                }
            }
        }
        return null;
    }

    // adds the belt (throws with a user message if not possible); tier = the smallest that carries what would flow
    public static Belt connect(Factory factory, End from, End to, GameSettings settings) {
        String problem = check(factory, from, to, settings);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        Logistics lx = factory.getLogistics();
        Map<Integer, Resource> before = resolve(lx.getBelts()).belts();
        Resource r = resolve(withBelt(lx.getBelts(), new Belt(-1, from, to, Transport.BELT_MK1))).belts().get(-1);
        if (r == null) {
            // nothing known yet (parts only): smallest belt / pipe, sized when the line gets its resource
            boolean fluid = List.of(from, to).stream().anyMatch(e -> e.kind() == End.Kind.PART
                    && lx.findPart(e.id()).getType().isFluid());
            Belt belt = new Belt(lx.newId(), from, to, fluid ? Transport.PIPE_MK1 : Transport.BELT_MK1);
            lx.getBelts().add(belt);
            return belt;
        }
        List<Transport> tiers = lx.tiers(r);
        Belt belt = new Belt(lx.newId(), from, to, tiers.getLast());
        lx.getBelts().add(belt);
        // belts that were wired between parts before and now get their resource: sized together with this one
        Map<Integer, Resource> now = resolve(lx.getBelts()).belts();
        List<Integer> fresh = new ArrayList<>();
        for (Belt b : List.copyOf(lx.getBelts())) {
            if (b.id() != belt.id() && before.get(b.id()) == null && now.get(b.id()) != null
                    && b.tier().isFluid() == now.get(b.id()).isFluid()) {
                fresh.add(b.id());
                replace(lx, b.withTier(lx.tiers(now.get(b.id())).getLast()));
            }
        }
        // a machine without recipe gets it once only one fits its belts (like connecting in the simple mode)
        for (End end : List.of(from, to)) {
            if (end.kind() == End.Kind.MACHINE && factory.getMachine(end.id()).isOpen()) {
                factory.autoChoose(end.id(), settings);
            }
        }
        // what flows with the biggest tier -> smallest tier that is enough
        LogisticsSimulation.Result result = LogisticsSimulation.run(factory, settings);
        float flow = result.belts().get(belt.id()).flow();
        Transport tier = smallestTier(lx, r, flow);
        belt = belt.withTier(tier);
        replace(lx, belt);
        for (int id : fresh) {
            Belt b = lx.findBelt(id);
            replace(lx, b.withTier(smallestTier(lx, now.get(id), result.belts().get(id).flow())));
        }
        return belt;
    }

    private static List<Belt> withBelt(List<Belt> belts, Belt belt) {
        List<Belt> list = new ArrayList<>(belts);
        list.add(belt);
        return list;
    }

    // smallest tier that carries the amount (the biggest when none is enough)
    public static Transport smallestTier(Resource resource, float amount) {
        return smallestTier(null, resource, amount);
    }

    // only up to the highest tier of the factory (lx.maxBelt / maxPipe)
    public static Transport smallestTier(Logistics lx, Resource resource, float amount) {
        List<Transport> tiers = lx == null ? Transport.forResource(resource) : lx.tiers(resource);
        return tiers.stream().filter(t -> t.getPerMinute() >= amount - 0.01f).findFirst().orElse(tiers.getLast());
    }

    public static void setTier(Factory factory, int beltId, Transport tier) {
        Logistics lx = factory.getLogistics();
        Belt belt = lx.findBelt(beltId);
        if (belt == null) {
            throw new IllegalArgumentException("Belt does not exist");
        }
        Resource r = resolve(lx.getBelts()).belts().get(beltId);
        if (r != null && r.isFluid() != tier.isFluid()) {
            throw new IllegalArgumentException(r.isFluid() ? "Fluids need a pipe" : "Items need a belt");
        }
        replace(lx, belt.withTier(tier));
    }

    private static void replace(Logistics lx, Belt belt) {
        for (int i = 0; i < lx.getBelts().size(); i++) {
            if (lx.getBelts().get(i).id() == belt.id()) {
                lx.getBelts().set(i, belt);
                return;
            }
        }
    }

    public static void removeBelt(Factory factory, int beltId) {
        factory.getLogistics().getBelts().removeIf(b -> b.id() == beltId);
    }

    // ---------- Parts ----------

    public static Part addPart(Factory factory, PartType type, double x, double y) {
        Logistics lx = factory.getLogistics();
        Part part = new Part(lx.newId(), type, x, y);
        lx.getParts().add(part);
        return part;
    }

    public static void removePart(Factory factory, int partId) {
        Logistics lx = factory.getLogistics();
        lx.getParts().removeIf(p -> p.getId() == partId);
        lx.getBelts().removeIf(b -> isPart(b.from(), partId) || isPart(b.to(), partId));
    }

    private static boolean isPart(End end, int partId) {
        return end.kind() == End.Kind.PART && end.id() == partId;
    }

    // ---------- Clean up ----------

    // belts whose connector is gone (machine removed, fewer machines, other recipe, part removed) or that mix
    // resources (after a recipe change), and belts of the wrong kind (pipe for items). Returns how many were removed
    public static int removeInvalid(Factory factory, GameSettings settings) {
        Logistics lx = factory.getLogistics();
        int before = lx.getBelts().size();
        // what exists: machines with their connectors, parts
        Map<Integer, FactoryMachine> machines = new HashMap<>();
        Map<Integer, List<String>> ins = new HashMap<>();
        Map<Integer, List<String>> outs = new HashMap<>();
        for (FactoryMachine m : factory.getMachines()) {
            machines.put(m.getId(), m);
            ins.put(m.getId(), LogisticsGrid.inputs(m, settings));
            outs.put(m.getId(), LogisticsGrid.outputs(m, settings));
            if (LogisticsGrid.open(m)) {
                // no recipe yet: the belts at it stay (they decide which recipes fit)
                ins.put(m.getId(), LogisticsGrid.beltResources(factory, m.getId(), false).stream().map(Enum::name).toList());
                outs.put(m.getId(), LogisticsGrid.beltResources(factory, m.getId(), true).stream().map(Enum::name).toList());
            }
        }
        Map<Integer, Part> parts = new HashMap<>();
        lx.getParts().forEach(p -> parts.put(p.getId(), p));
        java.util.function.BiPredicate<End, Boolean> valid = (end, source) -> switch (end.kind()) {
            case MACHINE -> {
                FactoryMachine m = machines.get(end.id());
                yield m != null && end.instance() >= 0 && end.instance() < m.getQuantity()
                        && (source ? outs : ins).get(end.id()).contains(end.handle());
            }
            case PART -> {
                Part part = parts.get(end.id());
                yield part != null && (source ? part.getType().getOutputs() : part.getType().getInputs()).contains(end.handle());
            }
            case PORT -> LogisticsGrid.resource(end.handle()) != null;
        };
        lx.getBelts().removeIf(b -> b.tier() == null || !valid.test(b.from(), true) || !valid.test(b.to(), false));
        // mixing (e.g. after a recipe change): the belts that do not fit their group go
        Resolved mixed = resolve(lx.getBelts());
        if (!mixed.conflicts().isEmpty()) {
            lx.getBelts().removeIf(b -> mixed.conflicts().contains(b.id()));
        }
        Resolved resolved = resolve(lx.getBelts());
        lx.getBelts().removeIf(b -> {
            Resource r = resolved.belts().get(b.id());
            if (r == null) {
                return false;
            }
            if (b.tier().isFluid() != r.isFluid()) {
                return true;
            }
            for (End end : List.of(b.from(), b.to())) {
                if (end.kind() == End.Kind.PART && parts.get(end.id()).getType().isFluid() != r.isFluid()) {
                    return true;
                }
                if (end.kind() == End.Kind.MACHINE && r.isFluid() && machines.get(end.id()).isAcceptingAnyItem()) {
                    return true;
                }
            }
            return false;
        });
        return before - lx.getBelts().size();
    }

}
