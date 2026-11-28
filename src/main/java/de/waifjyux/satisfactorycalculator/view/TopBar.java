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
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

/**
 * Bar at the top: logo, world name, a few stats of the whole world (power, factories, buildings) and the
 * light / dark switch (remembered in the browser).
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
    private final Span worldName = new Span();
    private final Span balance = stat();
    private final Span consumption = stat();
    private final Span production = stat();
    private final Span factories = stat();
    private final Span buildings = stat();
    private final Span alternates = stat();
    private final Button theme = new Button();
    private boolean light;

    TopBar(CalculatorState state) {
        this.state = state;
        addClassName("pl-topbar");

        Span logo = new Span();
        logo.getElement().setProperty("innerHTML", LOGO);
        logo.addClassName("pl-topbar-logo");
        Span title = new Span("PioneerLab");
        title.addClassName("pl-topbar-title");
        worldName.addClassName("pl-topbar-world");
        Div brand = new Div(logo, title, separator(), worldName);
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

        theme.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        theme.addClickListener(e -> setLight(!light, true));

        Anchor github = new Anchor(REPO, VaadinIcon.CODE.create());
        github.setTarget(AnchorTarget.BLANK);
        github.addClassName("pl-topbar-link");
        github.getElement().setAttribute("title", "PioneerLab on GitHub");

        Div actions = new Div(version, theme, github);
        actions.addClassName("pl-topbar-actions");

        add(brand, stats, actions);
        state.addListener(change -> update());
        update();
        updateThemeButton();
    }

    @Override
    protected void onAttach(AttachEvent event) {
        // the theme the user chose last time in this browser
        getElement().executeJs("try { return localStorage.getItem('pl-theme') } catch (e) { return null }")
                .then(String.class, value -> setLight("light".equals(value), false));
    }

    private void setLight(boolean light, boolean remember) {
        this.light = light;
        String scheme = light ? "light" : "dark";
        UI.getCurrent().getPage().executeJs("""
                const html = document.documentElement;
                html.classList.toggle('pl-light', $0 === 'light');
                html.setAttribute('theme', $0);
                html.style.colorScheme = $0;
                if ($1) { try { localStorage.setItem('pl-theme', $0) } catch (e) {} }
                """, scheme, remember);
        updateThemeButton();
    }

    private void updateThemeButton() {
        theme.setIcon(light ? VaadinIcon.MOON_O.create() : VaadinIcon.SUN_O.create());
        theme.setTooltipText(light ? "Dark mode" : "Light mode");
    }

    private void update() {
        FactorySave save = state.getSave();
        GameSettings settings = save.getSettings();
        worldName.setText(save.getName() == null || save.getName().isBlank() ? "Unnamed world" : save.getName());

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
        return stat;
    }

    private static Span separator() {
        Span separator = new Span();
        separator.addClassName("pl-topbar-sep");
        return separator;
    }

}
