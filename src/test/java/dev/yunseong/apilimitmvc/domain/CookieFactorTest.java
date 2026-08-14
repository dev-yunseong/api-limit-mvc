package dev.yunseong.apilimitmvc.domain;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class CookieFactorTest {

    private static final String COOKIE_NAME = "api_limit";

    private final CookieFactor factor = new CookieFactor();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    private static MockHttpServletRequest request(Cookie... cookies) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anything");
        if (cookies.length > 0) {
            request.setCookies(cookies);
        }
        return request;
    }

    private String issuedCookieValue() {
        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).isNotNull().startsWith(COOKIE_NAME + "=");
        return setCookie.substring((COOKIE_NAME + "=").length(), setCookie.indexOf(';'));
    }

    @Test
    void issuesAKeyWhenTheRequestCarriesNoCookiesAtAll() {
        MockHttpServletRequest request = request();
        // The servlet API returns null rather than an empty array here; reading it
        // unguarded is what used to throw before the caller ever reached a handler.
        assertThat(request.getCookies()).isNull();

        String key = factor.getKey(request, response);

        assertThat(key).isNotBlank();
        assertThat(key).isEqualTo(issuedCookieValue());
    }

    @Test
    void issuesAKeyWhenOtherCookiesArePresentButNotOurs() {
        String key = factor.getKey(request(new Cookie("session", "abc")), response);

        assertThat(key).isNotBlank();
        assertThat(key).isEqualTo(issuedCookieValue());
    }

    @Test
    void reusesAnExistingKeyWithoutReissuingIt() {
        String key = factor.getKey(request(new Cookie(COOKIE_NAME, "existing-value")), response);

        assertThat(key).isEqualTo("existing-value");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    void findsOurCookieAmongOthers() {
        String key = factor.getKey(
                request(new Cookie("session", "abc"), new Cookie(COOKIE_NAME, "existing-value")),
                response);

        assertThat(key).isEqualTo("existing-value");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    void issuesADistinctKeyPerCookielessCaller() {
        String first = factor.getKey(request(), new MockHttpServletResponse());
        String second = factor.getKey(request(), new MockHttpServletResponse());

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void theIssuedCookieIsScopedForCrossSiteUse() {
        factor.getKey(request(), response);

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("Path=/")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=None")
                .contains("Max-Age=86400");
    }
}
