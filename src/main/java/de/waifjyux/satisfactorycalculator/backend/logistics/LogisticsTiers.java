package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.Map;

/**
 * Which belt / pipe a factory needs at least in the logistics mode (user 2026-12-04: a mid game factory switched to
 * the logistics mode with Mk.1 belts in the world maxes them out). In the logistics mode every machine is on its own
 * and every connector takes exactly one belt, so the fastest single connector decides: a line can be split into
 * several, one machine input / output can not.
 */
public final class LogisticsTiers {

    private LogisticsTiers() {
    }

    // tier = smallest that carries the biggest connector (null = no item / no fluid), the biggest connector itself
    public record Need(Transport tier, Resource resource, float perMinute, FactoryMachine machine) {
    }

    public static Need belt(Factory factory, GameSettings settings) {
        return need(factory, settings, false);
    }

    public static Need pipe(Factory factory, GameSettings settings) {
        return need(factory, settings, true);
    }

    // true when the tier can not carry what the factory needs at least
    public static boolean tooSmall(Need need, Transport limit) {
        return need.tier() != null && limit.getPerMinute() < need.tier().getPerMinute();
    }

    private static Need need(Factory factory, GameSettings settings, boolean fluid) {
        Resource resource = null;
        float most = 0;
        FactoryMachine at = null;
        for (FactoryMachine m : factory.getMachines()) {
            if (m.getQuantity() <= 0) {
                continue;
            }
            for (Map<Resource, Float> rates : java.util.List.of(m.getInputsPerMinute(settings), m.getOutputsPerMinute(settings))) {
                for (Map.Entry<Resource, Float> e : rates.entrySet()) {
                    float perMachine = e.getValue() / m.getQuantity();
                    if (e.getKey().isFluid() == fluid && perMachine > most) {
                        most = perMachine;
                        resource = e.getKey();
                        at = m;
                    }
                }
            }
        }
        if (resource == null) {
            return new Need(null, null, 0, null);
        }
        float amount = most;
        Transport tier = Transport.forResource(resource).stream()
                .filter(t -> t.getPerMinute() >= amount - 0.01f).findFirst().orElse(null);
        // more than the fastest tier: nothing helps, the fastest is the best there is
        if (tier == null) {
            tier = Transport.forResource(resource).getLast();
        }
        return new Need(tier, resource, most, at);
    }
}
