package dev.yunseong.apilimitmvc.domain;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IPFactorTest {

    private static final String EDGE_IP = "172.71.18.5";

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    private static MockHttpServletRequest request(String headerValue) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anything");
        request.setRemoteAddr(EDGE_IP);
        if (headerValue != null) {
            request.addHeader("CF-Connecting-IP", headerValue);
        }
        return request;
    }

    @Test
    void withoutAResolverItCountsAgainstTheSocketAddress() {
        assertThat(new IPFactor().getKey(request("203.0.113.42"), response)).isEqualTo(EDGE_IP);
    }

    @Test
    void withAResolverItCountsAgainstWhateverTheResolverReturns() {
        IPFactor factor = new IPFactor(new HeaderClientIpResolver("CF-Connecting-IP"));

        assertThat(factor.getKey(request("203.0.113.42"), response)).isEqualTo("203.0.113.42");
    }

    @Test
    void separateVisitorsBehindOneProxyGetSeparateKeys() {
        IPFactor factor = new IPFactor(new HeaderClientIpResolver("CF-Connecting-IP"));

        String first = factor.getKey(request("203.0.113.42"), response);
        String second = factor.getKey(request("198.51.100.7"), response);

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void rejectsANullResolver() {
        assertThatThrownBy(() -> new IPFactor(null)).isInstanceOf(NullPointerException.class);
    }
}
