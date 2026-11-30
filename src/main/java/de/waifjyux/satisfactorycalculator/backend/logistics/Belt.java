package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Transport;

/**
 * A belt (items) or pipe (fluids) of the logistics mode, tier = Mk.1 - Mk.6 / pipe Mk.1 - Mk.2 (its capacity).
 * limit: only for belts from the input port, what comes from outside per minute (null = as much as wanted).
 */
public record Belt(int id, End from, End to, Transport tier, Float limit) {

    public Belt(int id, End from, End to, Transport tier) {
        this(id, from, to, tier, null);
    }

    public Belt withTier(Transport tier) {
        return new Belt(id, from, to, tier, limit);
    }

    public Belt withLimit(Float limit) {
        return new Belt(id, from, to, tier, limit);
    }

}
