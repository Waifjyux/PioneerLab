package de.waifjyux.satisfactorycalculator.backend.logistics;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
    // result of the last simulation (not saved)
    @JsonIgnore
    private LogisticsSimulation.Result result;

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
