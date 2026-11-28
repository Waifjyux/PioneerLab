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

    // null if the save is within the limits, otherwise a message for the user
    public static String problem(FactorySave save) {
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
        return null;
    }

}
