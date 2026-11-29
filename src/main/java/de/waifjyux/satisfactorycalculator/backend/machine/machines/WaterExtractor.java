package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;

import java.util.List;

public class WaterExtractor extends Machine implements MachineOutput, MachinePowerConsumption, MachineResourceExtraction {

    private static final List<Resource> VALID_RESOURCES = List.of(Resource.WATER);

    public WaterExtractor() {
        super("Water Extractor");
    }

    @Override
    public boolean hasOutputFluid() {
        return true;
    }

    @Override
    public boolean hasOutputItem() {
        return false;
    }

    @Override
    public int getPowerConsumption() {
        return -20;
    }

    @Override
    public List<Resource> getValidResources() {
        return VALID_RESOURCES;
    }

    @Override
    public float getExtractionMultiplier(Resource resource) {
        return 1f;
    }

    @Override
    public boolean needsNodeQuality() {
        return false;
    }

    // Water Extractors need no resource node, they always extract 120 m³/min
    @Override
    public float getExtractionPerMinute(Resource resource, ResourceQuality quality) {
        if (!canExtract(resource)) {
            throw new IllegalArgumentException("Resource " + resource.getDisplayName() + " can not be extracted by a " + getName());
        }
        return 120f;
    }

}
