package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsSections;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.LogisticsSave;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Keeps the logistics layout of simple factories up to date in the background (user 2026-12-03: "when things are
 * changed or added, the logistics tab is updated in the background, only the changed section, to avoid lag"): after a
 * change of a factory that has a kept layout, the changed sections are laid again on a copy (a short moment later, a
 * newer change cancels it) and the result waits on the factory (Factory.prepared). Switching back uses it when it still
 * fits (same fingerprint), else it is done right then. Nothing of the live world is touched from the background.
 */
@Slf4j
final class LogisticsPrefetch {

    private static final long DELAY_MS = 400;
    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "pl-logistics-prefetch");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private LogisticsPrefetch() {
    }

    // after a change (UI thread): every simple factory with a kept layout whose simple state changed
    static void changed(FactorySave save) {
        GameSettings settings = save.getSettings();
        for (Factory factory : save.getFactories()) {
            if (factory.isLogisticsMode() || factory.getLogisticsSave() == null) {
                continue;
            }
            String key = LogisticsSave.fingerprint(factory, settings);
            LogisticsSections.Prepared prepared = factory.getPrepared();
            if (prepared != null && prepared.key().equals(key)) {
                continue;
            }
            Future<?> running = factory.getPreparing();
            if (running != null) {
                running.cancel(false);
            }
            if (!LogisticsSections.hasChanges(factory)) {
                factory.setPrepared(null);  // nothing to lay again: switching back only puts everything back
                continue;
            }
            Factory copy = LogisticsSave.simpleCopy(factory);
            GameSettings ownSettings = GameSettings.fromJson(settings.toJson());
            factory.setPreparing(EXECUTOR.schedule(() -> {
                try {
                    factory.setPrepared(LogisticsSections.prepare(copy, ownSettings));
                } catch (RuntimeException ex) {
                    log.debug("Preparing the logistics layout failed", ex);
                }
            }, DELAY_MS, TimeUnit.MILLISECONDS));
        }
    }

}
