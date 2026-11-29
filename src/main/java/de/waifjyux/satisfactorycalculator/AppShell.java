package de.waifjyux.satisfactorycalculator;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.Inline;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.component.page.TargetElement;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.theme.lumo.Lumo;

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

    static final String TITLE = "PioneerLab – Satisfactory factory planner for first-time pioneers";
    static final String DESCRIPTION = "Free production planner for Satisfactory 1.2, made for beginners: build your "
            + "factories on a grid like in the game, connect machines with belts and see what goes in, what comes out "
            + "and how much power you need. Auto setup plans whole production chains.";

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
                <script type="application/ld+json">
                {"@context": "https://schema.org", "@type": "SoftwareApplication", "name": "PioneerLab",
                 "applicationCategory": "UtilitiesApplication", "operatingSystem": "Web browser",
                 "description": "%2$s", "url": "%3$s/", "image": "%3$s/social-preview.png",
                 "offers": {"@type": "Offer", "price": "0", "priceCurrency": "EUR"},
                 "license": "https://www.gnu.org/licenses/agpl-3.0.html",
                 "codeRepository": "https://github.com/Waifjyux/PioneerLab"}
                </script>
                """.formatted(TITLE, DESCRIPTION, url), Inline.Wrapping.NONE);

        // what crawlers without JavaScript read (hidden for everybody else)
        settings.addInlineWithContents(TargetElement.BODY, Inline.Position.APPEND, """
                <noscript>
                  <h1>PioneerLab – Satisfactory factory planner for first-time pioneers</h1>
                  <p>%1$s</p>
                  <ul>
                    <li>Build like in the game: factories are boxes on a grid, machines snap into cells, belts and pipes
                        with 90 degree corners, belt tiers on hover.</li>
                    <li>Connect first, the recipe follows: link a miner to a smelter and it picks Iron Ingot by itself.</li>
                    <li>Auto balance sets the number of machines and the clock speed, Auto setup builds a whole chain
                        like "40 Modular Frames per minute".</li>
                    <li>Factories together, overview table, overclocking, Somersloops, alternate recipes,
                        power per factory, save as a file, undo / redo.</li>
                    <li>All game data of Satisfactory 1.2 (276 recipes), checked against the game's own Docs file.</li>
                  </ul>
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
