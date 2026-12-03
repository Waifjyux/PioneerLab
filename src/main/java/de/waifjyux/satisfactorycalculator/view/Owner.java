package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinSession;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorlds;
import jakarta.servlet.http.Cookie;

/**
 * The key that makes this browser the owner of its private worlds (no account, no password). Kept in the browser twice:
 * cookie {@code pl-owner} (sent with the page request, so "/" knows the worlds before anything is drawn) and
 * localStorage {@code pl-owner} (browsers cap cookies at about 400 days, worlds are kept two years: the page puts a lost
 * cookie back). The server only stores the hash of the key ({@link PrivateWorlds}). Made the first time it is needed
 * (first change of a world, first Plan together session), refreshed on every visit.
 */
final class Owner {

    static final String NAME = "pl-owner";
    private static final String ATTRIBUTE = "pl-owner-key";
    // what browsers allow at most (Chrome: 400 days), renewed on every visit
    private static final int MAX_AGE = 400 * 24 * 3600;

    private Owner() {
    }

    // the key of this browser, null if it has none (yet)
    static String key() {
        VaadinSession session = VaadinSession.getCurrent();
        String key = session == null ? null : (String) session.getAttribute(ATTRIBUTE);
        if (key != null) {
            return key;
        }
        VaadinRequest request = VaadinRequest.getCurrent();
        Cookie[] cookies = request == null ? null : request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                String found = NAME.equals(cookie.getName()) ? PrivateWorlds.cleanKey(cookie.getValue()) : null;
                if (found != null) {
                    if (session != null) {
                        session.setAttribute(ATTRIBUTE, found);
                    }
                    return found;
                }
            }
        }
        return null;
    }

    // the key of this browser, a new one if it has none
    static String ensure() {
        String key = key();
        if (key == null) {
            key = PrivateWorlds.newKey();
            use(key);
        }
        return key;
    }

    // this browser uses the key from now on (new one, a code from another browser, a replaced one)
    static void use(String key) {
        VaadinSession.getCurrent().setAttribute(ATTRIBUTE, key);
        store(UI.getCurrent(), key);
    }

    // cookie + localStorage (again, for another 400 days)
    private static void store(UI ui, String key) {
        if (ui == null) {
            return;
        }
        ui.getPage().executeJs("""
                try { localStorage.setItem($0, $1) } catch (e) {}
                document.cookie = $0 + '=' + $1 + '; Max-Age=' + $2 + '; Path=/; SameSite=Lax'
                    + (location.protocol === 'https:' ? '; Secure' : '');
                """, NAME, key, MAX_AGE);
    }

    // on every page: the key is renewed in the browser; a key only in localStorage (cookie expired / deleted) is taken
    // again, then found runs (the page should be loaded again, it was drawn without the worlds)
    static void refresh(UI ui, Runnable found) {
        String known = key();
        if (known != null) {
            store(ui, known);
            return;
        }
        ui.getPage().executeJs("try { return localStorage.getItem($0) } catch (e) { return null }", NAME)
                .then(String.class, stored -> {
                    String key = PrivateWorlds.cleanKey(stored);
                    if (key != null && key() == null) {
                        VaadinSession.getCurrent().setAttribute(ATTRIBUTE, key);
                        store(ui, key);
                        found.run();
                    }
                });
    }

}
