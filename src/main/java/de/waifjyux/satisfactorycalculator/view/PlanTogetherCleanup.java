package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import org.springframework.stereotype.Component;

/**
 * Plan together: when the browser session of a visitor ends (10 minutes after the last tab was closed), the visitor
 * leaves its sessions, so the name is free again and the session can leave the memory.
 */
@Component
public class PlanTogetherCleanup implements VaadinServiceInitListener {

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.getSource().addSessionDestroyListener(e -> CalculatorState.sessionEnded(e.getSession()));
    }

}
