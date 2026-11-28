package de.waifjyux.satisfactorycalculator;

import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Vaadin keeps the state of every visitor on the server, so too many visitors at once (e.g. after a reddit post)
 * could fill the memory. New visitors get a "busy, try again in a few minutes" page when
 * - there are more sessions than the memory allows (adaptive: 1 per 8 MB of max heap, at least 50) or
 * - the heap is more than 90 % used.
 * Visitors that are already working are never thrown out. Sessions end 10 minutes after the last contact.
 */
@Component
public class VisitorGuard implements VaadinServiceInitListener {

    private static final AtomicInteger SESSIONS = new AtomicInteger();
    private static final long MB_PER_SESSION = 8;

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.getSource().addSessionInitListener(e -> SESSIONS.incrementAndGet());
        event.getSource().addSessionDestroyListener(e -> SESSIONS.decrementAndGet());
    }

    public static int sessions() {
        return SESSIONS.get();
    }

    public static int maxSessions() {
        long maxMb = Runtime.getRuntime().maxMemory() / (1024 * 1024);
        return (int) Math.max(50, maxMb / MB_PER_SESSION);
    }

    // true if no new visitor should be let in right now
    public static boolean isFull() {
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        return SESSIONS.get() > maxSessions() || used > runtime.maxMemory() * 0.9;
    }

}
