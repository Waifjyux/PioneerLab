package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Value;

/**
 * Privacy policy and legal notice (Impressum). The operator data comes from application.properties
 * (pioneerlab.legal.*, overridable by environment variables, e.g. PIONEERLAB_LEGAL_NAME). Without a name the legal
 * notice says that there is none (private, non-commercial fan project).
 */
final class LegalPages {

    static final String REPO = "https://github.com/Waifjyux/PioneerLab";

    private LegalPages() {
    }

    static boolean has(String value) {
        return value != null && !value.isBlank();
    }

    static Div page(String title) {
        Div page = new Div(new H1(title));
        page.addClassName("pl-legal");
        Anchor back = new Anchor("", "← Back to PioneerLab");
        back.addClassName("pl-legal-back");
        page.addComponentAsFirst(back);
        return page;
    }

    @Route("privacy")
    @PageTitle("Privacy – PioneerLab")
    public static class PrivacyView extends Div {

        public PrivacyView(@Value("${pioneerlab.legal.name:}") String name,
                           @Value("${pioneerlab.legal.address:}") String address,
                           @Value("${pioneerlab.legal.email:}") String email,
                           @Value("${pioneerlab.legal.hoster:}") String hoster,
                           @Value("${pioneerlab.legal.log-days:7}") int logDays) {
            setSizeFull();
            addClassName("pl-legal-scroll");
            Div page = page("Privacy policy (Datenschutzerklärung)");
            page.add(new H2("Who is responsible"));
            if (has(name)) {
                page.add(new Paragraph(name + (has(address) ? ", " + address : "") + (has(email) ? " – " + email : "")));
            } else {
                page.add(new Paragraph("The operator of this site. Contact: an issue on " + REPO + "."));
            }

            page.add(new H2("In short"));
            page.add(new Paragraph("PioneerLab is a free, non-commercial fan project. There are no accounts, no tracking, "
                    + "no analytics, no ads and no content from other servers: everything (also fonts and pictures) "
                    + "comes from this server."));

            page.add(new H2("When you open the site"));
            page.add(new Paragraph("To deliver the page, the server " + (has(hoster) ? "(hosted by " + hoster + ") " : "")
                    + "technically has to process your IP address, the time and the requested address, and your browser "
                    + "sends its name / version. This can be written to the log of the web server and is deleted after "
                    + logDays + " days at the latest. It is only used to run the site and to find errors or attacks. "
                    + "Legal basis: Art. 6 (1) (f) GDPR (legitimate interest in running the site securely)."));

            page.add(new H2("While you build"));
            page.add(new Paragraph("While the page is open, a technically necessary session cookie (JSESSIONID) "
                    + "connects your browser to the server. It ends 10 minutes after you leave the site. "
                    + "Legal basis: Art. 6 (1) (f) GDPR and § 25 (2) TDDDG (necessary for the service you asked for)."));

            page.add(new H2("Your worlds"));
            page.add(new Paragraph("As soon as you change something, your world is stored as a file on this server, so "
                    + "it is still there the next time you come (up to 10 worlds). To know which worlds are yours, your "
                    + "browser gets a random code (cookie and local storage \"pl-owner\"); the server only keeps a "
                    + "fingerprint (hash) of that code together with the list of your worlds and Plan together sessions "
                    + "and their names. There is no account, no name, no e-mail; the code is not linked to your IP "
                    + "address. Whoever has the code can open your worlds, so only give it to your other devices "
                    + "(world menu → Your worlds on another device, where you can also make a new code). A world is "
                    + "deleted two years after it was last opened, or at once when you delete it in the world menu. "
                    + "Legal basis: Art. 6 (1) (b) GDPR and § 25 (2) TDDDG (necessary to keep the worlds you build)."));

            page.add(new H2("Plan together"));
            page.add(new Paragraph("Only if you start or join a \"Plan together\" session: the world of the session, its "
                    + "password (as plain text, so do not use a real password) and the time of the last visit are "
                    + "stored as a file on this server, so everybody with the link and the password can work on it. "
                    + "The names you type in are only shown to the others while you are in the session and are not "
                    + "stored in the file. A session is deleted when nobody logged in to it for half a year (180 days, only opening the link does not count). "
                    + "Legal basis: Art. 6 (1) (b) GDPR (the service you asked for)."));

            page.add(new H2("In your browser"));
            page.add(new Paragraph("Light / dark mode, the icon style and whether you have seen the help are stored in "
                    + "the local storage of your browser. If you keep \"Remember name and password\" checked when you "
                    + "join a Plan together session, your name and the session password are stored there too, so you "
                    + "do not have to type them again (\"Leave and forget\" in the session removes them). They are only "
                    + "sent when you open that session again and can be deleted in the browser settings "
                    + "(§ 25 (2) TDDDG)."));

            page.add(new H2("Links"));
            page.add(new Paragraph("The GitHub link leads to github.com, their privacy policy applies there."));

            page.add(new H2("Your rights"));
            page.add(new Paragraph("You have the right to access, correction, deletion and restriction of your data, to "
                    + "object to the processing (Art. 15–18, 21 GDPR) and to complain to a data protection supervisory "
                    + "authority. Apart from the logs above and Plan together sessions (which contain no names), nothing is stored, so there is usually nothing to hand out."));
            add(page);
        }
    }

    @Route("legal-notice")
    @PageTitle("Legal notice – PioneerLab")
    public static class LegalNoticeView extends Div {

        public LegalNoticeView(@Value("${pioneerlab.legal.name:}") String name,
                               @Value("${pioneerlab.legal.address:}") String address,
                               @Value("${pioneerlab.legal.email:}") String email) {
            setSizeFull();
            addClassName("pl-legal-scroll");
            Div page = page("Legal notice (Impressum)");
            if (has(name)) {
                page.add(new H2("Information according to § 5 DDG"));
                page.add(new Paragraph(name));
                if (has(address)) {
                    page.add(new Paragraph(address));
                }
                if (has(email)) {
                    page.add(new Paragraph("E-mail: " + email));
                }
            } else {
                page.add(new Paragraph("PioneerLab is a private, non-commercial fan project without income or ads. "
                        + "Contact: an issue on " + REPO + "."));
            }
            page.add(new H2("Disclaimer"));
            page.add(new Paragraph("PioneerLab is a fan project and not affiliated with Coffee Stain Studios. "
                    + "Satisfactory is a trademark of Coffee Stain Studios. All values without guarantee."));
            add(page);
        }
    }

}
