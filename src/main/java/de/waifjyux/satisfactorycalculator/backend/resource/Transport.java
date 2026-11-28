package de.waifjyux.satisfactorycalculator.backend.resource;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * Conveyor belts (items) and pipelines (fluids) with their max. throughput per minute.
 * Verified against the 1.2 Docs: belts mSpeed / 2 (items/min), pipelines mFlowLimit (m³/s) × 60.
 */
@Getter
public enum Transport {

    BELT_MK1("Conveyor Belt Mk.1", "Mk.1", false, 60),
    BELT_MK2("Conveyor Belt Mk.2", "Mk.2", false, 120),
    BELT_MK3("Conveyor Belt Mk.3", "Mk.3", false, 270),
    BELT_MK4("Conveyor Belt Mk.4", "Mk.4", false, 480),
    BELT_MK5("Conveyor Belt Mk.5", "Mk.5", false, 780),
    BELT_MK6("Conveyor Belt Mk.6", "Mk.6", false, 1200),
    PIPE_MK1("Pipeline Mk.1", "Mk.1", true, 300),
    PIPE_MK2("Pipeline Mk.2", "Mk.2", true, 600);

    private static final float EPSILON = 0.0001f;

    private final String displayName;
    private final String shortName;
    private final boolean fluid;
    private final float perMinute;

    Transport(String displayName, String shortName, boolean fluid, float perMinute) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.fluid = fluid;
        this.perMinute = perMinute;
    }

    // belts for items, pipelines for fluids
    public static List<Transport> forResource(Resource resource) {
        return Arrays.stream(values()).filter(t -> t.fluid == resource.isFluid()).toList();
    }

    // how many parallel belts / pipes of this tier are needed for the amount (at least 1)
    public int count(float amountPerMinute) {
        return Math.max(1, (int) Math.ceil(amountPerMinute / perMinute - EPSILON));
    }

    // load of the needed belts / pipes, 1 = full
    public float utilization(float amountPerMinute) {
        return amountPerMinute / (count(amountPerMinute) * perMinute);
    }

}
