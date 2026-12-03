package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.LogisticsSave;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.FREE_ROWS;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.MACHINE_ROWS;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_HEIGHT;
import static de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsGrid.SUB_WIDTH;

/**
 * Switching back from the simple mode to the logistics layout that was kept (user 2026-12-03: "switch between the clean
 * look and the build plan, only the changed sections are updated, a prompt: back to the last logistics save, lay the
 * sections again, or keep the belts and only clean up unused ones").
 * <ul>
 *   <li>{@link Choice#RELAY}: the kept layout, only the sections a change in the simple mode touched are laid again
 *   (LogisticsBuilder.relay). Prepared in the background after every change ({@link #prepare}).</li>
 *   <li>{@link Choice#KEEP}: the kept belts / parts as they are, belts that no longer fit, dead ends and parts without
 *   a way through are removed. New machines get a place, but no belts.</li>
 *   <li>{@link Choice#RESET}: the factory exactly as it was when the logistics mode was left (the changes of the simple
 *   mode in this factory are undone).</li>
 * </ul>
 */
public final class LogisticsSections {

    public enum Choice { RELAY, KEEP, RESET }

    // the changed sections laid again on a copy: where every machine goes, how many (more sinks), belts / parts.
    // key = LogisticsSave.fingerprint of the simple state it was made for
    public record Prepared(String key, Map<Integer, double[]> places, Map<Integer, Integer> quantities, Logistics logistics) {
    }

    private LogisticsSections() {
    }

    // ---------- What changed ----------

    // machine groups that changed since the logistics mode was left: new, gone, other settings, other connections
    public static Set<Integer> changed(Factory factory) {
        LogisticsSave save = factory.getLogisticsSave();
        Set<Integer> changed = new HashSet<>();
        if (save == null) {
            return changed;
        }
        Map<Integer, FactoryMachine> old = new HashMap<>();
        save.getMachines().forEach(m -> old.put(m.getId(), m));
        Set<Integer> now = new HashSet<>();
        for (FactoryMachine m : factory.getMachines()) {
            now.add(m.getId());
            FactoryMachine o = old.get(m.getId());
            if (o == null || !same(m, o)) {
                changed.add(m.getId());
            }
        }
        old.keySet().stream().filter(id -> !now.contains(id)).forEach(changed::add);
        Map<String, Float> a = amounts(factory.getConnections());
        Map<String, Float> b = amounts(save.getConnections());
        Set<String> keys = new HashSet<>(a.keySet());
        keys.addAll(b.keySet());
        for (String key : keys) {
            float x = a.getOrDefault(key, 0f);
            float y = b.getOrDefault(key, 0f);
            if (Math.abs(x - y) > Factory.tolerance(Math.max(x, y))) {
                String[] parts = key.split("\\|");
                for (int i = 0; i < 2; i++) {
                    int id = Integer.parseInt(parts[i]);
                    if (id != Factory.PORT) {
                        changed.add(id);
                    }
                }
            }
        }
        return changed;
    }

    public static boolean hasChanges(Factory factory) {
        return !changed(factory).isEmpty();
    }

    private static boolean same(FactoryMachine a, FactoryMachine b) {
        return a.getMachine() == b.getMachine() && Objects.equals(a.getRecipe(), b.getRecipe())
                && a.getExtractedResource() == b.getExtractedResource() && a.getNodeQuality() == b.getNodeQuality()
                && Math.abs(a.getClockSpeed() - b.getClockSpeed()) < 1e-6 && a.getSomersloops() == b.getSomersloops()
                && a.getQuantity() == b.getQuantity();
    }

    private static Map<String, Float> amounts(List<Connection> connections) {
        Map<String, Float> map = new HashMap<>();
        for (Connection c : connections) {
            map.merge(c.fromMachineId() + "|" + c.toMachineId() + "|" + c.resource(), c.amountPerMinute(), Float::sum);
        }
        return map;
    }

    // ---------- Switching back ----------

    // factory in the simple mode with a kept layout -> logistics mode by the choice (the kept layout is used up)
    public static void restore(Factory factory, GameSettings settings, Choice choice) {
        LogisticsSave save = factory.getLogisticsSave();
        if (save == null || factory.isLogisticsMode()) {
            throw new IllegalStateException("No kept logistics layout");
        }
        Map<Integer, double[]> simplePlaces = LogisticsBuilder.simplePlacesOf(factory);
        switch (choice) {
            case RESET -> {
                LogisticsSave copy = save.copy();
                factory.setMachines(copy.getMachines());
                factory.setConnections(copy.getConnections());
                factory.setLogistics(copy.getLogistics());
            }
            case KEEP -> {
                Logistics lx = save.copy().getLogistics();
                factory.setLogistics(lx);
                place(factory, save);
                Set<String> covered = new HashSet<>();
                factory.getMachines().forEach(m -> covered.addAll(LogisticsGrid.subCells(m)));
                new ArrayList<>(lx.getParts()).stream()
                        .filter(p -> covered.contains(LogisticsGrid.subCell(p.getX(), p.getY())))
                        .forEach(p -> LogisticsEditor.removePart(factory, p.getId()));
                LogisticsEditor.removeInvalid(factory, settings);
                removeDeadEnds(factory);
            }
            case RELAY -> {
                Prepared prepared = factory.getPrepared();
                if (prepared == null || !prepared.key().equals(LogisticsSave.fingerprint(factory, settings))) {
                    prepared = prepare(factory.copy(), settings);
                }
                for (FactoryMachine m : factory.getMachines()) {
                    double[] place = prepared.places().get(m.getId());
                    if (place != null) {
                        m.setPosition(place[0], place[1]);
                    }
                    Integer quantity = prepared.quantities().get(m.getId());
                    if (quantity != null && quantity != m.getQuantity()) {
                        m.setQuantity(quantity);
                    }
                }
                factory.setLogistics(prepared.logistics());
            }
        }
        factory.getLogistics().setSimplePlaces(simplePlaces);
        factory.setLogisticsSave(null);
        factory.setPrepared(null);
    }

    // RELAY on a copy of the factory (simple mode with its kept layout): safe to run in the background
    public static Prepared prepare(Factory copy, GameSettings settings) {
        String key = LogisticsSave.fingerprint(copy, settings);
        LogisticsSave save = copy.getLogisticsSave();
        Set<Integer> changed = changed(copy);
        Logistics lx = save.copy().getLogistics();
        copy.setLogistics(lx);
        if (!changed.isEmpty()) {
            changed.addAll(LogisticsBuilder.raiseSinks(copy, settings));
        }
        changed.addAll(place(copy, save));
        if (!changed.isEmpty()) {
            LogisticsBuilder.relay(copy, settings, changed);
        }
        Map<Integer, double[]> places = new HashMap<>();
        Map<Integer, Integer> quantities = new HashMap<>();
        copy.getMachines().forEach(m -> {
            places.put(m.getId(), new double[]{m.getX(), m.getY()});
            quantities.put(m.getId(), m.getQuantity());
        });
        lx.setResult(null);
        return new Prepared(key, places, quantities, lx);
    }

    // ---------- Places ----------

    // The machines at their places of the logistics view: kept ones where they were, a new one right of the kept
    // machines of its simple row (or in a new row above / below everything when none of its row was there), a group
    // that got wider pushes the groups right of it aside. Returns the ids that are new or moved.
    static Set<Integer> place(Factory factory, LogisticsSave save) {
        Map<Integer, FactoryMachine> old = new HashMap<>();
        save.getMachines().forEach(m -> old.put(m.getId(), m));
        Map<Integer, Double> simpleY = new HashMap<>();
        factory.getMachines().forEach(m -> simpleY.put(m.getId(), m.getY()));
        Set<Integer> moved = new HashSet<>();
        List<FactoryMachine> placed = new ArrayList<>();
        List<FactoryMachine> fresh = new ArrayList<>();
        for (FactoryMachine m : factory.getMachines()) {
            FactoryMachine o = old.get(m.getId());
            if (o != null && o.getMachine() == m.getMachine()) {
                m.setPosition(o.getX(), o.getY());
                placed.add(m);
            } else {
                fresh.add(m);
                moved.add(m.getId());
            }
        }
        // everything that is there (machines + kept parts): for new rows above / below
        double top = Double.MAX_VALUE;
        double bottom = -Double.MAX_VALUE;
        double left = Double.MAX_VALUE;
        for (FactoryMachine m : placed) {
            top = Math.min(top, m.getY());
            bottom = Math.max(bottom, m.getY() + MACHINE_ROWS * SUB_HEIGHT);
            left = Math.min(left, m.getX());
        }
        Logistics lx = factory.getLogistics();
        if (lx != null) {
            for (Part p : lx.getParts()) {
                top = Math.min(top, p.getY());
                bottom = Math.max(bottom, p.getY() + SUB_HEIGHT);
            }
        }
        fresh.sort(Comparator.comparingDouble((FactoryMachine m) -> simpleY.get(m.getId())).thenComparingDouble(FactoryMachine::getX));
        for (FactoryMachine m : fresh) {
            double sy = simpleY.get(m.getId());
            List<FactoryMachine> row = placed.stream().filter(k -> Math.abs(simpleY.get(k.getId()) - sy) < 1).toList();
            double x;
            double y;
            if (placed.isEmpty()) {
                x = m.getX();
                y = m.getY();
            } else if (!row.isEmpty()) {
                y = row.stream().mapToDouble(FactoryMachine::getY).min().orElseThrow();
                x = row.stream().filter(k -> Math.abs(k.getY() - y) < 1).mapToDouble(k -> k.getX() + LogisticsGrid.width(k))
                        .max().orElse(left) + SUB_WIDTH;
            } else {
                boolean above = placed.stream().allMatch(k -> simpleY.get(k.getId()) > sy);
                y = above ? top - FREE_ROWS * SUB_HEIGHT - MACHINE_ROWS * SUB_HEIGHT : bottom + FREE_ROWS * SUB_HEIGHT;
                x = left;
                top = Math.min(top, y);
                bottom = Math.max(bottom, y + MACHINE_ROWS * SUB_HEIGHT);
            }
            m.setPosition(Math.round(x / SUB_WIDTH) * (double) SUB_WIDTH, Math.round(y / SUB_HEIGHT) * (double) SUB_HEIGHT);
            placed.add(m);
        }
        // overlaps in a row (a group got wider, a new one): the group on the right moves until it fits (one free column)
        Map<Long, List<FactoryMachine>> rows = new HashMap<>();
        placed.forEach(m -> rows.computeIfAbsent(Math.round(m.getY()), k -> new ArrayList<>()).add(m));
        for (List<FactoryMachine> row : rows.values()) {
            row.sort(Comparator.comparingDouble(FactoryMachine::getX));
            for (int i = 1; i < row.size(); i++) {
                FactoryMachine prev = row.get(i - 1);
                FactoryMachine m = row.get(i);
                double end = prev.getX() + LogisticsGrid.width(prev);
                if (m.getX() < end) {
                    m.setPosition(end + SUB_WIDTH, m.getY());
                    moved.add(m.getId());
                }
            }
        }
        return moved;
    }

    // belts into nothing: parts that no longer get anything or can not pass anything on go with their belts (again,
    // until every part has a way in and out)
    static void removeDeadEnds(Factory factory) {
        Logistics lx = factory.getLogistics();
        boolean again = true;
        while (again) {
            again = false;
            for (Part p : new ArrayList<>(lx.getParts())) {
                boolean in = lx.getBelts().stream().anyMatch(b -> b.to().kind() == End.Kind.PART && b.to().id() == p.getId());
                boolean out = lx.getBelts().stream().anyMatch(b -> b.from().kind() == End.Kind.PART && b.from().id() == p.getId());
                if (!in || !out) {
                    LogisticsEditor.removePart(factory, p.getId());
                    again = true;
                }
            }
        }
    }

}
