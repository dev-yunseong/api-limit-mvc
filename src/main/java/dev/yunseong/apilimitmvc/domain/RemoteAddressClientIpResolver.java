package dev.yunseong.apilimitmvc.domain;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Reads the socket peer, which is the visitor only when nothing sits between the
 * client and this application — or when a proxy in front of it is recognised as
 * trusted by {@code server.forward-headers-strategy}, so the platform has already
 * rewritten the address.
 *
 * <p>The default, because it is the one choice that cannot be spoofed. When a
 * proxy is not recognised as trusted — Tomcat's {@code RemoteIpValve} matches
 * private ranges only, so any public-IP CDN is not — use
 * {@link HeaderClientIpResolver} instead.
 */
public class RemoteAddressClientIpResolver implements ClientIpResolver {

    @Override
    public String resolve(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
