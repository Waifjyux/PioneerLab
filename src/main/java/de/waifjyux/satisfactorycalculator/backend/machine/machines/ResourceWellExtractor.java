package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

// Needs no power itself, it is powered by the Resource Well Pressurizer.
public class ResourceWellExtractor extends Machine implements MachineOutput, MachineResourceExtraction {

    private static final List<Resource> VALID_RESOURCES = List.of(Resource.WATER, Resource.CRUDE_OIL, Resource.NITROGEN_GAS);

    public ResourceWellExtractor() {
        super("Resource Well Extractor");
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
    public List<Resource> getValidResources() {
        return VALID_RESOURCES;
    }

    @Override
    public float getExtractionMultiplier(Resource resource) {
        // Crude oil node values are based on the Oil Extractor, wells only give half of that
        return resource == Resource.CRUDE_OIL ? 0.5f : 1f;
    }

}
