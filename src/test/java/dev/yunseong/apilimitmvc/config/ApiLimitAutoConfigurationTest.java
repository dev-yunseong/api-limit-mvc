package dev.yunseong.apilimitmvc.config;

import dev.yunseong.apilimitmvc.domain.ClientIpResolver;
import dev.yunseong.apilimitmvc.domain.HeaderClientIpResolver;
import dev.yunseong.apilimitmvc.domain.RemoteAddressClientIpResolver;
import dev.yunseong.apilimitmvc.filter.ApiLimitFilter;
import dev.yunseong.apilimitmvc.storage.InMemoryRateLimitStorage;
import dev.yunseong.apilimitmvc.storage.RateLimitStorage;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class ApiLimitAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ApiLimitAutoConfiguration.class));

    @Test
    void usesInMemoryStorageByDefault() {
        runner.run(context -> assertThat(context).getBean(RateLimitStorage.class)
                .isInstanceOf(InMemoryRateLimitStorage.class));
    }

    @Test
    void customStorageReplacesTheDefaultInTheFilter() {
        runner.withUserConfiguration(CustomStorageConfig.class).run(context -> {
            assertThat(context).hasSingleBean(RateLimitStorage.class)
                    .doesNotHaveBean(InMemoryRateLimitStorage.class);
            ApiLimitFilter filter = context.getBean(ApiLimitFilter.class);
            assertThat(ReflectionTestUtils.getField(filter, "rateLimitStorage"))
                    .isSameAs(context.getBean("customStorage"));
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomStorageConfig {
        @Bean
        RateLimitStorage<Object> customStorage() {
            return (key, limit, duration) -> false;
        }
    }

    @Test
    void defaultsToTheSocketAddressSoExistingSetupsAreUnchanged() {
        runner.run(context -> assertThat(context).getBean(ClientIpResolver.class)
                .isInstanceOf(RemoteAddressClientIpResolver.class));
    }

    @Test
    void aConfiguredHeaderSwitchesTheResolver() {
        runner.withPropertyValues("api-limit.client-ip-header=CF-Connecting-IP")
                .run(context -> {
                    assertThat(context).getBean(ClientIpResolver.class)
                            .isInstanceOf(HeaderClientIpResolver.class);
                    assertThat(context.getBean(HeaderClientIpResolver.class).getHeaderName())
                            .isEqualTo("CF-Connecting-IP");
                });
    }

    @Test
    void aBlankHeaderIsTreatedAsUnset() {
        runner.withPropertyValues("api-limit.client-ip-header=")
                .run(context -> assertThat(context).getBean(ClientIpResolver.class)
                        .isInstanceOf(RemoteAddressClientIpResolver.class));
    }

    @Test
    void anApplicationSuppliedResolverWins() {
        runner.withPropertyValues("api-limit.client-ip-header=CF-Connecting-IP")
                .withUserConfiguration(CustomResolverConfig.class)
                .run(context -> assertThat(context).getBean(ClientIpResolver.class)
                        .isSameAs(CustomResolverConfig.CUSTOM));
    }

    @Test
    void yamlRulesStillBuildTheFilter() {
        runner.withPropertyValues(
                        "api-limit.rules[0].path=/api/**",
                        "api-limit.rules[0].limit=5",
                        "api-limit.rules[0].duration=1d",
                        "api-limit.rules[0].factor=IP")
                .run(context -> assertThat(context).hasSingleBean(ApiLimitFilter.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomResolverConfig {
        static final ClientIpResolver CUSTOM = request -> "fixed";

        @Bean
        ClientIpResolver clientIpResolver() {
            return CUSTOM;
        }
    }
}
