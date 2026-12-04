package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.popover.PopoverPosition;
import com.vaadin.flow.component.popover.PopoverVariant;
import de.waifjyux.satisfactorycalculator.Maintenance;
import de.waifjyux.satisfactorycalculator.backend.ui.AppVersion;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSession;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSessions;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorlds;

/**
 * Bar at the top: logo, world name, a few stats of the whole world (power, factories, buildings) and the settings
 * button: a small menu in the corner with light / dark and the icon style (drawn icons or the game's pictures), both
 * remembered in the browser (localStorage pl-theme / pl-icons). "Plan together" opens host / join, in a session it
 * shows who is in it. The world name opens the world menu ({@link WorldMenu}): own worlds and sessions, switch between
 * them.
 */
class TopBar extends Div {

    // small hexagon with a conveyor arrow, drawn so it works on light and dark
    private static final String LOGO = "<svg viewBox='0 0 32 32' width='26' height='26'>"
            + "<polygon points='16,2 28,9 28,23 16,30 4,23 4,9' fill='#f2a33a'/>"
            + "<polygon points='16,6 24.5,11 24.5,21 16,26 7.5,21 7.5,11' fill='#1a1d22'/>"
            + "<path d='M10 19 H18 V13' fill='none' stroke='#f2a33a' stroke-width='2.6' stroke-linecap='round' "
            + "stroke-linejoin='round'/><polygon points='14.5,14 18,9.5 21.5,14' fill='#f2a33a'/></svg>";

    private static final String REPO = "https://github.com/Waifjyux/PioneerLab";

    private final CalculatorState state;
    private final PrivateWorlds worlds;
    private final Span worldName = new Span();
    private final Div worldButton = new Div();
    private final Span balance = stat();
    private final Span consumption = stat();
    private final Span production = stat();
    private final Span factories = stat();
    private final Span buildings = stat();
    private final Span alternates = stat();
    private final Button settingsButton = new Button(VaadinIcon.COG_O.create());
    private final Button darkChoice = new Button("Dark", VaadinIcon.MOON_O.create());
    private final Button lightChoice = new Button("Light", VaadinIcon.SUN_O.create());
    private final Button drawnChoice = new Button("PioneerLab");
    private final Button gameChoice = new Button("Game");
    // announced maintenance: yellow "!" + countdown (Maintenance), checked once a minute by polling
    private final Span maintenance = new Span();
    private Maintenance.Announcement shownMaintenance;
    private final Button undo = new Button(VaadinIcon.ROTATE_LEFT.create());
    private final Button redo = new Button(VaadinIcon.ROTATE_RIGHT.create());
    private boolean light;
    private final Button plan = new Button("Plan together", VaadinIcon.USERS.create());
    private final Div members = new Div();

    TopBar(CalculatorState state, PlanSessions sessions, PrivateWorlds worlds) {
        this.state = state;
        this.worlds = worlds;
        addClassName("pl-topbar");

        Span logo = new Span();
        logo.getElement().setProperty("innerHTML", LOGO);
        logo.addClassName("pl-topbar-logo");
        Span title = new Span("PioneerLab");
        title.addClassName("pl-topbar-title");
        Span appVersion = new Span("v" + AppVersion.CURRENT);
        appVersion.addClassName("pl-topbar-version");
        appVersion.getElement().setAttribute("title", "PioneerLab version, saves of another version may not load correctly");
        worldName.addClassName("pl-topbar-world");
        // world name + small arrow = the world menu (own worlds, sessions, switch)
        Span arrow = new Span(VaadinIcon.CHEVRON_DOWN_SMALL.create());
        arrow.addClassName("pl-topbar-world-arrow");
        worldButton.add(state.isPlanTogether() ? VaadinIcon.USERS.create() : VaadinIcon.GLOBE_WIRE.create(), worldName, arrow);
        worldButton.addClassName("pl-topbar-world-button");
        worldButton.getElement().setAttribute("role", "button");
        worldButton.getElement().setAttribute("tabindex", "0");
        worldButton.getElement().setAttribute("title", "Your worlds and sessions: switch, new world, delete");
        Popover worldMenu = new Popover();
        if (state.isTutorial()) {
            // the practice world is not one of the own worlds: no menu, just a label
            arrow.setVisible(false);
            worldButton.getElement().setAttribute("title", "Practice world of the tutorial, nothing here is saved");
        } else {
            worldMenu.setTarget(worldButton);
        }
        worldMenu.setPosition(PopoverPosition.BOTTOM_START);
        worldMenu.addThemeVariants(PopoverVariant.LUMO_ARROW);
        worldMenu.setAriaLabel("Your worlds");
        worldMenu.addClassName("pl-wm-popover");
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            worldMenu.removeAll();
            worldMenu.add(new WorldMenu(state, sessions, worlds, fill[0]));
        };
        worldMenu.addOpenedChangeListener(e -> {
            if (e.isOpened()) {
                fill[0].run();
            }
        });
        Div brand = new Div(logo, title, appVersion, separator(), worldButton, worldMenu);
        brand.addClassName("pl-topbar-brand");

        Div stats = new Div(
                labeled(VaadinIcon.BOLT, "Power", balance),
                labeled(VaadinIcon.ARROW_DOWN, "Used", consumption),
                labeled(VaadinIcon.ARROW_UP, "Made", production),
                separator(),
                labeled(VaadinIcon.FACTORY, "Factories", factories),
                labeled(VaadinIcon.COGS, "Buildings", buildings),
                labeled(VaadinIcon.RANDOM, "Alternates", alternates));
        stats.addClassName("pl-topbar-stats");

        Span version = new Span("Satisfactory 1.2");
        version.addClassName("pl-topbar-badge");
        version.getElement().setAttribute("title", "Game data: Satisfactory 1.2");

        settingsButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        settingsButton.setTooltipText("Settings");
        settingsButton.setAriaLabel("Settings");
        Popover settingsMenu = settingsMenu();

        Anchor github = new Anchor(REPO, VaadinIcon.CODE.create());
        github.setTarget(AnchorTarget.BLANK);
        github.addClassName("pl-topbar-link");
        github.getElement().setAttribute("title", "PioneerLab on GitHub");

        undo.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        undo.setTooltipText("Undo (Ctrl+Z)");
        undo.addClickListener(e -> CalculatorView.history(state, false));
        redo.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        redo.setTooltipText("Redo (Ctrl+Y)");
        redo.addClickListener(e -> CalculatorView.history(state, true));

        Button help = new Button(VaadinIcon.QUESTION_CIRCLE_O.create(), e -> new HelpDialog(state, null).open());
        help.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        help.setTooltipText("How it works");

        maintenance.addClassName("pl-maintenance");
        maintenance.setVisible(false);

        plan.addThemeVariants(ButtonVariant.LUMO_SMALL);
        plan.addClassName("pl-plan-button");
        plan.getElement().getClassList().set("pl-plan-active", state.isPlanTogether());
        plan.setTooltipText(state.isPlanTogether() ? "Session link, who is here, leave"
                : "Plan one world together with friends, live");
        plan.addClickListener(e -> new PlanTogetherDialog(state, sessions, worlds).open());
        members.addClassName("pl-topbar-members");
        plan.setVisible(!state.isTutorial());
        if (state.isPlanTogether()) {
            state.addPresenceListener(this, this::updateMembers);
            updateMembers();
        }
        undo.setTooltipText(state.isPlanTogether() ? "Undo the last change of anybody (Ctrl+Z)" : "Undo (Ctrl+Z)");
        Div actions = new Div(maintenance, members, plan, undo, redo, separator(), version, help, settingsButton, github);
        actions.addClassName("pl-topbar-actions");

        add(brand, stats, actions, settingsMenu);
        state.addListener(this, change -> update());
        update();
        updateChoices();
    }

    @Override
    protected void onAttach(AttachEvent event) {
        // no push: the browser asks once a minute, so a new announcement shows up without a click
        event.getUI().setPollInterval(60_000);
        event.getUI().addPollListener(e -> updateMaintenance());
        updateMaintenance();
        // the theme the user chose last time in this browser
        getElement().executeJs("try { return localStorage.getItem('pl-theme') } catch (e) { return null }")
                .then(String.class, value -> setLight("light".equals(value), false));
        // the icon style chosen last time in this browser (the session keeps it too, e.g. after a reload)
        getElement().executeJs("try { return localStorage.getItem('pl-icons') } catch (e) { return null }")
                .then(String.class, value -> {
                    if (value != null) {
                        state.setGamePictures("game".equals(value) && Icons.gamePicturesAvailable());
                        updateChoices();
                    }
                });
        // the help opens by itself on the first visit of a browser (not in the tutorial, it explains itself)
        if (state.isTutorial()) {
            return;
        }
        getElement().executeJs("try { const seen = localStorage.getItem('pl-help-seen'); "
                        + "localStorage.setItem('pl-help-seen', '1'); return !seen } catch (e) { return false }")
                .then(Boolean.class, first -> {
                    if (Boolean.TRUE.equals(first)) {
                        // first visit: the dialog also offers theme + icon style (same as the settings menu)
                        new HelpDialog(state, this).open();
                    }
                });
    }

    private void updateMaintenance() {
        Maintenance.Announcement a = Maintenance.visible();
        if (java.util.Objects.equals(a, shownMaintenance)) {
            return;
        }
        shownMaintenance = a;
        maintenance.setVisible(a != null);
        if (a == null) {
            return;
        }
        String time = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
                .format(a.at().atZone(java.time.ZoneId.systemDefault()));
        maintenance.removeAll();
        Span mark = new Span("!");
        mark.addClassName("pl-maintenance-mark");
        Span countdown = new Span();
        countdown.addClassName("pl-countdown");
        maintenance.add(mark, new Span(a.message() + " in"), countdown);
        maintenance.getElement().setAttribute("title", a.message() + ": PioneerLab restarts at " + time
                + " (server time). Your worlds are saved, just load the page again after it.");
        // the countdown runs in the browser (time left, so a wrong clock on the pc does not matter)
        long leftMs = java.time.Duration.between(java.time.Instant.now(), a.at()).toMillis();
        maintenance.getElement().executeJs("const el = this; clearInterval(el._plTimer); const end = Date.now() + $0;"
                + "const tick = () => { const s = Math.max(0, Math.round((end - Date.now()) / 1000));"
                + " const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60;"
                + " const text = (h > 0 ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(x).padStart(2, '0');"
                + " const c = el.querySelector('.pl-countdown'); if (c) { c.textContent = text; } };"
                + "tick(); el._plTimer = setInterval(tick, 1000);", leftMs);
        if (leftMs < 15 * 60_000) {
            Notifications.warning(a.message() + " in " + Math.max(1, leftMs / 60_000)
                    + " minutes: your worlds are saved, load the page again after it");
        }
    }

    boolean isLight() {
        return light;
    }

    void setLight(boolean light, boolean remember) {
        this.light = light;
        String scheme = light ? "light" : "dark";
        UI.getCurrent().getPage().executeJs("""
                const html = document.documentElement;
                html.classList.toggle('pl-light', $0 === 'light');
                html.setAttribute('theme', $0);
                html.style.colorScheme = $0;
                if ($1) { try { localStorage.setItem('pl-theme', $0) } catch (e) {} }
                """, scheme, remember);
        updateChoices();
    }

    // ---------- Settings menu ----------

    // small menu below the settings button: theme + icon style, each as two buttons side by side
    private Popover settingsMenu() {
        Popover popover = new Popover();
        popover.setTarget(settingsButton);
        popover.setPosition(PopoverPosition.BOTTOM_END);
        popover.addThemeVariants(PopoverVariant.LUMO_ARROW);
        popover.setAriaLabel("Settings");
        popover.addClassName("pl-settings-popover");

        darkChoice.addClickListener(e -> setLight(false, true));
        lightChoice.addClickListener(e -> setLight(true, true));

        boolean available = Icons.gamePicturesAvailable();
        drawnChoice.setIcon(preview(Icons.drawnUrl(Resource.IRON_PLATE)));
        drawnChoice.getElement().setAttribute("title", "Simple drawn icons");
        drawnChoice.addClickListener(e -> setGamePictures(false));
        // without the game pictures on the server the preview would be a broken image
        gameChoice.setIcon(preview(available ? "icons/official/resources/" + Resource.IRON_PLATE.name() + ".png"
                : Icons.drawnUrl(Resource.IRON_PLATE)));
        gameChoice.setEnabled(available);
        gameChoice.getElement().setAttribute("title", available
                ? "Item icons and building pictures from Satisfactory"
                : "The game pictures are not installed on this server");
        gameChoice.addClickListener(e -> setGamePictures(true));

        Span hint = new Span(available
                ? "Game: item icons and building pictures from Satisfactory (© Coffee Stain Studios)."
                : "Game pictures are not installed on this server.");
        hint.addClassName("pl-settings-hint");
        Span saved = new Span("Saved in this browser.");
        saved.addClassName("pl-settings-hint");

        Span title = new Span("Settings");
        title.addClassName("pl-settings-title");
        Div menu = new Div(title,
                setting("Theme", darkChoice, lightChoice),
                setting("Icons", gameChoice, drawnChoice), hint, saved);
        menu.addClassName("pl-settings");
        popover.add(menu);
        return popover;
    }

    private static Div setting(String label, Button first, Button second) {
        Span name = new Span(label);
        name.addClassName("pl-settings-label");
        for (Button b : new Button[] {first, second}) {
            b.addClassName("pl-seg");
            b.addThemeVariants(ButtonVariant.LUMO_SMALL);
        }
        Div choices = new Div(first, second);
        choices.addClassName("pl-seg-group");
        Div row = new Div(name, choices);
        row.addClassName("pl-settings-row");
        return row;
    }

    // the iron plate in one style (fixed, it does not follow the current style)
    private static Component preview(String url) {
        com.vaadin.flow.component.html.Image image = new com.vaadin.flow.component.html.Image(url, "");
        image.setWidth("20px");
        image.setHeight("20px");
        image.addClassName("pl-res-icon");
        return image;
    }

    void setGamePictures(boolean game) {
        state.setGamePictures(game);
        getElement().executeJs("try { localStorage.setItem('pl-icons', $0) } catch (e) {}", game ? "game" : "drawn");
        updateChoices();
    }

    private void updateChoices() {
        darkChoice.getElement().getClassList().set("pl-seg-active", !light);
        lightChoice.getElement().getClassList().set("pl-seg-active", light);
        drawnChoice.getElement().getClassList().set("pl-seg-active", !state.isGamePictures());
        gameChoice.getElement().getClassList().set("pl-seg-active", state.isGamePictures());
    }

    // the pioneers in the session as colored dots (own one first)
    private void updateMembers() {
        members.removeAll();
        PlanSession session = state.getPlan();
        java.util.List<PlanSession.Member> list = new java.util.ArrayList<>(session.getMembers());
        list.sort(java.util.Comparator.comparing(m -> m != state.getMember()));
        for (PlanSession.Member m : list) {
            Span dot = new Span(PlanTogetherDialog.initials(m.getName()));
            dot.addClassName("pl-member-dot");
            dot.getStyle().set("background", m.getColor());
            dot.getElement().setAttribute("title", m.getName() + (m == state.getMember() ? " (you)" : ""));
            members.add(dot);
        }
        plan.setText("Session");
    }

    private void update() {
        undo.setEnabled(state.canUndo());
        redo.setEnabled(state.canRedo());
        FactorySave save = state.getSave();
        GameSettings settings = save.getSettings();
        worldName.setText(save.getName() == null || save.getName().isBlank() ? "Unnamed world" : save.getName());
        if (state.isPlanTogether()) {
            // the world menu shows the name of the session's world as it was seen last
            worlds.touchTogether(worlds.profile(Owner.key()), state.getPlan().getId(), worldName.getText());
        }

        float used = 0;
        float made = 0;
        int buildingCount = 0;
        for (Factory factory : save.getFactories()) {
            used += Math.abs(factory.getPowerConsumption(settings));
            made += factory.getPowerProduction(settings);
            buildingCount += factory.getMachines().stream().mapToInt(m -> m.getQuantity()).sum();
        }
        float total = made - used;
        balance.setText((total > 0 ? "+" : "") + Format.power(total));
        balance.getElement().getClassList().set("pl-negative", total < -0.001f);
        balance.getElement().getClassList().set("pl-positive", total > 0.001f);
        consumption.setText(Format.power(used));
        production.setText(Format.power(made));
        factories.setText(String.valueOf(save.getFactories().size()));
        buildings.setText(String.valueOf(buildingCount));
        alternates.setText(switch (settings.getAltRecipes()) {
            case NONE -> "Off";
            case ALL -> "All";
            case SELECTED -> settings.getSelectedAltRecipes().size() + " picked";
        });
    }

    private static Span stat() {
        Span value = new Span();
        value.addClassName("pl-topbar-value");
        return value;
    }

    private static Component labeled(VaadinIcon icon, String label, Span value) {
        Span name = new Span(label);
        name.addClassName("pl-topbar-label");
        Div stat = new Div(icon.create(), name, value);
        stat.addClassName("pl-topbar-stat");
        // the label is hidden on narrow screens, the tooltip still says what it is
        stat.getElement().setAttribute("title", label);
        return stat;
    }

    private static Span separator() {
        Span separator = new Span();
        separator.addClassName("pl-topbar-sep");
        return separator;
    }

}
