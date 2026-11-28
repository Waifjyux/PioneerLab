package de.waifjyux.satisfactorycalculator.backend.ui;

/**
 * Upper limits of one save, so a single visitor can not make the server (or the browser) slow. The counts are what
 * costs memory / rendering time; amounts and quantities are only numbers, their limits just keep them sane.
 * Big enough for a real late game world split into factories (a 4 GB server holds a few hundred of them at once).
 */
public final class SaveLimits {

    public static final int MAX_FACTORIES = 60;
    public static final int MAX_MACHINE_GROUPS = 500;      // machine boxes over all factories
    public static final int MAX_CONNECTIONS = 2000;        // belts / pipes over all factories
    public static final int MAX_LINKS = 400;
    public static final int MAX_QUANTITY = 10_000;         // machines in one group
    public static final float MAX_AMOUNT = 100_000f;       // per minute, auto setup / typed amounts
    public static final int MAX_SAVE_TEXT = 2_000_000;     // characters of a pasted save

    private SaveLimits() {
    }

    public static final int MAX_NAME = 100;                // characters of a world / factory name

    // null if the save is within the limits and consistent, otherwise a message for the user. Also protects against
    // edited / broken saves (a belt to a machine that does not exist would break the page later).
    public static String problem(FactorySave save) {
        String broken = broken(save);
        if (broken != null) {
            return broken;
        }
        if (save.getFactories().size() > MAX_FACTORIES) {
            return "At most " + MAX_FACTORIES + " factories per world";
        }
        int groups = 0;
        int connections = 0;
        for (Factory factory : save.getFactories()) {
            groups += factory.getMachines().size();
            connections += factory.getConnections().size();
            for (FactoryMachine machine : factory.getMachines()) {
                if (machine.getQuantity() > MAX_QUANTITY) {
                    return "At most " + MAX_QUANTITY + " machines in one box";
                }
            }
            for (Connection c : factory.getConnections()) {
                if (c.amountPerMinute() > MAX_AMOUNT) {
                    return "At most " + (int) MAX_AMOUNT + " per minute on one belt";
                }
            }
        }
        if (groups > MAX_MACHINE_GROUPS) {
            return "At most " + MAX_MACHINE_GROUPS + " machine boxes per world, use bigger machine groups (×) instead";
        }
        if (connections > MAX_CONNECTIONS) {
            return "At most " + MAX_CONNECTIONS + " belts per world";
        }
        if (save.getLinks().size() > MAX_LINKS) {
            return "At most " + MAX_LINKS + " links between factories";
        }
        if (save.getLinks().stream().anyMatch(l -> l.amountPerMinute() > MAX_AMOUNT)) {
            return "At most " + (int) MAX_AMOUNT + " per minute on one link";
        }
        return null;
    }

    private static String broken(FactorySave save) {
        if (save.getSettings() == null || save.getFactories() == null || save.getLinks() == null) {
            return "The save is incomplete";
        }
        if (tooLong(save.getName())) {
            return "Names can have at most " + MAX_NAME + " characters";
        }
        int count = save.getFactories().size();
        for (Factory factory : save.getFactories()) {
            if (factory == null || factory.getMachines() == null || factory.getConnections() == null) {
                return "The save is incomplete";
            }
            if (tooLong(factory.getName())) {
                return "Names can have at most " + MAX_NAME + " characters";
            }
            java.util.Set<Integer> ids = new java.util.HashSet<>();
            for (FactoryMachine machine : factory.getMachines()) {
                if (machine == null || machine.getMachine() == null || machine.getId() <= 0 || !ids.add(machine.getId())
                        || !Double.isFinite(machine.getX()) || !Double.isFinite(machine.getY())) {
                    return "The save has a broken machine";
                }
            }
            for (Connection c : factory.getConnections()) {
                boolean fromOk = c.fromMachineId() == Factory.PORT || ids.contains(c.fromMachineId());
                boolean toOk = c.toMachineId() == Factory.PORT || ids.contains(c.toMachineId());
                boolean bothPorts = c.fromMachineId() == Factory.PORT && c.toMachineId() == Factory.PORT;
                if (c.resource() == null || !fromOk || !toOk || bothPorts || !(c.amountPerMinute() > 0)
                        || !Float.isFinite(c.amountPerMinute())) {
                    return "The save has a broken belt";
                }
            }
        }
        for (FactoryLink l : save.getLinks()) {
            if (l == null || l.resource() == null || l.fromFactory() < 0 || l.toFactory() < 0 || l.fromFactory() >= count
                    || l.toFactory() >= count || l.fromFactory() == l.toFactory() || !(l.amountPerMinute() > 0)
                    || !Float.isFinite(l.amountPerMinute())) {
                return "The save has a broken link between factories";
            }
        }
        return null;
    }

    private static boolean tooLong(String name) {
        return name != null && name.length() > MAX_NAME;
    }

}
