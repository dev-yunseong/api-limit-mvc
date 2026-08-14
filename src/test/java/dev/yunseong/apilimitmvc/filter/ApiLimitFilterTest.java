package dev.yunseong.apilimitmvc.filter;

import java.time.Duration;
import java.util.List;

import dev.yunseong.apilimitmvc.domain.ClientIpResolver;
import dev.yunseong.apilimitmvc.domain.CookieFactor;
import dev.yunseong.apilimitmvc.domain.HeaderClientIpResolver;
import dev.yunseong.apilimitmvc.domain.IPFactor;
import dev.yunseong.apilimitmvc.domain.LimitRule;
import dev.yunseong.apilimitmvc.storage.InMemoryRateLimitStorage;
import dev.yunseong.apilimitmvc.storage.RateLimitStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The behaviour the library is really judged on: which requests end up sharing a
 * bucket. Everything here goes through the filter rather than the factor, because
 * a per-visitor limit that silently becomes site-wide looks fine at every smaller
 * seam.
 */
class ApiLimitFilterTest {

    private static final String PATH = "/api/public/chat";
    private static final String HEADER = "CF-Connecting-IP";
    private static final String EDGE_IP = "172.71.18.5";

    private final RateLimitStorage<Object> storage = new InMemoryRateLimitStorage<>();

    private static ApiLimitFilter filterWith(ClientIpResolver resolver, int limit, RateLimitStorage<Object> storage) {
        LimitRule<String> rule = new LimitRule<>(PATH, limit, Duration.ofDays(1), new IPFactor(resolver));
        return new ApiLimitFilter(List.of(rule), storage);
    }

    /** A request arriving through a proxy: same socket peer, different forwarded visitor. */
    private static MockHttpServletRequest requestFrom(String visitorIp) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", PATH);
        request.setServletPath(PATH);
        request.setRemoteAddr(EDGE_IP);
        if (visitorIp != null) {
            request.addHeader(HEADER, visitorIp);
        }
        return request;
    }

    private static int send(ApiLimitFilter filter, MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void countsEachForwardedVisitorSeparately() throws Exception {
        ApiLimitFilter filter = filterWith(new HeaderClientIpResolver(HEADER), 1, storage);

        assertThat(send(filter, requestFrom("203.0.113.42"))).isEqualTo(HttpStatus.OK.value());

        // A different visitor behind the same proxy still has their own quota.
        assertThat(send(filter, requestFrom("198.51.100.7"))).isEqualTo(HttpStatus.OK.value());

        // The first visitor has spent theirs.
        assertThat(send(filter, requestFrom("203.0.113.42"))).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void withoutAResolverEveryVisitorBehindTheProxyShareOneQuota() throws Exception {
        // The pre-fix behaviour, pinned so the regression is visible rather than implied.
        ApiLimitFilter filter = filterWith(request -> request.getRemoteAddr(), 1, storage);

        assertThat(send(filter, requestFrom("203.0.113.42"))).isEqualTo(HttpStatus.OK.value());
        assertThat(send(filter, requestFrom("198.51.100.7"))).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void blockedRequestsDoNotReachTheChain() throws Exception {
        ApiLimitFilter filter = filterWith(new HeaderClientIpResolver(HEADER), 1, storage);
        send(filter, requestFrom("203.0.113.42"));

        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(requestFrom("203.0.113.42"), response, chain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void allowedRequestsReachTheChain() throws Exception {
        ApiLimitFilter filter = filterWith(new HeaderClientIpResolver(HEADER), 1, storage);

        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(requestFrom("203.0.113.42"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void requestsOutsideTheRulePathAreNotCounted() throws Exception {
        ApiLimitFilter filter = filterWith(new HeaderClientIpResolver(HEADER), 1, storage);

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/public/other");
            request.setServletPath("/api/public/other");
            request.setRemoteAddr(EDGE_IP);
            request.addHeader(HEADER, "203.0.113.42");

            assertThat(send(filter, request)).isEqualTo(HttpStatus.OK.value());
        }
    }

    @Test
    void aCookielessRequestIsServedRatherThanFailingTheFilter() throws Exception {
        // isAllowed() runs before the chain, so anything thrown while deriving the
        // key escapes the filter and the caller gets a 500 instead of a response.
        LimitRule<String> rule = new LimitRule<>(PATH, 1, Duration.ofDays(1), new CookieFactor());
        ApiLimitFilter filter = new ApiLimitFilter(List.of(rule), storage);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", PATH);
        request.setServletPath(PATH);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNotNull();
    }

    @Test
    void aVisitorWithoutTheHeaderFallsBackToTheSocketAddress() throws Exception {
        ApiLimitFilter filter = filterWith(new HeaderClientIpResolver(HEADER), 1, storage);

        assertThat(send(filter, requestFrom(null))).isEqualTo(HttpStatus.OK.value());
        assertThat(send(filter, requestFrom(null))).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }
}
