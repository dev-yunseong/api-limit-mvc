package dev.yunseong.apilimitmvc.domain;

import java.util.Objects;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class IPFactor implements Factor<String> {

    private final ClientIpResolver clientIpResolver;

    /** Counts against the socket peer, which is what this factor has always done. */
    public IPFactor() {
        this(new RemoteAddressClientIpResolver());
    }

    public IPFactor(ClientIpResolver clientIpResolver) {
        this.clientIpResolver = Objects.requireNonNull(clientIpResolver, "clientIpResolver must not be null");
    }

    public String getKey(HttpServletRequest request, HttpServletResponse response) {
        return clientIpResolver.resolve(request);
    }
}
