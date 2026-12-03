package de.waifjyux.satisfactorycalculator.backend.logistics;

import com.fasterxml.jackson.annotation.JsonIgnore;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * Logistics mode of a factory (null = simple mode): every machine of a group is shown on its own with its own
 * connectors, belts / pipes with a tier, splitters, mergers and pipeline junctions. The connections of the factory
 * are then derived from the simulated flow (LogisticsSimulation), so everything else (ports, links, table) keeps working.
 */
@Getter
@Setter
@NoArgsConstructor
public class Logistics {

    private List<Part> parts = new ArrayList<>();
    private List<Belt> belts = new ArrayList<>();
    private int nextId = 1;
    // highest belt / pipe tier the player has unlocked (null = all): the builder lays nothing above it and splits
    // lines that would need more (user 2026-12-01)
    private Transport maxBelt;
    private Transport maxPipe;
    // where the machines were in the simple mode (machine id -> x, y): switching back puts them there again
    private java.util.Map<Integer, double[]> simplePlaces;
    // result of the last simulation (not saved)
    @JsonIgnore
    private LogisticsSimulation.Result result;

    // the tiers that may be laid for a resource (at least the first one)
    public List<Transport> tiers(Resource resource) {
        List<Transport> all = Transport.forResource(resource);
        Transport max = resource.isFluid() ? maxPipe : maxBelt;
        if (max == null || max.isFluid() != resource.isFluid()) {
            return all;
        }
        return all.subList(0, all.indexOf(max) + 1);
    }

    public int newId() {
        return nextId++;
    }

    public Part findPart(int id) {
        return parts.stream().filter(p -> p.getId() == id).findFirst().orElse(null);
    }

    public Belt findBelt(int id) {
        return belts.stream().filter(b -> b.id() == id).findFirst().orElse(null);
    }

}
