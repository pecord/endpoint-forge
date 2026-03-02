package com.endpointsecurity.pipeline.config;

import com.endpointsecurity.pipeline.api.dto.response.EndpointSummaryResponse;
import com.endpointsecurity.pipeline.api.dto.response.FleetSummaryResponse;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile({"api", "default"})
public class CacheConfig {

    @Bean
    public SummaryCaches summaryCaches() {
        Cache<String, EndpointSummaryResponse> endpointCache = Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(Duration.ofSeconds(30))
                .build();
        Cache<String, FleetSummaryResponse> fleetCache = Caffeine.newBuilder()
                .maximumSize(1)
                .expireAfterWrite(Duration.ofSeconds(30))
                .build();
        return new SummaryCaches(endpointCache, fleetCache);
    }
}
