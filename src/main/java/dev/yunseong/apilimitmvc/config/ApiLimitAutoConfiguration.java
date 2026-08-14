package dev.yunseong.apilimitmvc.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import dev.yunseong.apilimitmvc.domain.ClientIpResolver;
import dev.yunseong.apilimitmvc.domain.HeaderClientIpResolver;
import dev.yunseong.apilimitmvc.domain.LimitRule;
import dev.yunseong.apilimitmvc.domain.RemoteAddressClientIpResolver;
import dev.yunseong.apilimitmvc.filter.ApiLimitFilter;
import dev.yunseong.apilimitmvc.storage.InMemoryRateLimitStorage;
import dev.yunseong.apilimitmvc.storage.RateLimitStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(ApiLimitProperties.class)
@EnableScheduling
@RequiredArgsConstructor
public class ApiLimitAutoConfiguration {

    private final ApiLimitProperties properties;

    @Bean
    @ConditionalOnMissingBean
    public RateLimitStorage<Object> rateLimitStorage() {
        log.info("Creating InMemoryRateLimitStorage bean");
        return new InMemoryRateLimitStorage<>();
    }

    /**
     * Backs off entirely when the application defines its own, which is the
     * supported way to derive the visitor address from something this library
     * does not model.
     */
    @Bean
    @ConditionalOnMissingBean
    public ClientIpResolver clientIpResolver() {
        String header = properties.getClientIpHeader();
        if (header == null || header.isBlank()) {
            log.info("Rate limiting by IP counts against the socket address");
            return new RemoteAddressClientIpResolver();
        }
        log.info("Rate limiting by IP counts against the '{}' header, falling back to the socket "
                + "address when it is absent or not an IP literal. Only safe while the origin "
                + "refuses requests that bypass the proxy.", header);
        return new HeaderClientIpResolver(header);
    }

    @Bean
    @ConditionalOnMissingBean
    public ApiLimitFilter apiLimitFilter(
            ObjectProvider<LimitRule<?>> ruleProvider,
            RateLimitStorage<Object> storage,
            ClientIpResolver clientIpResolver
    ) {
        log.info("Creating ApiLimitFilter bean");

        List<LimitRule<?>> yamlRules = properties.getRules().stream()
                .map(rule -> rule.toDomain(clientIpResolver))
                .collect(Collectors.toList());

        List<LimitRule<?>> customRules = ruleProvider.orderedStream().toList();

        List<LimitRule<?>> allRules = Stream.concat(yamlRules.stream(), customRules.stream())
                .collect(Collectors.toList());

        log.info("Total {} rules loaded (YAML: {}, Custom: {})",
                allRules.size(), yamlRules.size(), customRules.size());

        return new ApiLimitFilter(allRules, storage);
    }
}
