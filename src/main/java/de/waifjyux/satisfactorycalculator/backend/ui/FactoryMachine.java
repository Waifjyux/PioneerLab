package de.waifjyux.satisfactorycalculator.backend.ui;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.waifjyux.satisfactorycalculator.backend.machine.*;
import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import lombok.Getter;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One group of identical machines inside a factory (same machine, recipe, clock speed, somersloops, ...).
 * All per minute and power values are for the whole group (quantity machines).
 */
@Getter
public class FactoryMachine {

    // Power exponent for overclocking consumers (Docs: mPowerConsumptionExponent)
    private static final double OVERCLOCK_POWER_EXPONENT = 1.321929;
    public static final float MIN_CLOCK_SPEED = 0.01f;
    public static final float MAX_CLOCK_SPEED = 2.5f;

    private final int id;
    private final Machines machine;
    @JsonIgnore
    private MachineRecipe recipe;              // recipe / fuel, null for extractors
    private Resource extractedResource;        // extractors only
    private ResourceQuality nodeQuality;       // extractors + geothermal generator
    private float clockSpeed = 1f;             // 1 = 100%, max 2.5 = 250%
    private int somersloops;
    private int quantity = 1;
    private double x;                          // position on the ui canvas (top left corner)
    private double y;
    // when the settings (recipe, resource, quality, clock, sloops, quantity) were changed last, compared between
    // machines: Auto balance follows the neighbour that was changed last. Not saved, 0 after loading / undo.
    @JsonIgnore
    private long changed;
    private static final AtomicLong CHANGES = new AtomicLong();

    public FactoryMachine(int id, Machines machine) {
        this.id = id;
        this.machine = machine;
    }

    @JsonCreator
    FactoryMachine(@JsonProperty("id") int id,
                   @JsonProperty("machine") Machines machine,
                   @JsonProperty("recipe") String recipe,
                   @JsonProperty("extractedResource") Resource extractedResource,
                   @JsonProperty("nodeQuality") ResourceQuality nodeQuality,
                   @JsonProperty("clockSpeed") float clockSpeed,
                   @JsonProperty("somersloops") int somersloops,
                   @JsonProperty("quantity") int quantity,
                   @JsonProperty("x") Double x,
                   @JsonProperty("y") Double y) {
        this(id, machine);
        if (recipe != null) {
            setRecipe(machine.getRecipe(recipe));
        }
        setExtractedResource(extractedResource);
        setNodeQuality(nodeQuality);
        setClockSpeed(clockSpeed);
        setSomersloops(somersloops);
        setQuantity(quantity);
        setPosition(x == null ? 0 : x, y == null ? 0 : y);
        changed = 0;
    }

    private void touch(Object before, Object after) {
        if (!Objects.equals(before, after)) {
            changed = CHANGES.incrementAndGet();
        }
    }

    // ---------- Settings ----------

    public void setRecipe(MachineRecipe recipe) {
        if (recipe != null && !machine.isValidRecipe(recipe)) {
            throw new IllegalArgumentException(recipe + " can not be used in a " + machine.getMachine().getName());
        }
        touch(this.recipe, recipe);
        this.recipe = recipe;
    }

    public void setExtractedResource(Resource resource) {
        if (resource != null && !(machine.is(MachineResourceExtraction.class)
                && machine.as(MachineResourceExtraction.class).canExtract(resource))) {
            throw new IllegalArgumentException(resource + " can not be extracted by a " + machine.getMachine().getName());
        }
        touch(this.extractedResource, resource);
        this.extractedResource = resource;
    }

    public void setNodeQuality(ResourceQuality nodeQuality) {
        touch(this.nodeQuality, nodeQuality);
        this.nodeQuality = nodeQuality;
    }

    public void setClockSpeed(float clockSpeed) {
        if (clockSpeed < MIN_CLOCK_SPEED || clockSpeed > MAX_CLOCK_SPEED) {
            throw new IllegalArgumentException("Clock speed must be between " + MIN_CLOCK_SPEED + " and " + MAX_CLOCK_SPEED);
        }
        touch(this.clockSpeed, clockSpeed);
        this.clockSpeed = clockSpeed;
    }

    public void setSomersloops(int somersloops) {
        if (somersloops < 0 || somersloops > machine.getSomersloopSlots()) {
            throw new IllegalArgumentException(machine.getMachine().getName() + " supports 0 - " + machine.getSomersloopSlots() + " somersloops");
        }
        touch(this.somersloops, somersloops);
        this.somersloops = somersloops;
    }

    public void setQuantity(int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("Quantity must be at least 1");
        }
        touch(this.quantity, quantity);
        this.quantity = quantity;
    }

    public void setPosition(double x, double y) {
        this.x = x;
        this.y = y;
    }

    // ---------- Calculations ----------

    // true if the machine accepts every item (AWESOME Sink) instead of fixed recipe inputs
    @JsonIgnore
    public boolean isAcceptingAnyItem() {
        return machine == Machines.AWESOME_SINK;
    }

    // true if the machine still needs a recipe / fuel / extracted resource before it does anything ("open" machine).
    // Open machines can already be connected, the connections narrow down which recipes are possible.
    @JsonIgnore
    public boolean isOpen() {
        if (machine == Machines.ALIEN_POWER_AUGMENTER) {
            return false; // works without fuel
        }
        if (machine.hasRecipes()) {
            return recipe == null;
        }
        return machine.is(MachineResourceExtraction.class) && extractedResource == null;
    }

    // true if the machine (with its current settings) produces the given resource
    public boolean produces(Resource resource) {
        return getOutputsPerMinute(new GameSettings()).containsKey(resource);
    }

    // true if the machine (with its current settings) can take the given resource as input
    public boolean consumes(Resource resource) {
        if (isAcceptingAnyItem()) {
            return !resource.isFluid();
        }
        return getInputsPerMinute(new GameSettings()).containsKey(resource);
    }

    // Output multiplier of the somersloops (1 = none, 2 = all slots filled)
    @JsonIgnore
    public float getSomersloopMultiplier() {
        return machine.getSomersloopSlots() == 0 ? 1f : 1f + (float) somersloops / machine.getSomersloopSlots();
    }

    private boolean isFuel() {
        return recipe instanceof GeneratorFuel;
    }

    public Map<Resource, Float> getInputsPerMinute(GameSettings settings) {
        Map<Resource, Float> inputs = new EnumMap<>(Resource.class);
        if (recipe == null) {
            return inputs;
        }
        float costMultiplier = isFuel() ? 1f : settings.getRecipeCostMultiplier();
        add(inputs, recipe.getRecipe().inputs(), clockSpeed * quantity * costMultiplier);
        return inputs;
    }

    public Map<Resource, Float> getOutputsPerMinute(GameSettings settings) {
        Map<Resource, Float> outputs = new EnumMap<>(Resource.class);
        if (recipe != null) {
            add(outputs, recipe.getRecipe().outputs(), clockSpeed * quantity * getSomersloopMultiplier());
        } else if (extractedResource != null) {
            MachineResourceExtraction extraction = machine.as(MachineResourceExtraction.class);
            // a Water Extractor works without node quality, everything else needs it
            if (nodeQuality == null && extraction.needsNodeQuality()) {
                return outputs;
            }
            float perMachine = extraction.getExtractionPerMinute(extractedResource, nodeQuality);
            outputs.put(extractedResource, perMachine * clockSpeed * quantity);
        }
        return outputs;
    }

    private static void add(Map<Resource, Float> target, List<RecipeThroughput> throughputs, float factor) {
        for (RecipeThroughput throughput : throughputs) {
            target.merge(throughput.resource(), throughput.amountPerMinute() * factor, Float::sum);
        }
    }

    // Power in MW of the whole group: negative = consumption, positive = production
    public float getPower(GameSettings settings) {
        float base = getBasePower();
        if (base >= 0) {
            // generators scale linear with the clock speed
            return base * clockSpeed * quantity;
        }
        float boost = getSomersloopMultiplier();
        return (float) (base * Math.pow(clockSpeed, OVERCLOCK_POWER_EXPONENT) * boost * boost)
                * settings.getPowerConsumptionMultiplier() * quantity;
    }

    public float getPowerConsumption(GameSettings settings) {
        return Math.min(0f, getPower(settings));
    }

    public float getPowerProduction(GameSettings settings) {
        return Math.max(0f, getPower(settings));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private float getBasePower() {
        Machine m = machine.getMachine();
        if (m instanceof MachineVariablePowerConsumption variable) {
            return recipe == null ? 0f : variable.getPowerConsumption((Enum) recipe);
        }
        if (m instanceof MachineQualityPowerProduction quality) {
            return nodeQuality == null ? 0f : quality.getPowerConsumption(nodeQuality);
        }
        if (m instanceof MachinePowerConsumption power) {
            return power.getPowerConsumption();
        }
        return 0f;
    }

    // ---------- Json ----------

    // The recipe is stored by its enum constant name, the enum type comes from the machine
    @JsonProperty("recipe")
    String getRecipeName() {
        return recipe == null ? null : ((Enum<?>) recipe).name();
    }

    public String toJson() {
        return Json.write(this);
    }

    public static FactoryMachine fromJson(String json) {
        return Json.read(json, FactoryMachine.class);
    }

}
