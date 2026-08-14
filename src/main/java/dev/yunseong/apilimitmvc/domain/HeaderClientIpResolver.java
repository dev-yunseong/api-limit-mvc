package dev.yunseong.apilimitmvc.domain;

import java.util.Objects;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Reads the visitor address from a request header — {@code CF-Connecting-IP}
 * behind Cloudflare, {@code X-Real-IP} behind a hand-rolled nginx, and so on.
 *
 * <p><strong>Only safe when the origin refuses traffic that did not come through
 * the proxy.</strong> The proxy overwrites whatever the client sent, so the
 * header is trustworthy on that path and forgeable on every other one; anyone who
 * can reach the origin directly can otherwise pick their own bucket and bypass
 * the limit entirely. That is why no header is trusted unless the application
 * names one.
 *
 * <p>A value that is not an IP literal is ignored in favour of the socket
 * address, which keeps a forged host name out of the storage key.
 */
public class HeaderClientIpResolver implements ClientIpResolver {

    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    /** Host names can not contain ':', so a match here is always an IPv6 literal. */
    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f:.]+");

    private final String headerName;

    public HeaderClientIpResolver(String headerName) {
        Objects.requireNonNull(headerName, "headerName must not be null");
        if (headerName.isBlank()) {
            throw new IllegalArgumentException("headerName must not be blank");
        }
        this.headerName = headerName;
    }

    public String getHeaderName() {
        return headerName;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        String forwarded = request.getHeader(headerName);
        return isIpLiteral(forwarded) ? forwarded.trim() : request.getRemoteAddr();
    }

    /** Package-private: the guard is what bounds a forged header, so it is tested directly. */
    static boolean isIpLiteral(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        return trimmed.indexOf(':') >= 0 ? IPV6.matcher(trimmed).matches() : IPV4.matcher(trimmed).matches();
    }
}
