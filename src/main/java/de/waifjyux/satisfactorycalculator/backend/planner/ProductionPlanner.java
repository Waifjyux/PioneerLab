package de.waifjyux.satisfactorycalculator.backend.planner;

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
     */
    public record Request(Resource target, float amountPerMinute, GameSettings settings, Map<Resource, Source> sources,
                          Set<Resource> asInput, Machines miner, ResourceQuality quality, boolean exactClock,
                          Map<Resource, Float> existing) {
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
     * @param source          null if the item is a factory input
     * @param options         every source the item can have (allowed by the settings)
     * @param depth           row from the top: 0 = extractors / first step after the inputs
     */
    public record Step(Resource item, float amountPerMinute, float fromExisting, Source source, List<Source> options,
                       int quantity, float clockSpeed, int depth, Map<Resource, Float> inputs) {

        public boolean isInput() {
            return source == null;
        }

        // what the new machines make
        public float built() {
            return amountPerMinute - fromExisting;
        }
    }

    /**
     * @param steps      target first, then the items it needs (consumers before producers)
     * @param inputs     what the factory needs from outside
     * @param leftovers  byproducts that are not used (e.g. Heavy Oil Residue of a refinery recipe)
     */
    public record Plan(Request request, List<Step> steps, Map<Resource, Float> inputs, Map<Resource, Float> leftovers) {

        public Step step(Resource item) {
            return steps.stream().filter(s -> s.item() == item).findFirst().orElse(null);
        }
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
        GameSettings settings = request.settings();
        Map<Resource, Source> chosen = new EnumMap<>(Resource.class);
        Map<Resource, List<Source>> options = new EnumMap<>(Resource.class);
        List<Resource> order = new ArrayList<>();                 // producers before consumers (post order)
        visit(request.target(), request, chosen, options, order, EnumSet.noneOf(Resource.class));

        // demand flows from the target down to the raw resources (consumers first). The machines of a step are fixed
        // right away and their real consumption is passed on: whole machines at 100 % use more than the exact need
        Map<Resource, Float> demand = new EnumMap<>(Resource.class);
        Map<Resource, Float> fromExisting = new EnumMap<>(Resource.class);
        Map<Resource, Map<Resource, Float>> stepInputs = new EnumMap<>(Resource.class);
        Map<Resource, Float> leftovers = new EnumMap<>(Resource.class);
        Map<Resource, Integer> quantities = new EnumMap<>(Resource.class);
        Map<Resource, Float> clocks = new EnumMap<>(Resource.class);
        demand.put(request.target(), request.amountPerMinute());
        for (int i = order.size() - 1; i >= 0; i--) {
            Resource item = order.get(i);
            float needed = demand.getOrDefault(item, 0f);
            float existing = Math.min(needed, request.existing().getOrDefault(item, 0f));
            fromExisting.put(item, existing);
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
                    leftovers.merge(out.resource(), (float) (effective * out.amountPerMinute()), Float::sum);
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
            Source source = chosen.get(item);
            int quantity = quantities.getOrDefault(item, 0);
            float clock = clocks.getOrDefault(item, 1f);
            float built = needed - existing;
            if (source == null && built > EPSILON) {
                factoryInputs.merge(item, built, Float::sum);
            }
            steps.add(new Step(item, needed, existing, source, options.get(item), quantity, clock,
                    depth.getOrDefault(item, -1), stepInputs.getOrDefault(item, Map.of())));
        }
        return new Plan(request, steps, factoryInputs, leftovers);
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
