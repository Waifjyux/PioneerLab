package de.waifjyux.satisfactorycalculator;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.Inline;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.component.page.TargetElement;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.theme.lumo.Lumo;
import de.waifjyux.satisfactorycalculator.backend.ui.AppVersion;

/**
 * The html page around the app. Besides styles and favicon it carries everything search engines, link previews
 * (Reddit, Discord, ...) and LLM crawlers need: they mostly do not run JavaScript, so title, description, Open Graph
 * tags, structured data and a short text in &lt;noscript&gt; are in the plain html. The public address comes from
 * the environment variable PIONEERLAB_PUBLIC_URL (default https://pioneer-lab.net).
 */
@StyleSheet(Lumo.STYLESHEET)
@StyleSheet(Lumo.UTILITY_STYLESHEET)
@StyleSheet("styles.css")
@ColorScheme(ColorScheme.Value.DARK)
// Plan together: changes of the others are pushed to the browser right away (websocket)
@Push
public class AppShell implements AppShellConfigurator {

    static final String TITLE = "PioneerLab – Satisfactory factory planner & calculator for first-time pioneers";
    static final String DESCRIPTION = "Free Satisfactory 1.2 calculator and factory planner for beginners: build on a "
            + "grid like in the game, connect machines with belts, splitters and mergers, and let Auto setup plan whole "
            + "production chains and power.";
    // what the app can do, for search engines / LLMs (structured data)
    static final String FEATURES = String.join("\", \"",
            "Factory planner on a grid like in the game, belts and pipes with belt tiers Mk.1-6",
            "The recipe follows from what you connect",
            "Auto setup plans whole production chains for items per minute or megawatts of power",
            "Logistics mode with splitters, mergers, manifolds and a flow simulation like in the game",
            "Byproducts: reuse, process, burn or sink left overs",
            "Overclocking, Somersloops, alternate recipes, Advanced Game Settings",
            "Plan together: edit one world live with friends",
            "Build cost of every factory",
            "All 276 recipes of Satisfactory 1.2, checked against the game's Docs file");

    @Override
    public void configurePage(AppShellSettings settings) {
        String url = publicUrl();
        settings.setPageTitle(TITLE);
        // the logo in the browser tab
        settings.addFavIcon("icon", "icons/favicon.svg", "any");
        settings.addMetaTag("description", DESCRIPTION);
        settings.addMetaTag("theme-color", "#1a1d22");
        settings.addMetaTag("twitter:card", "summary_large_image");
        settings.addMetaTag("twitter:title", TITLE);
        settings.addMetaTag("twitter:description", DESCRIPTION);
        settings.addMetaTag("twitter:image", url + "/social-preview.png");
        settings.addLink("canonical", url + "/");
        settings.addMetaTag("keywords", "Satisfactory calculator, Satisfactory planner, Satisfactory production planner, "
                + "Satisfactory factory planner, Satisfactory 1.2, manifold, splitter, merger, belt tiers, beginner");
        settings.addMetaTag("robots", "index, follow, max-image-preview:large");

        // Open Graph uses property= instead of name=, so it is written as html
        settings.addInlineWithContents(TargetElement.HEAD, Inline.Position.APPEND, """
                <meta property="og:type" content="website">
                <meta property="og:site_name" content="PioneerLab">
                <meta property="og:title" content="%1$s">
                <meta property="og:description" content="%2$s">
                <meta property="og:url" content="%3$s/">
                <meta property="og:image" content="%3$s/social-preview.png">
                <meta property="og:image:width" content="1200">
                <meta property="og:image:height" content="630">
                <meta property="og:image:alt" content="PioneerLab: a Satisfactory factory with miners, smelters, splitters and mergers">
                <link rel="alternate" type="text/plain" title="LLM summary" href="%3$s/llms.txt">
                <script type="application/ld+json">
                {"@context": "https://schema.org", "@graph": [
                 {"@type": "WebSite", "name": "PioneerLab", "url": "%3$s/", "inLanguage": "en"},
                 {"@type": ["SoftwareApplication", "WebApplication"], "name": "PioneerLab",
                  "applicationCategory": "GameApplication", "applicationSubCategory": "Satisfactory production planner",
                  "operatingSystem": "Web browser", "browserRequirements": "Requires JavaScript",
                  "softwareVersion": "%4$s", "inLanguage": "en", "isAccessibleForFree": true,
                  "description": "%2$s", "url": "%3$s/", "image": "%3$s/social-preview.png",
                  "screenshot": ["%3$s/screenshots/logistics-mode.webp", "%3$s/screenshots/simple-mode.webp"],
                  "featureList": ["%5$s"],
                  "about": {"@type": "VideoGame", "name": "Satisfactory", "url": "https://www.satisfactorygame.com/"},
                  "offers": {"@type": "Offer", "price": "0", "priceCurrency": "EUR"},
                  "license": "https://www.gnu.org/licenses/agpl-3.0.html",
                  "author": {"@type": "Person", "name": "Waifjyux", "url": "https://github.com/Waifjyux"},
                  "sameAs": ["https://github.com/Waifjyux/PioneerLab"],
                  "codeRepository": "https://github.com/Waifjyux/PioneerLab"}
                ]}
                </script>
                """.formatted(TITLE, DESCRIPTION, url, AppVersion.CURRENT, FEATURES), Inline.Wrapping.NONE);

        // what crawlers without JavaScript read (hidden for everybody else)
        settings.addInlineWithContents(TargetElement.BODY, Inline.Position.APPEND, """
                <noscript>
                  <h1>PioneerLab – Satisfactory factory planner &amp; calculator for first-time pioneers</h1>
                  <p>%1$s</p>
                  <ul>
                    <li>Build like in the game: factories are boxes on a grid, machines snap into cells, belts and pipes
                        with 90 degree corners, belt tiers (Mk.1-6) on hover.</li>
                    <li>Connect first, the recipe follows: link a miner to a smelter and it picks Iron Ingot by itself.</li>
                    <li>Auto setup plans a whole production chain like "10 Reinforced Iron Plates per minute" or
                        "750 MW of power", Auto balance sets the number of machines and the clock speed.</li>
                    <li>Logistics mode: splitters, mergers, manifolds and pipe junctions, simulated like in the game
                        (belts too small, lines backing up).</li>
                    <li>Left overs and byproducts: reuse, process, burn or sink them.</li>
                    <li>Plan together: build one world with your friends live.</li>
                    <li>Factories linked together, overview table, overclocking, Somersloops, alternate recipes,
                        power per factory, build cost, save as a file, undo / redo.</li>
                    <li>All game data of Satisfactory 1.2 (276 recipes), checked against the game's own Docs file.</li>
                  </ul>
                  <p><a href="guide.html">How PioneerLab works – a guide for beginners</a></p>
                  <p>PioneerLab needs JavaScript. It is free, open source (AGPL-3.0) and a fan project:
                     <a href="https://github.com/Waifjyux/PioneerLab">github.com/Waifjyux/PioneerLab</a> –
                     <a href="privacy">Privacy</a> – <a href="legal-notice">Legal notice</a></p>
                </noscript>
                """.formatted(DESCRIPTION), Inline.Wrapping.NONE);
    }

    // where the site is reachable (canonical / preview links), without a / at the end
    static String publicUrl() {
        String url = System.getenv("PIONEERLAB_PUBLIC_URL");
        if (url == null || url.isBlank()) {
            url = "https://pioneer-lab.net";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

}
