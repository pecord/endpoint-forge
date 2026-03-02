package com.endpointsecurity.pipeline.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Nullable;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Profile({"api", "default"})
@SuppressWarnings("PMD.ExcessiveImports") // Integrates bucket4j, Lettuce, Spring, Servlet, and Micrometer
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitingFilter.class);
    private static final String KEY_PREFIX = "rate-limit:";
    private static final int MAX_BUCKETS = 10_000;

    @Nullable
    private final ProxyManager<byte[]> proxyManager;

    private final Counter rejectedCounter;

    private final Supplier<BucketConfiguration> configSupplier;

    private final Map<String, Bucket> localBuckets = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
            return size() > MAX_BUCKETS;
        }
    });

    public RateLimitingFilter(
            @Nullable LettuceConnectionFactory connectionFactory,
            MeterRegistry meterRegistry,
            @Value("${app.security.rate-limit.requests-per-minute:60}") int requestsPerMinute) {
        this.configSupplier = () -> BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(requestsPerMinute)
                        .refillGreedy(requestsPerMinute, Duration.ofMinutes(1))
                        .build())
                .build();
        this.proxyManager = buildProxyManager(connectionFactory);
        this.rejectedCounter = meterRegistry.counter("api.rate_limit.rejected");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String clientIp = resolveClientIp(request);
        Bucket bucket = resolveBucket(clientIp);

        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
        } else {
            rejectedCounter.increment();
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter()
                    .write(
                            "{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Try again later.\"}");
        }
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            // Leftmost value is the original client IP (set by the first trusted proxy)
            String firstIp = xff.split(",", -1)[0].trim();
            if (!firstIp.isEmpty()) {
                return firstIp;
            }
        }
        return request.getRemoteAddr();
    }

    private Bucket resolveBucket(String clientIp) {
        if (proxyManager != null) {
            try {
                byte[] key = (KEY_PREFIX + clientIp).getBytes(StandardCharsets.UTF_8);
                return proxyManager.builder().build(key, configSupplier);
            } catch (Exception e) {
                log.warn("Redis rate-limit lookup failed, falling back to local bucket: {}", e.getMessage());
            }
        }
        return localBuckets.computeIfAbsent(clientIp, k -> createLocalBucket());
    }

    private Bucket createLocalBucket() {
        return Bucket.builder()
                .addLimit(configSupplier.get().getBandwidths()[0])
                .build();
    }

    @Nullable
    @SuppressWarnings("PMD.CloseResource") // Connection lifecycle is tied to the application lifecycle
    private static ProxyManager<byte[]> buildProxyManager(@Nullable LettuceConnectionFactory connectionFactory) {
        if (connectionFactory == null) {
            log.info("No LettuceConnectionFactory available — rate limiting will use local buckets only");
            return null;
        }
        try {
            Object nativeClient = connectionFactory.getNativeClient();
            if (!(nativeClient instanceof RedisClient redisClient)) {
                log.warn(
                        "Native Redis client is not a Lettuce RedisClient (got {}), falling back to local buckets",
                        nativeClient != null ? nativeClient.getClass().getSimpleName() : "null");
                return null;
            }
            StatefulRedisConnection<byte[], byte[]> connection = redisClient.connect(ByteArrayCodec.INSTANCE);
            return io.github.bucket4j.redis.lettuce.Bucket4jLettuce.casBasedBuilder(connection)
                    .expirationAfterWrite(
                            ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofMinutes(2)))
                    .build();
        } catch (Exception e) {
            log.warn("Failed to build Redis-backed rate limiter, falling back to local buckets: {}", e.getMessage());
            return null;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/swagger-ui") || path.startsWith("/api-docs") || path.startsWith("/actuator");
    }
}
