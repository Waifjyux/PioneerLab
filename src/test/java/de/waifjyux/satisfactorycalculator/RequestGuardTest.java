package de.waifjyux.satisfactorycalculator;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class RequestGuardTest {

    private static MockHttpServletRequest get(String path, String query) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setQueryString(query);
        request.setRemoteAddr("10.0.0.1");
        return request;
    }

    @Test
    void picturesScriptsAndStylesAreNotCounted() {
        assertTrue(RequestGuard.isStatic(get("/icons/official/resources/IRON_PLATE.png", null)));
        assertTrue(RequestGuard.isStatic(get("/VAADIN/build/index.js", null)));
        assertTrue(RequestGuard.isStatic(get("/styles.css", null)));
        assertFalse(RequestGuard.isStatic(get("/", null)));
        assertFalse(RequestGuard.isStatic(get("/0e7c4d2a-1111-2222-3333-444444444444", null)));
        // Vaadin requests (actions) always count
        assertFalse(RequestGuard.isStatic(get("/", "v-r=uidl&v-uiId=0")));
        MockHttpServletRequest post = new MockHttpServletRequest("POST", "/icons/x.png");
        assertFalse(RequestGuard.isStatic(post));
    }

    // a fresh tab with game pictures loads 150+ pictures at once: none of them may get 429 (broken icons)
    @Test
    void aFreshTabWithAllPicturesIsNotLimited() throws Exception {
        RequestGuard guard = new RequestGuard(4096, 20);
        for (int i = 0; i < 300; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            guard.doFilter(get("/icons/official/resources/R" + i + ".png", null), response, new MockFilterChain());
            assertEquals(200, response.getStatus(), "picture " + i);
        }
        // actions are still limited (burst 60)
        int limited = 0;
        for (int i = 0; i < 100; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            guard.doFilter(get("/", "v-r=uidl"), response, new MockFilterChain());
            limited += response.getStatus() == 429 ? 1 : 0;
        }
        assertTrue(limited > 30, "limited " + limited);
    }

}
