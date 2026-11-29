package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;

import java.util.List;

// Machines that create resources out of nothing (miners, extractors)
public interface MachineResourceExtraction {

    // Returns the resources this machine can extract
    List<Resource> getValidResources();

    // Returns the multiplier relative to the values of the resource node (lowest tier machine = 1)
    float getExtractionMultiplier(Resource resource);

    // Returns the extracted amount per minute at 100% clock speed
    default float getExtractionPerMinute(Resource resource, ResourceQuality quality) {
        if (!canExtract(resource)) {
            throw new IllegalArgumentException("Resource " + resource.getDisplayName() + " can not be extracted by this machine");
        }
        return resource.getResourceNode().getAmount(quality) * getExtractionMultiplier(resource);
    }

    // false for machines that do not stand on a resource node (Water Extractor: always 120 m³ / min)
    default boolean needsNodeQuality() {
        return true;
    }

    default boolean canExtract(Resource resource) {
        return getValidResources().contains(resource);
    }

}
