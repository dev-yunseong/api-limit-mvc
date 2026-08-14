package dev.yunseong.apilimitmvc.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import dev.yunseong.apilimitmvc.domain.ClientIpResolver;
import dev.yunseong.apilimitmvc.domain.CookieFactor;
import dev.yunseong.apilimitmvc.domain.IPFactor;
import dev.yunseong.apilimitmvc.domain.Factor;
import dev.yunseong.apilimitmvc.domain.LimitRule;
import lombok.Getter;
import lombok.Setter;

@ConfigurationProperties("api-limit")
public class ApiLimitProperties {

    @Getter
    private List<Rule> rules = new ArrayList<>();

    /**
     * Header carrying the visitor address, for {@code factor: IP} behind a proxy
     * the platform does not treat as trusted. Unset means the socket peer is used.
     * Only set it when the origin refuses traffic that bypasses the proxy — any
     * named header is forgeable by a direct caller.
     */
    @Getter
    @Setter
    private String clientIpHeader;

    record Rule(
            String path,
            Integer limit,         // 허용 횟수
            Duration duration,    // 기간 (예: 1m, 1h)
            LimitFactor factor  // 제한 기준 (IP, HEADER 등)
    ) {

        public LimitRule<?> toDomain(ClientIpResolver clientIpResolver) {
            return new LimitRule<>(path, limit, duration, factor.toFactor(clientIpResolver));
        }
    }

    enum LimitFactor {
        IP,
        COOKIE;

        /**
         * Built per rule rather than held on the constant: the IP factor needs the
         * application's resolver, which does not exist yet when the enum loads.
         */
        Factor<?> toFactor(ClientIpResolver clientIpResolver) {
            return switch (this) {
                case IP -> new IPFactor(clientIpResolver);
                case COOKIE -> new CookieFactor();
            };
        }
    }
}
