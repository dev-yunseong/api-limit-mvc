package dev.yunseong.apilimitmvc.domain;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HeaderClientIpResolverTest {

    private static final String HEADER = "CF-Connecting-IP";
    private static final String EDGE_IP = "172.71.18.5";

    private final HeaderClientIpResolver resolver = new HeaderClientIpResolver(HEADER);

    private static MockHttpServletRequest request(String headerValue) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anything");
        request.setRemoteAddr(EDGE_IP);
        if (headerValue != null) {
            request.addHeader(HEADER, headerValue);
        }
        return request;
    }

    @Test
    void prefersTheAddressTheProxyForwards() {
        assertThat(resolver.resolve(request("203.0.113.42"))).isEqualTo("203.0.113.42");
    }

    @Test
    void keepsIpv6VisitorsIntact() {
        assertThat(resolver.resolve(request("2001:db8::1"))).isEqualTo("2001:db8::1");
        assertThat(resolver.resolve(request("::ffff:1.2.3.4"))).isEqualTo("::ffff:1.2.3.4");
    }

    @Test
    void trimsSurroundingWhitespace() {
        assertThat(resolver.resolve(request(" 203.0.113.42 "))).isEqualTo("203.0.113.42");
    }

    @Test
    void fallsBackToTheSocketAddressWithoutTheHeader() {
        assertThat(resolver.resolve(request(null))).isEqualTo(EDGE_IP);
    }

    @Test
    void fallsBackWhenTheHeaderIsBlank() {
        assertThat(resolver.resolve(request(""))).isEqualTo(EDGE_IP);
        assertThat(resolver.resolve(request("   "))).isEqualTo(EDGE_IP);
    }

    @Test
    void fallsBackWhenTheHeaderIsNotAnAddress() {
        // A forged header must not become the storage key verbatim.
        assertThat(resolver.resolve(request("attacker.example.com"))).isEqualTo(EDGE_IP);
        assertThat(resolver.resolve(request("203.0.113.42, 198.51.100.7"))).isEqualTo(EDGE_IP);
        assertThat(resolver.resolve(request("x".repeat(500)))).isEqualTo(EDGE_IP);
    }

    @Test
    void readsTheHeaderCaseInsensitively() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anything");
        request.setRemoteAddr(EDGE_IP);
        request.addHeader("cf-connecting-ip", "203.0.113.42");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.42");
    }

    @Test
    void rejectsAnUnusableHeaderName() {
        assertThatThrownBy(() -> new HeaderClientIpResolver(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new HeaderClientIpResolver("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void isIpLiteral_AcceptsAddressesAndRejectsEverythingElse() {
        assertThat(HeaderClientIpResolver.isIpLiteral("8.8.8.8")).isTrue();
        assertThat(HeaderClientIpResolver.isIpLiteral("203.0.113.42")).isTrue();
        assertThat(HeaderClientIpResolver.isIpLiteral("2001:db8::1")).isTrue();

        assertThat(HeaderClientIpResolver.isIpLiteral("attacker.example.com")).isFalse();
        assertThat(HeaderClientIpResolver.isIpLiteral("localhost")).isFalse();
        assertThat(HeaderClientIpResolver.isIpLiteral("1.2.3.4.example.com")).isFalse();
        assertThat(HeaderClientIpResolver.isIpLiteral("")).isFalse();
        assertThat(HeaderClientIpResolver.isIpLiteral(null)).isFalse();
    }
}
