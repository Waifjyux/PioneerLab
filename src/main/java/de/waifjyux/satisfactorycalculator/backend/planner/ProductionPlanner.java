package de.waifjyux.satisfactorycalculator.backend.planner;

import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plans a production chain backwards from a target ("40 Modular Frames / min"): one step per item with the chosen
 * source (recipe or extractor), total amount, number of machines and clock speed. Simple tree expansion, no
 * optimisation: every item has exactly one source, byproducts are not used again (they are listed as leftovers).
 */
public final class ProductionPlanner {

    private static final float EPSILON = 0.001f;

    private ProductionPlanner() {
    }

    // ---------- Request / result ----------

    /**
     * @param sources  chosen source per item (missing = default: extractor for raw resources, else the base recipe)
     * @param asInput  items that are not built but come into the factory from outside (with everything above them)
     * @param miner    miner tier for solid resources (MINER_MK1/2/3)
     * @param quality  node quality for miners / oil extractors
     * @param existing what machines already in the factory have left per item (used first)
     * @param process  left over item -> recipe / generator fuel that uses it up in this factory
     * @param sink     left over items that go into an AWESOME Sink (fluids can not be sunk, they go out)
     * @param reuse    left over items that are used in the chain itself (e.g. the water of Aluminum Scrap for the
     *                 Alumina Solution): less of them is made / brought in
     * @param power    power target instead of an item (then target is null): generators burning one fuel
     */
    public record Request(Resource target, float amountPerMinute, GameSettings settings, Map<Resource, Source> sources,
                          Set<Resource> asInput, Machines miner, ResourceQuality quality, boolean exactClock,
                          Map<Resource, Float> existing, Map<Resource, Source> process, Set<Resource> sink,
                          Set<Resource> reuse, Power power) {

        public Request(Resource target, float amountPerMinute, GameSettings settings, Map<Resource, Source> sources,
                       Set<Resource> asInput, Machines miner, ResourceQuality quality, boolean exactClock,
                       Map<Resource, Float> existing, Map<Resource, Source> process, Set<Resource> sink,
                       Set<Resource> reuse) {
            this(target, amountPerMinute, settings, sources, asInput, miner, quality, exactClock, existing, process,
                    sink, reuse, null);
        }

        // a copy with other reused items
        Request withReuse(Set<Resource> other) {
            return new Request(target, amountPerMinute, settings, sources, asInput, miner, quality, exactClock,
                    existing, process, sink, other, power);
        }

        // everything left over goes out of the factory (output port)
        public Request(Resource target, float amountPerMinute, GameSettings settings, Map<Resource, Source> sources,
                       Set<Resource> asInput, Machines miner, ResourceQuality quality, boolean exactClock,
                       Map<Resource, Float> existing) {
            this(target, amountPerMinute, settings, sources, asInput, miner, quality, exactClock, existing, Map.of(),
                    Set.of(), Set.of());
        }
    }

    /**
     * "I need 300 MW": generators of one kind burning one fuel ({@code source} = generator + its fuel recipe). The
     * generators make the megawatts gross, what the fuel chain itself uses is not added.
     */
    public record Power(Source source, float megawatts) {

        public Resource fuel() {
            return source.recipe().getRecipe().inputs().getFirst().resource();
        }

        // MW of one generator at 100 %
        public int perGenerator() {
            return source.machine().as(MachinePowerConsumption.class).getPowerConsumption();
        }
    }

    /**
     * Every fuel that can be burnt for a power target: Coal, Fuel, Biomass and Nuclear generators (not the Alien
     * Power Augmenter, it is no generator of its own; Geothermal needs no fuel).
     */
    public static List<Source> powerOptions() {
        List<Source> result = new ArrayList<>();
        for (Machines machine : List.of(Machines.COAL_GENERATOR, Machines.FUEL_GENERATOR, Machines.BIOMASS_BURNER,
                Machines.NUCLEAR_POWER_PLANT)) {
            machine.getRecipes().forEach(r -> result.add(new Source(machine, r)));
        }
        return result;
    }

    /**
     * Where an item comes from: a recipe of a machine or an extractor (recipe null).
     */
    public record Source(Machines machine, MachineRecipe recipe) {

        public boolean isExtractor() {
            return recipe == null;
        }

        public String name() {
            if (recipe == null) {
                return machine.getMachine().getName();
            }
            return recipe.getRecipe().name() + (recipe.getRecipe().isAltRecipe() ? " (Alternate)" : "");
        }
    }

    /**
     * One item of the chain.
     *
     * @param amountPerMinute everything that is needed of the item
     * @param fromExisting    part that comes from machines already in the factory
     * @param fromLeftover    part that comes from left overs of the chain itself (byproducts, {@link Request#reuse()})
     * @param source          null if the item is a factory input
     * @param options         every source the item can have (allowed by the settings)
     * @param depth           row from the top: 0 = extractors / first step after the inputs
     */
    public record Step(Resource item, float amountPerMinute, float fromExisting, float fromLeftover, Source source,
                       List<Source> options,
                       int quantity, float clockSpeed, int depth, Map<Resource, Float> inputs) {

        public boolean isInput() {
            return source == null;
        }

        // what the new machines make
        public float built() {
            return amountPerMinute - fromExisting - fromLeftover;
        }
    }

    /**
     * Machines that use up a left over item (chosen by the user): fed with what is left, clock speed so that exactly
     * that is used, the other inputs are planned like the rest of the chain.
     *
     * @param uses    the left over item
     * @param inputs  everything the machines need per minute (incl. the left over item)
     * @param outputs everything they make per minute (goes on as left over)
     */
    public record Processing(Resource uses, Source source, int quantity, float clockSpeed,
                             Map<Resource, Float> inputs, Map<Resource, Float> outputs) {
    }

    /**
     * @param steps      target first, then the items it needs (consumers before producers)
     * @param inputs     what the factory needs from outside
     * @param leftovers  what is left and goes out of the factory (byproducts, surplus, made by processing)
     * @param offered    everything that came up as left over, before it was processed / sunk (the user decides here)
     * @param processing machines that use up left over items
     * @param sunk       what goes into the AWESOME Sink
     * @param reused     what of the left overs is used in the chain itself
     * @param reusable   left over items the chain needs too (can be reused)
     * @param generators the generators of a power target (null for an item target)
     */
    public record Plan(Request request, List<Step> steps, Map<Resource, Float> inputs, Map<Resource, Float> leftovers,
                       Map<Resource, Float> offered, List<Processing> processing, Map<Resource, Float> sunk,
                       Map<Resource, Float> reused, Set<Resource> reusable, Processing generators) {

        public Step step(Resource item) {
            return steps.stream().filter(s -> s.item() == item).findFirst().orElse(null);
        }
    }

    // ---------- Using left overs ----------

    /**
     * Every recipe / generator fuel the settings allow that can use up the item, normal recipes first.
     */
    public static List<Source> processOptions(Resource item, GameSettings settings) {
        List<Source> result = new ArrayList<>();
        for (Machines machine : Machines.values()) {
            for (MachineRecipe recipe : machine.getRecipes()) {
                // generators only for their fuel (not "burn water" in a Coal Generator)
                boolean fits = recipe instanceof GeneratorFuel
                        ? recipe.getRecipe().inputs().getFirst().resource() == item
                        : recipe.getRecipe().inputs().stream().anyMatch(t -> t.resource() == item);
                if (fits && settings.isAllowed(recipe)) {
                    result.add(new Source(machine, recipe));
                }
            }
        }
        result.sort(Comparator.comparing((Source s) -> s.recipe() instanceof GeneratorFuel)
                .thenComparing(s -> s.recipe().getRecipe().isAltRecipe())
                .thenComparing(Source::name));
        return result;
    }

    // inputs of a recipe x cost multiplier, generator fuel is never multiplied
    private static float inputPerMinute(MachineRecipe recipe, RecipeThroughput in, GameSettings settings) {
        return in.amountPerMinute() * (recipe instanceof GeneratorFuel ? 1f : settings.getRecipeCostMultiplier());
    }

    // ---------- Sources ----------

    // every source of an item the settings allow: extractors first, then base recipes, then alternates
    public static List<Source> options(Resource item, GameSettings settings) {
        List<Source> result = new ArrayList<>();
        Machines extractor = extractor(item, null);
        if (extractor != null) {
            result.add(new Source(extractor, null));
        }
        List<Source> recipes = new ArrayList<>();
        for (Machines machine : Machines.values()) {
            for (MachineRecipe recipe : machine.getRecipes()) {
                if (recipe instanceof GeneratorFuel || !settings.isAllowed(recipe)) {
                    continue;
                }
                if (recipe.getRecipe().outputs().stream().anyMatch(t -> t.resource() == item)) {
                    recipes.add(new Source(machine, recipe));
                }
            }
        }
        recipes.sort(Comparator.comparing((Source s) -> s.recipe().getRecipe().isAltRecipe())
                .thenComparing(s -> rank(s, item))
                .thenComparing(Source::name));
        result.addAll(recipes);
        return result;
    }

    // base recipes that are named like the item and make it as main output come first (Iron Plate -> "Iron Plate")
    private static int rank(Source source, Resource item) {
        boolean main = source.recipe().getRecipe().outputs().getFirst().resource() == item;
        boolean named = source.recipe().getRecipe().name().equalsIgnoreCase(item.getDisplayName());
        return named && main ? 0 : main ? 1 : 2;
    }

    // the extractor for a raw resource, null if it can not be extracted
    public static Machines extractor(Resource item, Machines miner) {
        if (!item.hasResourceNode()) {
            return null;
        }
        return switch (item) {
            case WATER -> Machines.WATER_EXTRACTOR;
            case CRUDE_OIL -> Machines.OIL_EXTRACTOR;
            case NITROGEN_GAS -> Machines.RESOURCE_WELL_EXTRACTOR;
            default -> {
                Machines m = miner == null ? Machines.MINER_MK1 : miner;
                yield m.as(MachineResourceExtraction.class).canExtract(item) ? m : null;
            }
        };
    }

    // ---------- Planning ----------

    public static Plan plan(Request request) {
        // a power target: the generators are fixed first, their fuel (+ water) is planned like extra demand
        Processing generators = request.power() == null ? null : generators(request);
        // the machines that use up left overs need other inputs too (planned as extra demand); that can change what
        // is left over, so it is repeated until the extra demand stays the same (usually the second round)
        // reused left overs make the chain smaller, which can change the byproducts again: same rounds
        Map<Resource, Float> extra = new EnumMap<>(Resource.class);
        Map<Resource, Float> reuse = new EnumMap<>(Resource.class);
        Plan plan = null;
        boolean settled = false;
        for (int round = 0; round < 100 && !settled; round++) {
            Map<Resource, Float> demand = new EnumMap<>(Resource.class);
            demand.putAll(extra);
            if (generators != null) {
                generators.inputs().forEach((r, v) -> demand.merge(r, v, Float::sum));
            }
            Plan core = core(request, demand, reuse);
            Map<Resource, Float> needed = new EnumMap<>(Resource.class);
            Map<Resource, Float> available = new EnumMap<>(Resource.class);
            plan = useLeftovers(core, generators, needed, available);
            settled = same(extra, needed) && same(reuse, available);
            extra = needed;
            reuse = available;
        }
        // a reuse that takes away its own source (the byproduct came from a step that is not needed any more) does
        // not settle: those items go out instead, planned again without them
        Set<Resource> broken = EnumSet.noneOf(Resource.class);
        for (Step step : plan.steps()) {
            float reused = plan.reused().getOrDefault(step.item(), 0f);
            if (step.fromLeftover() > reused + Factory.tolerance(step.fromLeftover())) {
                broken.add(step.item());
            }
        }
        if (!settled && broken.isEmpty()) {
            broken.addAll(request.reuse());
        }
        broken.retainAll(request.reuse());
        if (!broken.isEmpty()) {
            Set<Resource> keep = EnumSet.noneOf(Resource.class);
            keep.addAll(request.reuse());
            keep.removeAll(broken);
            Plan again = plan(request.withReuse(keep));
            Set<Resource> reusable = EnumSet.noneOf(Resource.class);
            reusable.addAll(again.reusable());
            reusable.removeAll(broken);
            plan = new Plan(request, again.steps(), again.inputs(), again.leftovers(), again.offered(),
                    again.processing(), again.sunk(), again.reused(), reusable, again.generators());
        }
        return plan;
    }

    // generators for the megawatts: whole generators, exact clock rounded UP (never less power than asked for)
    private static Processing generators(Request request) {
        Power power = request.power();
        MachineRecipe fuel = power.source().recipe();
        double machines = power.megawatts() / power.perGenerator();
        int quantity = Math.max(1, (int) Math.ceil(machines - 1e-6));
        double clock = 1;
        if (request.exactClock()) {
            clock = Math.max(0.01, Math.ceil(machines / quantity * 1_000_000d - 1e-6) / 1_000_000d);
        }
        double real = quantity * (double) (float) clock;
        Map<Resource, Float> inputs = new LinkedHashMap<>();
        fuel.getRecipe().inputs().forEach(in -> inputs.put(in.resource(), (float) (real * in.amountPerMinute())));
        Map<Resource, Float> outputs = new LinkedHashMap<>();
        fuel.getRecipe().outputs().forEach(out -> outputs.put(out.resource(), (float) (real * out.amountPerMinute())));
        return new Processing(power.fuel(), power.source(), quantity, (float) clock, inputs, outputs);
    }

    private static boolean same(Map<Resource, Float> a, Map<Resource, Float> b) {
        Set<Resource> keys = EnumSet.noneOf(Resource.class);
        keys.addAll(a.keySet());
        keys.addAll(b.keySet());
        return keys.stream().allMatch(k -> {
            float x = a.getOrDefault(k, 0f);
            float y = b.getOrDefault(k, 0f);
            return Math.abs(x - y) <= Factory.tolerance(Math.max(x, y));
        });
    }

    // reuses / processes / sinks the left overs of the core plan as the request says; the other inputs of the
    // processing machines are added to `needed`, what the chain makes of a reused item goes to `available`
    private static Plan useLeftovers(Plan core, Processing generators, Map<Resource, Float> needed,
                                     Map<Resource, Float> available) {
        Request request = core.request();
        GameSettings settings = request.settings();
        Map<Resource, Float> pool = new EnumMap<>(Resource.class);
        core.leftovers().forEach((r, v) -> pool.merge(r, v, Float::sum));
        Map<Resource, Float> offered = new LinkedHashMap<>(core.leftovers());
        // the waste of nuclear power plants
        if (generators != null) {
            generators.outputs().forEach((r, v) -> {
                pool.merge(r, v, Float::sum);
                offered.merge(r, v, Float::sum);
            });
        }
        // core.offered() = the reusable byproducts (the step of the item only had its built part)
        Set<Resource> reusable = EnumSet.noneOf(Resource.class);
        Map<Resource, Float> reused = new EnumMap<>(Resource.class);
        for (Resource item : core.offered().keySet()) {
            Step step = core.step(item);
            if (step == null || item == request.target() || step.amountPerMinute() - step.fromExisting() <= EPSILON) {
                continue;
            }
            reusable.add(item);
            if (request.reuse().contains(item)) {
                available.put(item, core.offered().get(item));
                float used = Math.min(step.fromLeftover(), pool.get(item));
                if (used > EPSILON) {
                    reused.put(item, used);
                    float rest = pool.get(item) - used;
                    if (rest > Factory.tolerance(pool.get(item))) {
                        pool.put(item, rest);
                    } else {
                        pool.remove(item);
                    }
                }
            }
        }
        List<Processing> processing = new ArrayList<>();
        Set<Resource> done = EnumSet.noneOf(Resource.class);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Resource item : new ArrayList<>(pool.keySet())) {
                Source source = request.process().get(item);
                if (source == null || source.recipe() == null || done.contains(item)) {
                    continue;
                }
                done.add(item);
                MachineRecipe recipe = source.recipe();
                RecipeThroughput uses = recipe.getRecipe().inputs().stream().filter(t -> t.resource() == item)
                        .findFirst().orElse(null);
                if (uses == null || !settings.isAllowed(recipe)) {
                    continue;
                }
                float left = pool.get(item);
                double machines = left / inputPerMinute(recipe, uses, settings);
                int quantity = Math.max(1, (int) Math.ceil(machines - 1e-6));
                // rounded DOWN to 0.0001 %: it can never use more than what is left
                double clock = Math.min(2.5, Math.floor(machines / quantity * 1_000_000d + 1e-6) / 1_000_000d);
                if (clock < 0.01) {
                    continue;                                       // too little for one machine at 1 %, goes out
                }
                changed = true;
                double real = quantity * clock;
                Map<Resource, Float> inputs = new LinkedHashMap<>();
                for (RecipeThroughput in : recipe.getRecipe().inputs()) {
                    float amount = (float) (real * inputPerMinute(recipe, in, settings));
                    inputs.put(in.resource(), amount);
                    if (in.resource() == item) {
                        float rest = left - amount;
                        if (rest > Factory.tolerance(left)) {
                            pool.put(item, rest);
                        } else {
                            pool.remove(item);
                        }
                    } else {
                        needed.merge(in.resource(), amount, Float::sum);
                    }
                }
                Map<Resource, Float> outputs = new LinkedHashMap<>();
                for (RecipeThroughput out : recipe.getRecipe().outputs()) {
                    float amount = (float) (real * out.amountPerMinute());
                    outputs.put(out.resource(), amount);
                    pool.merge(out.resource(), amount, Float::sum);
                    offered.merge(out.resource(), amount, Float::sum);
                }
                processing.add(new Processing(item, source, quantity, (float) clock, inputs, outputs));
            }
        }
        Map<Resource, Float> sunk = new EnumMap<>(Resource.class);
        for (Resource item : request.sink()) {
            Float amount = pool.get(item);
            if (amount != null && !item.isFluid()) {
                sunk.put(item, amount);
                pool.remove(item);
            }
        }
        pool.values().removeIf(v -> v <= EPSILON);
        return new Plan(request, core.steps(), core.inputs(), pool, offered, processing, sunk, reused, reusable,
                generators);
    }

    // the chain for the target + the extra demand of the processing machines
    private static Plan core(Request request, Map<Resource, Float> extra, Map<Resource, Float> reuse) {
        GameSettings settings = request.settings();
        Map<Resource, Source> chosen = new EnumMap<>(Resource.class);
        Map<Resource, List<Source>> options = new EnumMap<>(Resource.class);
        List<Resource> order = new ArrayList<>();                 // producers before consumers (post order)
        if (request.target() != null) {
            visit(request.target(), request, chosen, options, order, EnumSet.noneOf(Resource.class));
        }
        // extra items after the target: their new producers come later in the post order, so walking it backwards
        // still visits every consumer before its producers
        for (Resource item : extra.keySet()) {
            visit(item, request, chosen, options, order, EnumSet.noneOf(Resource.class));
        }

        // demand flows from the target down to the raw resources (consumers first). The machines of a step are fixed
        // right away and their real consumption is passed on: whole machines at 100 % use more than the exact need
        Map<Resource, Float> demand = new EnumMap<>(Resource.class);
        Map<Resource, Float> fromExisting = new EnumMap<>(Resource.class);   // existing machines + reused left overs
        Map<Resource, Float> fromLeftover = new EnumMap<>(Resource.class);
        Map<Resource, Map<Resource, Float>> stepInputs = new EnumMap<>(Resource.class);
        Map<Resource, Float> leftovers = new EnumMap<>(Resource.class);
        Map<Resource, Float> byproducts = new EnumMap<>(Resource.class);
        Map<Resource, Integer> quantities = new EnumMap<>(Resource.class);
        Map<Resource, Float> clocks = new EnumMap<>(Resource.class);
        if (request.target() != null) {
            demand.put(request.target(), request.amountPerMinute());
        }
        extra.forEach((r, v) -> demand.merge(r, v, Float::sum));
        for (int i = order.size() - 1; i >= 0; i--) {
            Resource item = order.get(i);
            float needed = demand.getOrDefault(item, 0f);
            float machines0 = Math.min(needed, request.existing().getOrDefault(item, 0f));
            float leftover = Math.min(needed - machines0, reuse.getOrDefault(item, 0f));
            float existing = machines0 + leftover;
            fromExisting.put(item, existing);
            fromLeftover.put(item, leftover);
            Source source = chosen.get(item);
            Map<Resource, Float> inputs = new LinkedHashMap<>();
            stepInputs.put(item, inputs);
            float built = needed - existing;
            if (source == null || built <= EPSILON) {
                continue;
            }
            double perMachine = output(source, item, request);
            double machines = built / perMachine;
            int quantity = Math.max(1, (int) Math.ceil(machines - 1e-6));
            double clock = 1;
            if (request.exactClock()) {
                // 4 decimals in percent like the game, rounded UP so the machines never make less than needed;
                // at least 1 % (then a bit more is made than needed)
                clock = Math.max(0.01, Math.ceil(machines / quantity * 1_000_000d - 1e-6) / 1_000_000d);
            }
            quantities.put(item, quantity);
            clocks.put(item, (float) clock);
            double real = quantity * (double) (float) clock;
            // what is passed on: whole machines / the 1 % minimum really use more (upstream is sized for that); the
            // exact clock is only rounded up to 0.0001 %, passing that on would add up over the stages (1640.01 wire
            // instead of 1640), so the exact need goes on and the tiny rest is inside the tolerance
            boolean onlyRounded = request.exactClock() && clock > 0.01 + 1e-9;
            double effective = onlyRounded ? machines : real;
            // more than needed (whole machines / the 1 % minimum) is left over
            double surplus = real * perMachine - built;
            if (surplus > Factory.tolerance(built) && item != request.target()) {
                leftovers.merge(item, (float) surplus, Float::sum);
            }
            if (source.isExtractor()) {
                continue;
            }
            for (RecipeThroughput in : source.recipe().getRecipe().inputs()) {
                float amount = (float) (effective * in.amountPerMinute() * settings.getRecipeCostMultiplier());
                inputs.merge(in.resource(), amount, Float::sum);
                demand.merge(in.resource(), amount, Float::sum);
            }
            for (RecipeThroughput out : source.recipe().getRecipe().outputs()) {
                if (out.resource() != item) {
                    float amount = (float) (effective * out.amountPerMinute());
                    leftovers.merge(out.resource(), amount, Float::sum);
                    // reusable: only byproducts of a step that does not need them itself (that would be a belt
                    // from a machine back into itself); surplus of whole machines is not (it changes when reused)
                    boolean needsItself = source.recipe().getRecipe().inputs().stream()
                            .anyMatch(t -> t.resource() == out.resource());
                    if (!needsItself) {
                        byproducts.merge(out.resource(), amount, Float::sum);
                    }
                }
            }
        }

        // rows: inputs have none, extractors / first steps are row 0, every step one row below its lowest input
        Map<Resource, Integer> depth = new HashMap<>();
        for (Resource item : order) {
            Source source = chosen.get(item);
            if (source == null || source.isExtractor()) {
                depth.put(item, source == null ? -1 : 0);
                continue;
            }
            int max = -1;
            for (Resource in : stepInputs.get(item).keySet()) {
                int d = depth.getOrDefault(in, -1);
                // an input that comes only from existing machines does not need a row
                if (demand.getOrDefault(in, 0f) - fromExisting.getOrDefault(in, 0f) <= EPSILON) {
                    d = -1;
                }
                max = Math.max(max, d);
            }
            depth.put(item, max + 1);
        }

        List<Step> steps = new ArrayList<>();
        Map<Resource, Float> factoryInputs = new EnumMap<>(Resource.class);
        for (int i = order.size() - 1; i >= 0; i--) {
            Resource item = order.get(i);
            float needed = demand.getOrDefault(item, 0f);
            float existing = fromExisting.getOrDefault(item, 0f);
            float leftover = fromLeftover.getOrDefault(item, 0f);
            Source source = chosen.get(item);
            int quantity = quantities.getOrDefault(item, 0);
            float clock = clocks.getOrDefault(item, 1f);
            float built = needed - existing;
            if (source == null && built > EPSILON) {
                factoryInputs.merge(item, built, Float::sum);
            }
            steps.add(new Step(item, needed, existing - leftover, leftover, source, options.get(item), quantity, clock,
                    depth.getOrDefault(item, -1), stepInputs.getOrDefault(item, Map.of())));
        }
        // core only: `offered` holds the reusable byproducts
        return new Plan(request, steps, factoryInputs, leftovers, byproducts, List.of(), Map.of(), Map.of(), Set.of(),
                null);
    }

    // depth first from the target: picks the source of every item, avoids loops (an item that would need itself)
    private static void visit(Resource item, Request request, Map<Resource, Source> chosen,
                              Map<Resource, List<Source>> options, List<Resource> order, Set<Resource> path) {
        if (options.containsKey(item)) {
            return;
        }
        List<Source> available = options(item, request.settings());
        options.put(item, available);
        path.add(item);
        Source source = null;
        if (!request.asInput().contains(item)) {
            Source wanted = request.sources().get(item);
            List<Source> candidates = new ArrayList<>();
            if (wanted != null && available.contains(wanted)) {
                candidates.add(wanted);
            }
            candidates.addAll(available);
            for (Source candidate : candidates) {
                if (candidate.isExtractor()) {
                    // the chosen miner tier instead of the default Mk.1
                    Machines machine = extractor(item, request.miner());
                    if (machine != null) {
                        source = new Source(machine, null);
                        break;
                    }
                    continue;
                }
                boolean loop = candidate.recipe().getRecipe().inputs().stream().anyMatch(t -> path.contains(t.resource()));
                // by default only recipes that make the item as their main product (not Ionized Fuel for its
                // Compacted Coal byproduct); the user can still pick such a recipe in the dialog
                boolean main = candidate.recipe().getRecipe().outputs().getFirst().resource() == item;
                if (!loop && (main || candidate.equals(wanted))) {
                    source = candidate;
                    break;
                }
            }
            // the target itself may also come from a recipe that makes it only as a byproduct, if nothing else does
            if (source == null && item == request.target()) {
                source = candidates.stream()
                        .filter(c -> !c.isExtractor())
                        .filter(c -> c.recipe().getRecipe().inputs().stream().noneMatch(t -> path.contains(t.resource())))
                        .findFirst().orElse(null);
            }
        }
        chosen.put(item, source);
        if (source != null && !source.isExtractor()) {
            for (RecipeThroughput in : source.recipe().getRecipe().inputs()) {
                visit(in.resource(), request, chosen, options, order, path);
            }
        }
        path.remove(item);
        order.add(item);
    }

    // recipe output of the item per minute for one machine at 100 % (without somersloops)
    static float output(Source source, Resource item) {
        return source.recipe().getRecipe().outputs().stream().filter(t -> t.resource() == item)
                .map(RecipeThroughput::amountPerMinute).findFirst().orElseThrow();
    }

    private static float output(Source source, Resource item, Request request) {
        if (source.isExtractor()) {
            return source.machine().as(MachineResourceExtraction.class).getExtractionPerMinute(item, request.quality());
        }
        return output(source, item);
    }

}
