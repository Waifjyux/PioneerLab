package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineQualityPowerProduction;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLink;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;

import java.util.Comparator;
import java.util.List;

/**
 * Bar at the bottom of the screen with the settings of the selected factory, machine or connection.
 * Hidden when nothing is selected. Only rebuilt when the selection changes (keeps the focus in its fields).
 */
class SelectionBar extends Div {

    private final CalculatorState state;
    private final Div transportOverview = new Div();
    private boolean shownEmptyFactory;           // the factory bar shows Auto setup (empty) or Connect to ports
    private boolean shownPorts;                  // ... and Remove ports when there are port belts
    private boolean shownCanConnect;             // ... Connect to ports only when something is still free
    private final java.util.function.IntConsumer autoSetup;
    private final Runnable duplicate;
    // logistics mode: (factory index, "logistics" / "simple" / "rebuild"), see CalculatorView.logisticsAction
    private final java.util.function.BiConsumer<Integer, String> logistics;
    private boolean shownLogistics;

    SelectionBar(CalculatorState state, java.util.function.IntConsumer autoSetup, Runnable duplicate,
                 java.util.function.BiConsumer<Integer, String> logistics) {
        this.state = state;
        this.autoSetup = autoSetup;
        this.duplicate = duplicate;
        this.logistics = logistics;
        addClassName("pl-selection");
        transportOverview.addClassName("pl-transport");
        state.addListener(this, change -> {
            // a factory that got its first machine (or lost its last one) switches Auto setup / Connect to ports
            // (or got / lost its port belts: Remove ports)
            boolean factoryChanged = change == CalculatorState.Change.DATA && state.isFactorySelected()
                    && state.getSelectedMachine() == null && state.getSelectedConnection() == null && state.getSelectedLink() == null
                    && (shownEmptyFactory != state.getFactory().getMachines().isEmpty() || shownPorts != state.getFactory().hasPorts()
                        || shownCanConnect != state.getFactory().canConnectPorts(state.getSettings())
                        || shownLogistics != state.getFactory().isLogisticsMode());
            // belt / part: the bar shows the flow, it only has buttons (rebuilding does not take the focus from typing)
            boolean logisticsShown = change == CalculatorState.Change.DATA
                    && (state.getSelectedBelt() != null || state.getSelectedPart() != null);
            if (change != CalculatorState.Change.DATA || factoryChanged || logisticsShown) {
                rebuild();
            } else {
                updateTransport();
                updateBalanceHint();
                updateRunning();
            }
        });
        rebuild();
    }

    private void rebuild() {
        removeAll();
        balanceAuto = null;
        running = null;
        if (state.isMultiSelection()) {
            buildMachines(state.getSelectedMachines());
        } else if (state.getSelectedMachine() != null) {
            buildMachine(state.getSelectedMachine());
        } else if (state.getSelectedConnection() != null) {
            buildConnection(state.getSelectedConnection());
        } else if (state.getSelectedLink() != null) {
            buildLink(state.getSelectedLink());
        } else if (state.getSelectedBelt() != null) {
            buildBelt(state.getSelectedBelt());
        } else if (state.getSelectedPart() != null) {
            buildPart(state.getSelectedPart());
        } else if (state.isFactorySelected()) {
            buildFactory(state.getFactory());
        }
        setVisible(getChildren().findAny().isPresent());
    }

    private static Span title(String text) {
        Span title = new Span(text);
        title.addClassName("pl-selection-title");
        return title;
    }

    private Button deleteButton(Runnable action) {
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> action.run());
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        delete.setTooltipText("Remove (Delete key)");
        return delete;
    }

    // ---------- Factory ----------

    // "Lay belts again" shows the belts / pipes the player has unlocked (world settings, user 2026-12-03) and lays the
    // belts with them; a change here is saved for the whole world
    private com.vaadin.flow.component.popover.Popover layAgainPopover(Factory factory, Button target) {
        com.vaadin.flow.component.popover.Popover popover = new com.vaadin.flow.component.popover.Popover();
        popover.setTarget(target);
        popover.setPosition(com.vaadin.flow.component.popover.PopoverPosition.TOP);
        popover.addThemeVariants(com.vaadin.flow.component.popover.PopoverVariant.LUMO_ARROW);
        popover.addClassName("pl-tier-popover");
        Transport[] belt = {state.getSettings().beltLimit()};
        Transport[] pipe = {state.getSettings().pipeLimit()};
        Span title = new Span("Lay belts again");
        title.addClassName("pl-tier-title");
        Span hint = new Span("Removes the belts, splitters and mergers of this factory and lays them again with what "
                + "you have unlocked. Lines that need a faster belt are split into several.");
        hint.addClassName("pl-tier-hint");
        TierPicker belts = new TierPicker("Your belts", false, belt[0], t -> belt[0] = t);
        TierPicker pipes = new TierPicker("Your pipes", true, pipe[0], t -> pipe[0] = t);
        popover.addOpenedChangeListener(e -> {
            if (e.isOpened()) {
                // the world may have been changed in the World panel meanwhile
                belt[0] = state.getSettings().beltLimit();
                pipe[0] = state.getSettings().pipeLimit();
                belts.setValue(belt[0]);
                pipes.setValue(pipe[0]);
            }
        });
        Span saved = new Span("Saved for your whole world (World → Your progress).");
        saved.addClassName("pl-tier-hint");
        Button lay = new Button("Lay belts again", VaadinIcon.REFRESH.create(), e -> {
            popover.close();
            if (state.getFactory() == null || !state.getFactory().isLogisticsMode()) {
                return;
            }
            setWorldTiers(state.getSettings(), belt[0], pipe[0]);
            logistics.accept(state.getSelectedFactoryIndex(), "rebuild");
        });
        lay.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        popover.add(new Div(title, hint, belts, pipes, saved, lay));
        return popover;
    }

    // the fastest tier = everything (null)
    static void setWorldTiers(de.waifjyux.satisfactorycalculator.backend.ui.GameSettings settings, Transport belt, Transport pipe) {
        settings.setMaxBelt(belt == Transport.BELT_MK6 ? null : belt);
        settings.setMaxPipe(pipe == Transport.PIPE_MK2 ? null : pipe);
    }

    // the factory is laid with the belts / pipes of the world
    static void applyWorldTiers(Factory factory, de.waifjyux.satisfactorycalculator.backend.ui.GameSettings settings) {
        if (factory.getLogistics() != null) {
            factory.getLogistics().setMaxBelt(settings.getMaxBelt());
            factory.getLogistics().setMaxPipe(settings.getMaxPipe());
        }
    }

    private void buildFactory(Factory factory) {
        TextField name = new TextField();
        name.setPlaceholder("Factory name");
        name.setMaxLength(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_NAME);
        shownEmptyFactory = factory.getMachines().isEmpty();
        shownPorts = factory.hasPorts();
        shownCanConnect = factory.canConnectPorts(state.getSettings());
        name.setValue(factory.getName() == null ? "" : factory.getName());
        name.setValueChangeMode(ValueChangeMode.LAZY);
        name.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            state.getFactory().setName(e.getValue());
            state.dataChanged();
        });
        name.setWidth("260px");
        add(title("Factory"), name, modeSwitch(factory));
        shownLogistics = factory.isLogisticsMode();
        if (factory.getMachines().isEmpty()) {
            // only for an empty factory, it builds a whole chain
            Button auto = new Button("Auto setup", VaadinIcon.MAGIC.create(), e -> autoSetup.accept(state.getSelectedFactoryIndex()));
            auto.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            auto.setTooltipText("Plan and build a production chain, e.g. 40 Modular Frames per minute");
            add(auto);
        } else {
            // the actions of both modes in one slot, only the ones of this mode visible: the bar keeps its width when
            // the mode is switched (it is centred, the Simple / Logistics buttons would jump away from the mouse)
            Div simpleActions = new Div();
            Div lxActions = new Div();
            for (Div set : List.of(simpleActions, lxActions)) {
                set.addClassName("pl-mode-actions-set");
            }
            simpleActions.getElement().getClassList().set("pl-mode-hidden", factory.isLogisticsMode());
            lxActions.getElement().getClassList().set("pl-mode-hidden", !factory.isLogisticsMode());
            (factory.isLogisticsMode() ? simpleActions : lxActions).getElement().setAttribute("aria-hidden", "true");

            Button again = new Button("Lay belts again", VaadinIcon.REFRESH.create());
            again.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            again.setTooltipText("Removes all belts, splitters and mergers of this factory and lays them again as "
                    + "manifolds (e.g. after you added machines). Pick the highest belt / pipe you have first.");
            lxActions.add(again);
            if (factory.isLogisticsMode()) {
                lxActions.add(layAgainPopover(factory, again));
            }
            // nothing goes to the factory ports by itself, only when asked for; the button is only there when
            // a machine still misses something or has something left (gone again once everything is connected)
            if (shownCanConnect) {
                Button ports = new Button("Connect to ports", VaadinIcon.CONNECT.create(), e -> {
                    if (state.getFactory().isLogisticsMode()) {
                        return;
                    }
                    int changed = state.getFactory().connectPorts(state.getSettings());
                    if (changed == 0) {
                        Notifications.info("Nothing is missing or left over");
                    } else {
                        Notifications.success(changed + " belt" + (changed > 1 ? "s" : "") + " to the factory ports");
                    }
                    state.dataChanged();
                });
                ports.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                ports.setTooltipText("Everything machines still miss comes from the input port (top), everything left over "
                        + "goes to the output port (bottom). Only now, later changes are not connected by themselves.");
                simpleActions.add(ports);
            }
            // next to Connect to ports (the opposite action), also when everything is connected already
            if (shownPorts) {
                Button unlink = new Button("Remove ports", VaadinIcon.UNLINK.create(), e -> {
                    if (state.getFactory().isLogisticsMode()) {
                        return;
                    }
                    int removed = state.getFactory().removePorts();
                    Notifications.success(removed + " port belt" + (removed > 1 ? "s" : "") + " removed");
                    state.dataChanged();
                });
                unlink.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                unlink.setTooltipText("Removes every belt to / from the factory ports (input and output)");
                simpleActions.add(unlink);
            }
            Div slot = new Div(simpleActions, lxActions);
            slot.addClassName("pl-mode-actions");
            add(slot);
        }
        if (!factory.getMachines().isEmpty()) {
            add(clearButton());
        }
        Div tools = tools();
        if (!factory.getMachines().isEmpty()) {
            tools.add(buildCostButton(() -> {
                Factory live = state.getFactory();
                return new BuildCostDialog(live.getName() == null || live.getName().isBlank() ? "Factory" : live.getName(),
                        live.getMachines());
            }));
        }
        tools.add(deleteButton(() -> deleteFactories(state, List.of(state.getSelectedFactoryIndex()))));
        add(tools);
    }

    // empties the box (user 2026-12-01: to try another Auto setup without deleting and placing the factory
    // again); name, place, mode and links stay, no question asked: Ctrl+Z brings it back
    private Button clearButton() {
        Button clear = new Button("Clear", VaadinIcon.ERASER.create(), e -> {
            int removed = state.getFactory().clear();
            Notifications.success("Factory cleared: " + removed + " machine group" + (removed == 1 ? "" : "s")
                    + " removed (Ctrl+Z brings them back)");
            state.dataChanged();
        });
        clear.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        clear.setTooltipText("Removes every machine, belt, splitter and merger of this factory. Name, place and mode stay.");
        return clear;
    }

    // Simple / Logistics: how the belts of the factory are planned
    private Component modeSwitch(Factory factory) {
        Div group = new Div();
        group.addClassName("pl-seg-group");
        group.addClassName("pl-mode-switch");
        // nothing is lost any more (the logistics layout is kept for switching back): no question first
        Button simple = new Button("Simple", e -> {
            if (state.getFactory().isLogisticsMode()) {
                logistics.accept(state.getSelectedFactoryIndex(), "simple");
            }
        });
        Button lx = new Button("Logistics", e -> {
            if (!state.getFactory().isLogisticsMode()) {
                logistics.accept(state.getSelectedFactoryIndex(), "logistics");
            }
        });
        simple.setTooltipText("Machine groups with connections, amounts as planned (the belts, splitters and mergers of "
                + "the logistics mode are kept for switching back)");
        lx.setTooltipText("Experimental: every machine on its own, belts with tiers, splitters and mergers, the flow "
                + "is simulated like in the game (a too small belt slows everything behind it)");
        for (Button b : List.of(simple, lx)) {
            b.addClassName("pl-seg");
            group.add(b);
        }
        simple.getElement().getClassList().set("pl-seg-active", !factory.isLogisticsMode());
        lx.getElement().getClassList().set("pl-seg-active", factory.isLogisticsMode());
        return group;
    }

    // ---------- Logistics mode: belt / pipe ----------

    private void buildBelt(de.waifjyux.satisfactorycalculator.backend.logistics.Belt belt) {
        Factory factory = state.getFactory();
        var result = factory.getLogistics().getResult();
        var flow = result == null ? null : result.belts().get(belt.id());
        Resource resource = flow == null ? null : flow.resource();
        Span title = title(resource == null ? (belt.tier().isFluid() ? "Pipe" : "Belt") : resource.getDisplayName());
        if (resource != null) {
            title.addComponentAsFirst(Icons.image(resource, 20));
            title.addClassName("pl-selection-title-icon");
        }
        add(title);
        float amount = flow == null ? 0 : flow.flow();
        Span carries = new Span(resource == null ? "nothing flows yet" : Format.perMinute(resource, amount));
        carries.addClassName("pl-belt-flow");
        add(carries);
        Span load = new Span();
        load.addClassName("pl-belt-load");
        float cap = belt.tier().getPerMinute();
        if (flow != null && flow.tooSmall()) {
            load.setText("Too small (" + Format.number(flow.wanted() / cap * 100) + " %)");
            load.setTitle(Format.number(flow.wanted()) + " / min want through, everything behind it gets less");
            load.addClassName("pl-warn-text");
        } else {
            load.setText(Format.number(amount / cap * 100) + " % used");
        }
        add(load);
        // tier as buttons, the smallest one that is enough is marked
        Div tiers = new Div();
        tiers.addClassName("pl-seg-group");
        tiers.addClassName("pl-tier-group");
        float wanted = flow == null ? 0 : Math.max(flow.flow(), flow.wanted());
        de.waifjyux.satisfactorycalculator.backend.resource.Transport enough = resource == null ? null
                : de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsEditor.smallestTier(resource, wanted);
        for (var tier : de.waifjyux.satisfactorycalculator.backend.resource.Transport.values()) {
            if (tier.isFluid() != belt.tier().isFluid()) {
                continue;
            }
            Button b = new Button(tier.getShortName(), e -> {
                var live = state.getSelectedBelt();
                if (live != null) {
                    de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsEditor.setTier(state.getFactory(), live.id(), tier);
                    state.dataChanged();
                }
            });
            b.addClassName("pl-seg");
            b.getElement().getClassList().set("pl-seg-active", tier == belt.tier());
            b.getElement().getClassList().set("pl-seg-enough", tier == enough && tier != belt.tier());
            b.setTooltipText(tier.getDisplayName() + ": " + Format.number(tier.getPerMinute()) + (tier.isFluid() ? " m³" : "")
                    + " / min" + (tier == enough ? " (enough for this one)" : ""));
            tiers.add(b);
        }
        add(tiers);
        // from the input port: how much comes from outside (empty = as much as wanted)
        if (belt.from().kind() == de.waifjyux.satisfactorycalculator.backend.logistics.End.Kind.PORT && resource != null) {
            NumberField limit = new NumberField();
            limit.setPrefixComponent(new Span("From outside"));
            limit.setSuffixComponent(new Span(Format.unit(resource)));
            limit.setPlaceholder("as needed");
            limit.setClearButtonVisible(true);
            limit.setMin(0);
            limit.setWidth("250px");
            limit.setTooltipText("How much comes in from outside (other factories, a train station). Empty = as much as "
                    + "the belt takes.");
            if (belt.limit() != null) {
                limit.setValue(round(belt.limit()));
            }
            limit.addValueChangeListener(e -> {
                if (!e.isFromClient()) {
                    return;
                }
                var live = state.getSelectedBelt();
                if (live == null) {
                    return;
                }
                Double value = e.getValue();
                if (value != null && value < 0) {
                    Notifications.error("The amount can not be negative");
                    return;
                }
                var lx = state.getFactory().getLogistics();
                lx.getBelts().replaceAll(b -> b.id() == live.id() ? b.withLimit(value == null ? null : value.floatValue()) : b);
                state.dataChanged();
            });
            add(limit);
        }
        Div tools = tools();
        tools.add(deleteButton(() -> {
            var live = state.getSelectedBelt();
            if (live != null) {
                de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsEditor.removeBelt(state.getFactory(), live.id());
                state.dataChanged();
            }
        }));
        add(tools);
    }

    // ---------- Logistics mode: splitter / merger / junction ----------

    private void buildPart(de.waifjyux.satisfactorycalculator.backend.logistics.Part part) {
        Factory factory = state.getFactory();
        var result = factory.getLogistics().getResult();
        Resource resource = result == null ? null : result.partResources().get(part.getId());
        float through = result == null ? 0 : result.partFlows().getOrDefault(part.getId(), 0f);
        add(title(part.getType().getDisplayName()));
        Span carries = new Span(resource == null ? "nothing connected yet"
                : Format.perMinute(resource, through) + " " + resource.getDisplayName());
        carries.addClassName("pl-belt-flow");
        Span hint = new Span(CalculatorView.partTip(part.getType()));
        hint.addClassName("pl-selection-hint");
        hint.addClassName("pl-part-hint");
        Div tools = tools();
        tools.add(deleteButton(() -> {
            var live = state.getSelectedPart();
            if (live != null) {
                de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsEditor.removePart(state.getFactory(), live.getId());
                state.dataChanged();
            }
        }));
        add(carries, direction(part), hint, tools);
    }

    // where the part points (flow direction), changeable at any time: the belts keep their sides, only the drawing
    // turns. Right after placing a part this is the "second click".
    private Component direction(de.waifjyux.satisfactorycalculator.backend.logistics.Part part) {
        Div group = new Div();
        group.addClassName("pl-seg-group");
        group.addClassName("pl-dir-group");
        String[] arrows = {"→", "↓", "←", "↑"};
        String[] names = {"left to right", "top to bottom", "right to left", "bottom to top"};
        for (int r = 0; r < 4; r++) {
            int rotation = r;
            Button b = new Button(arrows[r], e -> {
                var live = state.getSelectedPart();
                if (live != null && live.getRotation() != rotation) {
                    live.setRotation(rotation);
                    state.dataChanged();
                }
            });
            b.addClassName("pl-seg");
            b.getElement().getClassList().set("pl-seg-active", part.getRotation() == r);
            b.setTooltipText("Flow " + names[r] + " (connected belts stay)");
            group.add(b);
        }
        Span label = new Span("Direction");
        label.addClassName("pl-belt-load");
        Div box = new Div(label, group);
        box.addClassName("pl-dir");
        return box;
    }

    static void deleteFactories(CalculatorState state, List<Integer> indices) {
        List<Factory> factories = state.getSave().getFactories();
        Runnable delete = () -> {
            state.clearSelection();
            // removeFactory also removes their links and fixes the indices of the others
            indices.stream().distinct().sorted(Comparator.reverseOrder()).mapToInt(Integer::intValue)
                    .forEach(state.getSave()::removeFactory);
            state.dataChanged();
        };
        boolean hasMachines = indices.stream().anyMatch(i -> !factories.get(i).getMachines().isEmpty());
        if (hasMachines) {
            ConfirmDialogs.confirm("Remove factory?", "The factory and all machines in it are removed.", "Remove", delete);
        } else {
            delete.run();
        }
    }

    // ---------- Machine ----------

    private void buildMachine(FactoryMachine machine) {
        Machines type = machine.getMachine();
        add(title(type.getMachine().getName()));
        // logistics mode: how fast it really runs, right behind the name
        running = new Span();
        running.addClassName("pl-belt-load");
        add(running);
        updateRunning();
        if (type.hasRecipes()) {
            add(recipeField(machine));
        }
        if (type.is(MachineResourceExtraction.class)) {
            add(resourceField(machine));
        }
        if (needsQuality(type)) {
            add(qualityField(machine));
        }
        NumberField clock = clockField(machine);
        add(clock);
        if (type.getSomersloopSlots() > 0) {
            add(somersloopField(machine));
        }
        IntegerField quantity = quantityField(machine);
        add(quantity);
        add(balanceButton(machine, quantity, clock));
        Div tools = tools();
        tools.add(duplicateButton(), buildCostButton(() -> new BuildCostDialog(
                live(machine).getQuantity() + "× " + type.getMachine().getName(), List.of(live(machine)))),
                deleteButton(() -> {
                    state.getFactory().removeMachine(machine.getId());
                    state.dataChanged();
                }));
        add(tools);
    }

    private Span running;

    // logistics mode: how fast the machines of the group really run (the graph shows items / min, the % is here);
    // updated in place after every change
    private void updateRunning() {
        if (running == null) {
            return;
        }
        FactoryMachine machine = state.getSelectedMachine();
        Factory factory = state.getFactory();
        float[] ratios = machine == null || factory == null || !factory.isLogisticsMode() || machine.isOpen()
                || factory.getLogistics().getResult() == null ? null
                : factory.getLogistics().getResult().instances().get(machine.getId());
        running.setVisible(ratios != null && ratios.length > 0);
        if (ratios == null || ratios.length == 0) {
            return;
        }
        double avg = 0;
        StringBuilder tip = new StringBuilder();
        StringBuilder each = new StringBuilder();
        for (int i = 0; i < ratios.length; i++) {
            avg += ratios[i];
            tip.append(i > 0 ? "\n" : "").append("Machine ").append(i + 1).append(": ").append(Format.number(ratios[i] * 100)).append(" %");
            each.append(i > 0 ? " · " : "").append(Format.number(ratios[i] * 100)).append(" %");
        }
        avg /= ratios.length;
        running.setText("Runs at " + Format.number(avg * 100) + " %"
                + (ratios.length > 1 && ratios.length <= 4 ? " (" + each + ")" : ""));
        running.setTitle(tip.toString());
        running.getElement().getClassList().set("pl-warn-text", avg < 0.999);
    }

    // ---------- Several machines ----------

    // "5 machines: 3× Constructor, 2× Smelter" + Duplicate + Delete; moving: drag one of them, all follow
    private void buildMachines(List<FactoryMachine> machines) {
        int buildings = machines.stream().mapToInt(FactoryMachine::getQuantity).sum();
        Span summary = new Span(machines.stream()
                .collect(java.util.stream.Collectors.groupingBy(m -> m.getMachine().getMachine().getName(),
                        java.util.LinkedHashMap::new, java.util.stream.Collectors.counting()))
                .entrySet().stream().map(e -> e.getValue() + "× " + e.getKey())
                .collect(java.util.stream.Collectors.joining(", ")));
        summary.addClassName("pl-selection-summary");
        Span hint = new Span("Drag one to move all");
        hint.addClassName("pl-selection-hint");
        add(title(machines.size() + " machines"), summary);
        if (buildings > machines.size()) {
            Span count = new Span("(" + buildings + " buildings)");
            count.addClassName("pl-selection-hint");
            add(count);
        }
        Div tools = tools();
        tools.add(duplicateButton(), buildCostButton(() -> new BuildCostDialog(
                state.getSelectedMachines().size() + " machines", state.getSelectedMachines())), deleteButton(() -> {
            machines.forEach(m -> state.getFactory().removeMachine(m.getId()));
            state.dataChanged();
        }));
        add(hint, tools);
    }

    // ---------- Tools: small icon buttons at the right end of every bar (duplicate, build cost, ports, delete) ----------
    // the settings of what is selected stay in front, the tools look the same in every bar (less clutter)

    private static Div tools() {
        Div tools = new Div();
        tools.addClassName("pl-bar-tools");
        return tools;
    }

    private static Button tool(VaadinIcon icon, String tooltip, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        button.setTooltipText(tooltip);
        button.setAriaLabel(tooltip);
        return button;
    }

    // what the machines cost to build, as a dialog (built when clicked, so it shows the current machines)
    private static Button buildCostButton(java.util.function.Supplier<BuildCostDialog> dialog) {
        return tool(VaadinIcon.HAMMER, "Build cost: which parts you need to place these buildings", () -> dialog.get().open());
    }

    private Button duplicateButton() {
        return tool(VaadinIcon.COPY_O, "Duplicate with the belts between them, next to the original (Ctrl+D)", duplicate);
    }

    static boolean needsQuality(Machines type) {
        return (type.is(MachineResourceExtraction.class) && type.as(MachineResourceExtraction.class).needsNodeQuality())
                || type.is(MachineQualityPowerProduction.class);
    }

    private static boolean isFuel(Machines type) {
        return type.getRecipeType().getSimpleName().endsWith("Fuels");
    }

    // the recipes that fit the connections of the machine (what goes in and out) come first, then the others: picking
    // one of those changes the belts below (Factory.follow, top to bottom), belts that can not follow are removed
    private Component recipeField(FactoryMachine machine) {
        Factory factory = state.getFactory();
        List<MachineRecipe> matching = factory.getMatchingRecipes(machine.getId(), state.getSettings());
        List<MachineRecipe> recipes = new java.util.ArrayList<>(matching);
        machine.getMachine().getRecipes().stream()
                .filter(r -> state.getSettings().isAllowed(r) && !matching.contains(r))
                .sorted(java.util.Comparator.comparing((MachineRecipe r) -> r.getRecipe().isAltRecipe())
                        .thenComparing(r -> r.getRecipe().name()))
                .forEach(recipes::add);
        // a chosen alternate recipe stays, even if alternates were turned off afterwards
        if (machine.getRecipe() != null && !recipes.contains(machine.getRecipe())) {
            recipes.addFirst(machine.getRecipe());
        }
        ComboBox<MachineRecipe> recipe = new ComboBox<>();
        recipe.setPlaceholder(isFuel(machine.getMachine()) ? "Pick a fuel…" : "Pick a recipe…");
        recipe.setItems(recipes);
        recipe.setItemLabelGenerator(Format::recipeName);
        recipe.setRenderer(new ComponentRenderer<>(r -> {
            Component item = recipeItem(r);
            if (!matching.contains(r) && r != machine.getRecipe()) {
                // does not fit the belts that are there: they change / go away
                ((Div) item).addClassName("pl-recipe-other");
                ((Div) item).getElement().setAttribute("title", "Does not fit the belts: the belts below follow, belts that can not are removed");
            }
            return item;
        }));
        recipe.getStyle().set("--vaadin-combo-box-overlay-width", "420px");
        recipe.setWidth("230px");
        if (matching.size() < recipes.size()) {
            recipe.setTooltipText(matching.size() + " of " + recipes.size() + " recipes fit the connections (on top), "
                    + "the others change the belts");
        }
        recipe.setValue(machine.getRecipe());
        recipe.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            live(machine).setRecipe(e.getValue());
            changedBelow(machine.getId());
            state.dataChanged();
        });
        return recipe;
    }

    // after a recipe / resource change: the belts below follow (top to bottom), what can not is removed, amounts fit
    private void changedBelow(int machineId) {
        Factory factory = state.getFactory();
        java.util.Set<Integer> followed = factory.follow(machineId, state.getSettings());
        removedConnectionsNotice(factory.removeInvalidConnections());
        factory.fitConnections(machineId, state.getSettings());
        followed.forEach(id -> factory.fitConnections(id, state.getSettings()));
        if (!followed.isEmpty()) {
            long open = followed.stream().map(factory::getMachine).filter(FactoryMachine::isOpen).count();
            Notifications.info(followed.size() + (followed.size() == 1 ? " machine below changed" : " machines below changed")
                    + " its recipe" + (open > 0 ? ", " + open + " to pick again" : ""));
        }
    }

    // name + "[icon] 30 → [icon] 30" per minute
    static Component recipeItem(MachineRecipe recipe) {
        Div item = new Div();
        item.addClassName("pl-recipe-item");
        Span name = new Span(Format.recipeName(recipe));
        name.addClassName("pl-recipe-name");
        Div flow = new Div();
        flow.addClassName("pl-recipe-flow");
        recipe.getRecipe().inputs().forEach(t -> flow.add(throughput(t)));
        Span arrow = new Span("→");
        arrow.addClassName("pl-recipe-arrow");
        flow.add(arrow);
        recipe.getRecipe().outputs().forEach(t -> flow.add(throughput(t)));
        item.add(name, flow);
        return item;
    }

    private static Component throughput(Recipe.RecipeThroughput t) {
        Span amount = new Span(Format.number(t.amountPerMinute()));
        Span part = new Span(Icons.image(t.resource(), 18), amount);
        part.addClassName("pl-throughput");
        part.setTitle(t.resource().getDisplayName());
        return part;
    }

    private Component resourceField(FactoryMachine machine) {
        Factory factory = state.getFactory();
        ComboBox<Resource> resource = new ComboBox<>();
        resource.setPlaceholder("Pick a resource…");
        // fitting resources first, then the others (the belts below follow, see recipeField)
        List<Resource> matching = factory.getMatchingResources(machine.getId());
        List<Resource> resources = new java.util.ArrayList<>(matching);
        machine.getMachine().as(MachineResourceExtraction.class).getValidResources().stream()
                .filter(r -> !matching.contains(r)).forEach(resources::add);
        resource.setItems(resources);
        resource.setItemLabelGenerator(Resource::getDisplayName);
        resource.setRenderer(new ComponentRenderer<>(r -> {
            Span item = new Span(Icons.image(r, 20), new Span(r.getDisplayName()));
            item.addClassName("pl-resource-item");
            if (!matching.contains(r)) {
                item.addClassName("pl-recipe-other");
                item.getElement().setAttribute("title", "Does not fit the belts: the belts below follow, belts that can not are removed");
            }
            return item;
        }));
        resource.setWidth("200px");
        resource.setValue(machine.getExtractedResource());
        resource.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            live(machine).setExtractedResource(e.getValue());
            changedBelow(machine.getId());
            state.dataChanged();
        });
        return resource;
    }

    private Component qualityField(FactoryMachine machine) {
        Select<ResourceQuality> quality = new Select<>();
        quality.setItems(ResourceQuality.values());
        quality.setItemLabelGenerator(Format::quality);
        quality.setTooltipText(machine.getMachine() == Machines.GEOTHERMAL_GENERATOR ? "Geyser purity" : "Node purity");
        quality.setWidth("120px");
        quality.setValue(machine.getNodeQuality());
        quality.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            live(machine).setNodeQuality(e.getValue());
            state.dataChanged();
        });
        return quality;
    }

    private NumberField clockField(FactoryMachine machine) {
        NumberField clock = new NumberField();
        clock.setSuffixComponent(new Span("%"));
        clock.setMin(FactoryMachine.MIN_CLOCK_SPEED * 100);
        clock.setMax(FactoryMachine.MAX_CLOCK_SPEED * 100);
        clock.setStepButtonsVisible(true);
        clock.setWidth("150px");
        clock.setTooltipText("Clock speed 1 – 250 %");
        clock.setValue(clockPercent(machine));
        clock.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            if (value == null || value < clock.getMin() || value > clock.getMax()) {
                Notifications.error("Clock speed must be between 1 and 250 %");
                clock.setValue(clockPercent(live(machine)));
                return;
            }
            live(machine).setClockSpeed((float) (value / 100));
            state.dataChanged();
        });
        return clock;
    }

    private Component somersloopField(FactoryMachine machine) {
        int slots = machine.getMachine().getSomersloopSlots();
        IntegerField sloops = new IntegerField();
        sloops.setMin(0);
        sloops.setMax(slots);
        sloops.setStepButtonsVisible(true);
        sloops.setPrefixComponent(new Span("Sloops"));
        sloops.setWidth("170px");
        sloops.setTooltipText("Somersloops 0 – " + slots);
        sloops.setValue(machine.getSomersloops());
        sloops.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Integer value = e.getValue();
            if (value == null || value < 0 || value > slots) {
                Notifications.error("This machine has " + slots + " somersloop slots");
                sloops.setValue(live(machine).getSomersloops());
                return;
            }
            live(machine).setSomersloops(value);
            state.dataChanged();
        });
        return sloops;
    }

    // "Auto" menu: number of machines so everything that comes in is used (or everything that is needed is made),
    // either with the current clock speed or rounded up + clock speed lowered to fit exactly
    private Component balanceButton(FactoryMachine machine, IntegerField quantity, NumberField clock) {
        Button auto = new Button("Auto", VaadinIcon.SCALE.create());
        auto.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        ContextMenu menu = new ContextMenu(auto);
        menu.setOpenOnClick(true);
        balanceItems = List.of(
                menu.addItem("Machines + adjust clock speed", e -> balance(live(machine), quantity, clock, true)).getElement(),
                menu.addItem("Machines (keep clock speed)", e -> balance(live(machine), quantity, clock, false)).getElement());
        balanceAuto = auto;
        balanceMachine = machine;
        updateBalanceHint();
        return auto;
    }

    private Button balanceAuto;
    private List<com.vaadin.flow.dom.Element> balanceItems = List.of();
    private FactoryMachine balanceMachine;

    // Tooltip of "Auto" = what it balances from; the graph highlights those machines while the mouse is on the button
    // or the menu (data-pl-highlight, handled in factory-graph.tsx). Updated after every change.
    private void updateBalanceHint() {
        if (balanceAuto == null || state.getSelectedMachine() == null
                || balanceMachine.getId() != state.getSelectedMachine().getId()) {
            return;
        }
        balanceMachine = state.getSelectedMachine();
        String tip;
        String highlight = "";
        try {
            Factory.BalanceSource source = state.getFactory().balanceSource(balanceMachine.getId(), state.getSettings(),
                    state.lastClickedNeighbour(balanceMachine.getId()));
            List<Integer> machines = source.machineIds().stream().filter(id -> id != Factory.PORT).toList();
            String from = machines.stream().map(id -> state.getFactory().getMachine(id))
                    .map(m -> m.getQuantity() + "× " + m.getMachine().getMachine().getName())
                    .collect(java.util.stream.Collectors.joining(", "));
            if (machines.size() < source.machineIds().size()) {
                String port = source.outputs() ? "the output port" : "the input port";
                from = from.isEmpty() ? port : from + ", " + port;
            }
            tip = "Balancing from: " + from + " (" + source.resource().getDisplayName() + ")\n"
                    + (source.outputs() ? "Makes everything it needs." : "Uses everything it sends.")
                    + " Other connections adjust to that.\n"
                    + "To balance from another connected machine, click that one first, then this one.";
            highlight = machines.stream().map(id -> "m:" + state.getSelectedFactoryIndex() + ":" + id)
                    .collect(java.util.stream.Collectors.joining(","));
        } catch (IllegalArgumentException ex) {
            tip = ex.getMessage();
        }
        if (state.getFactory().isLogisticsMode()) {
            tip += "\nLogistics mode: when the number of machines changes, the belts of this factory are laid again.";
        }
        balanceAuto.setTooltipText(tip);
        balanceAuto.getElement().setAttribute("data-pl-highlight", highlight);
        for (com.vaadin.flow.dom.Element item : balanceItems) {
            item.setAttribute("data-pl-highlight", highlight);
        }
    }

    private void balance(FactoryMachine machine, IntegerField quantity, NumberField clock, boolean fitClock) {
        try {
            int before = machine.getQuantity();
            float clockBefore = machine.getClockSpeed();
            int after = state.getFactory().balance(machine.getId(), state.getSettings(), fitClock,
                    state.lastClickedNeighbour(machine.getId()));
            quantity.setValue(after);
            clock.setValue(clockPercent(machine));
            boolean logisticsMode = state.getFactory().isLogisticsMode();
            int max = de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_LOGISTICS_QUANTITY;
            if (logisticsMode && after > max) {
                machine.setQuantity(before);
                machine.setClockSpeed(clockBefore);
                quantity.setValue(before);
                clock.setValue(clockPercent(machine));
                state.dataChanged();
                Notifications.error("That would be " + after + " machines, the logistics mode shows at most " + max
                        + " in one box");
                return;
            }
            String text = before == after ? after + " machine" + (after == 1 ? "" : "s") : before + " → " + after + " machines";
            if (fitClock && Math.abs(clockBefore - machine.getClockSpeed()) > 0.00001f) {
                text += " at " + clock.getValue() + " %";
            }
            if (logisticsMode && before != after) {
                // the new machines need belts: the belts of the factory are laid again from the balanced amounts
                Notifications.success(text + ", belts laid again");
                logistics.accept(state.getSelectedFactoryIndex(), "balanced");
                return;
            }
            Notifications.success(text);
            state.dataChanged();
        } catch (IllegalArgumentException ex) {
            Notifications.error(ex.getMessage());
        }
    }

    private IntegerField quantityField(FactoryMachine machine) {
        IntegerField quantity = new IntegerField();
        quantity.setMin(1);
        quantity.setStepButtonsVisible(true);
        quantity.setPrefixComponent(new Span("Machines"));
        quantity.setWidth("195px");
        quantity.setTooltipText("Number of machines");
        quantity.setValue(machine.getQuantity());
        quantity.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Integer value = e.getValue();
            if (value == null || value < 1) {
                Notifications.error("At least 1 machine");
                quantity.setValue(live(machine).getQuantity());
                return;
            }
            live(machine).setQuantity(value);
            if (state.getFactory().isLogisticsMode()) {
                // the group gets wider / narrower: machines next to it and other factories make room
                logistics.accept(state.getSelectedFactoryIndex(), "resized:" + machine.getId());
                return;
            }
            state.dataChanged();
        });
        return quantity;
    }

    // the machine as it is in the world now: in Plan together the world is loaded again when somebody else changes
    // something, the bar is only built again when this machine changed (so typing is not interrupted)
    private FactoryMachine live(FactoryMachine machine) {
        FactoryMachine selected = state.getSelectedMachine();
        return selected != null && selected.getId() == machine.getId() ? selected : machine;
    }

    private static void removedConnectionsNotice(int removed) {
        if (removed > 0) {
            Notifications.info(removed == 1 ? "1 connection was removed because it no longer fits"
                    : removed + " connections were removed because they no longer fit");
        }
    }

    // what the user still has to choose before the machine does anything, null if complete
    static String missingSetting(FactoryMachine machine) {
        Machines type = machine.getMachine();
        // the Alien Power Augmenter also works without fuel
        if (type.hasRecipes() && machine.getRecipe() == null && type != Machines.ALIEN_POWER_AUGMENTER) {
            return isFuel(type) ? "Pick a fuel" : "Pick a recipe";
        }
        if (type.is(MachineResourceExtraction.class) && machine.getExtractedResource() == null) {
            return "Pick a resource";
        }
        if (needsQuality(type) && machine.getNodeQuality() == null) {
            return "Pick the node purity";
        }
        return null;
    }

    // recipe / fuel / extracted resource for the machine box
    static String describe(FactoryMachine machine) {
        if (machine.getRecipe() != null) {
            return Format.recipeName(machine.getRecipe());
        }
        if (machine.getExtractedResource() != null) {
            String quality = needsQuality(machine.getMachine()) && machine.getNodeQuality() != null
                    ? " (" + Format.quality(machine.getNodeQuality()) + ")" : "";
            return machine.getExtractedResource().getDisplayName() + quality;
        }
        if (machine.getNodeQuality() != null) {
            return Format.quality(machine.getNodeQuality()) + " geyser";
        }
        return "";
    }

    // ---------- Connection ----------

    private void buildConnection(Connection connection) {
        Factory factory = state.getFactory();
        Resource resource = connection.resource();

        NumberField amount = new NumberField();
        amount.setSuffixComponent(new Span(Format.unit(resource)));
        amount.setMin(0.01);
        amount.setMax(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_AMOUNT);
        amount.setStepButtonsVisible(true);
        amount.setWidth("190px");
        amount.setValue(round(connection.amountPerMinute()));
        amount.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            Connection current = state.getSelectedConnection();
            if (value == null || value <= 0) {
                Notifications.error("The amount must be greater than 0");
                amount.setValue(round(current.amountPerMinute()));
                return;
            }
            // the other belts of the same output share what is left, more than produced is allowed (shown red)
            state.replaceSelectedConnection(state.getFactory().changeConnectionAmount(current, value.floatValue(), state.getSettings()));
            state.dataChanged();
        });

        Button max = new Button("Max", e -> {
            Connection current = state.getSelectedConnection();
            float best = maxAmount(state.getFactory(), current);
            if (best <= 0.0001f) {
                Notifications.error("There is nothing left to send, all of it already goes to other machines");
                return;
            }
            state.replaceSelectedConnection(state.getFactory().setConnectionAmount(current, best));
            amount.setValue(round(best));
            state.dataChanged();
        });
        max.setTooltipText("Everything the source has left, also if the target needs less");
        max.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Div tools = tools();
        tools.add(deleteButton(() -> {
            state.getFactory().disconnect(state.getSelectedConnection());
            state.dataChanged();
        }));
        add(title(resource.getDisplayName()), amount, max, tools, transportOverview);
        updateTransport();
    }

    // ---------- Link between two factories ----------

    private void buildLink(FactoryLink link) {
        FactorySave save = state.getSave();
        Resource resource = link.resource();
        Span route = new Span(factoryName(link.fromFactory()) + " → " + factoryName(link.toFactory()));
        route.addClassName("pl-link-route");

        NumberField amount = new NumberField();
        amount.setSuffixComponent(new Span(Format.unit(resource)));
        amount.setMin(0.01);
        amount.setMax(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_AMOUNT);
        amount.setStepButtonsVisible(true);
        amount.setWidth("190px");
        amount.setValue(round(link.amountPerMinute()));
        amount.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            FactoryLink current = state.getSelectedLink();
            if (value == null || value <= 0) {
                Notifications.error("The amount must be greater than 0");
                amount.setValue(round(current.amountPerMinute()));
                return;
            }
            // more than left / needed is allowed (shown as a hint)
            state.replaceSelectedLink(state.getSave().setLinkAmount(current, value.floatValue()));
            state.dataChanged();
        });

        Button max = new Button("Max", e -> {
            FactoryLink current = state.getSelectedLink();
            float best = current.amountPerMinute() + state.getSave().getLeft(current.fromFactory(), resource);
            if (best <= 0.0001f) {
                Notifications.error("There is nothing left to send");
                return;
            }
            state.replaceSelectedLink(state.getSave().setLinkAmount(current, best));
            amount.setValue(round(best));
            state.dataChanged();
        });
        max.setTooltipText("Everything the factory has left, also if the other one needs less");
        max.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Div tools = tools();
        tools.add(deleteButton(() -> {
            state.getSave().unlink(state.getSelectedLink());
            state.dataChanged();
        }));
        add(title(resource.getDisplayName()), route, amount, max, tools, transportOverview);
        updateTransport();
    }

    private String factoryName(int index) {
        String name = state.getSave().getFactories().get(index).getName();
        return name == null || name.isBlank() ? "Factory " + (index + 1) : name;
    }

    // "Mk.1 2× 75 %" per belt / pipe tier, the smallest tier where one is enough is highlighted
    private void updateTransport() {
        transportOverview.removeAll();
        Connection c = state.getSelectedConnection();
        FactoryLink l = state.getSelectedLink();
        if (c == null && l == null) {
            return;
        }
        Resource resource = c != null ? c.resource() : l.resource();
        float amountPerMinute = c != null ? c.amountPerMinute() : l.amountPerMinute();
        Span label = new Span(resource.isFluid() ? "Pipes" : "Belts");
        label.addClassName("pl-transport-label");
        transportOverview.add(label);
        for (FactoryGraph.TransportRow row : CalculatorView.transport(resource, amountPerMinute)) {
            Span name = new Span(row.name());
            name.addClassName("pl-transport-name");
            Span count = new Span(row.count() + "×");
            Span load = new Span(row.utilization());
            load.addClassName("pl-transport-load");
            Span cell = new Span(name, count, load);
            cell.addClassName("pl-transport-cell");
            if (row.best()) {
                cell.addClassName("pl-best");
            }
            transportOverview.add(cell);
        }
    }

    // everything the source can still put on this belt (what the other belts do not take). The target may get more
    // than it needs (some players build like that, shown as a hint). Open source: what the target needs.
    private float maxAmount(Factory factory, Connection c) {
        if (c.fromMachineId() == Factory.PORT) {
            // from the input port: what the machine still needs
            FactoryMachine to = factory.getMachine(c.toMachineId());
            return to.getInputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                    - (factory.getIncoming(to.getId(), c.resource()) - c.amountPerMinute());
        }
        FactoryMachine from = factory.getMachine(c.fromMachineId());
        FactoryMachine to = c.toMachineId() == Factory.PORT ? null : factory.getMachine(c.toMachineId());
        if (!from.isOpen() || to == null) {
            return from.getOutputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                    - (factory.getOutgoing(from.getId(), c.resource()) - c.amountPerMinute());
        }
        return to.getInputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                - (factory.getIncoming(to.getId(), c.resource()) - c.amountPerMinute());
    }

    // clock speed in percent with 4 decimals like the game (e.g. 93.3333)
    private static double clockPercent(FactoryMachine machine) {
        return Math.round(machine.getClockSpeed() * 1_000_000d) / 10_000d;
    }

    private static double round(float value) {
        return Math.round(value * 100) / 100d;
    }

}
