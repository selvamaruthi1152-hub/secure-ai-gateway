package com.securegateway.ratelimit;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@Testcontainers(disabledWithoutDocker = true)
class RateLimitRedisIntegrationTest {

    @Container
    static final GenericContainer<?> redis =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;

    private RateLimitService rateLimitService;

    @BeforeAll
    static void startRedisConnection() {

        connectionFactory = new LettuceConnectionFactory(
                redis.getHost(),
                redis.getMappedPort(6379)
        );

        connectionFactory.afterPropertiesSet();

        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
    }

    @AfterAll
    static void closeRedisConnection() {

        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @BeforeEach
    void prepareTest() {

        rateLimitService = new RateLimitService(redisTemplate);

        redisTemplate.delete(List.of(
                "gateway:rate-limit:short:tenant-a",
                "gateway:rate-limit:long:tenant-a",
                "gateway:rate-limit:short:tenant-b",
                "gateway:rate-limit:long:tenant-b",
                "gateway:rate-limit:short:tenant-concurrent",
                "gateway:rate-limit:long:tenant-concurrent",
                "gateway:rate-limit:short:tenant-sustained",
                "gateway:rate-limit:long:tenant-sustained",
                "gateway:rate-limit:short:tenant-recovery",
                "gateway:rate-limit:long:tenant-recovery"
        ));
    }

    @Test
    void shouldAllowTenRequestsAndRejectEleventhRequest() {

        RateLimitService.Decision lastAllowed = null;

        for (int i = 0; i < 10; i++) {
            lastAllowed = rateLimitService.check("tenant-a", 10, 60);

            assertTrue(
                    lastAllowed.allowed(),
                    "The first ten requests should be allowed"
            );
        }

        assertNotNull(lastAllowed);
        assertEquals(590, lastAllowed.remaining());
        assertEquals(0, lastAllowed.shortRemaining());

        RateLimitService.Decision rejected =
                rateLimitService.check("tenant-a", 10, 60);

        assertFalse(rejected.allowed());
        assertEquals("short", rejected.exceededWindow());
        assertEquals(0, rejected.shortRemaining());
        assertTrue(rejected.retryAfterMillis() > 0);
    }

    @Test
    void shouldAllowRequestsAfterShortWindowExpires()
            throws InterruptedException {

        for (int i = 0; i < 10; i++) {
            assertTrue(
                    rateLimitService.check("tenant-recovery", 10, 60)
                            .allowed()
            );
        }

        RateLimitService.Decision rejected =
                rateLimitService.check("tenant-recovery", 10, 60);

        assertFalse(rejected.allowed());

        // Wait for the one-second rolling window to expire.
        Thread.sleep(1200);

        RateLimitService.Decision recovered =
                rateLimitService.check("tenant-recovery", 10, 60);

        assertTrue(
                recovered.allowed(),
                "A request should be allowed after the short window expires"
        );
    }

    @Test
    void shouldEnforceSustainedLimitInRealRedis() {

        String longKey =
                "gateway:rate-limit:long:tenant-sustained";

        long now = System.currentTimeMillis();

        // Seed 600 recent entries directly into the isolated test Redis.
        for (int i = 0; i < 600; i++) {

            redisTemplate.opsForZSet().add(
                    longKey,
                    "test-request-" + i,
                    now
            );
        }

        RateLimitService.Decision decision =
                rateLimitService.check("tenant-sustained", 10, 60);

        assertFalse(decision.allowed());
        assertEquals("long", decision.exceededWindow());
        assertEquals(0, decision.remaining());
        assertTrue(decision.retryAfterMillis() > 0);
    }

    @Test
    void shouldKeepTenantRateLimitsIndependent() {

        for (int i = 0; i < 10; i++) {

            assertTrue(
                    rateLimitService.check("tenant-a", 10, 60).allowed()
            );
        }

        RateLimitService.Decision tenantA =
                rateLimitService.check("tenant-a", 10, 60);

        RateLimitService.Decision tenantB =
                rateLimitService.check("tenant-b", 10, 60);

        assertFalse(tenantA.allowed());
        assertEquals("short", tenantA.exceededWindow());

        assertTrue(
                tenantB.allowed(),
                "Tenant B should have an independent quota"
        );
    }

    @Test
    void shouldEnforceShortLimitDuringConcurrentRequests()
            throws Exception {

        int threadCount = 12;

        ExecutorService executor =
                Executors.newFixedThreadPool(threadCount);

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);

        try {

            List<Future<RateLimitService.Decision>> futures =
                    new ArrayList<>();

            for (int i = 0; i < threadCount; i++) {

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "Concurrent test start timed out"
                        );
                    }

                    return rateLimitService.check(
                            "tenant-concurrent",
                            1,
                            60
                    );
                }));
            }

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS),
                    "All test threads should be ready"
            );

            start.countDown();

            int allowed = 0;
            int rejected = 0;

            for (Future<RateLimitService.Decision> future : futures) {

                RateLimitService.Decision decision =
                        future.get(10, TimeUnit.SECONDS);

                if (decision.allowed()) {
                    allowed++;
                } else if ("short".equals(decision.exceededWindow())) {
                    rejected++;
                }
            }

            assertEquals(
                    1,
                    allowed,
                    "Only one simultaneous request should be allowed"
            );

            assertEquals(
                    11,
                    rejected,
                    "The other eleven requests should be rejected"
            );

        } finally {

            start.countDown();
            executor.shutdownNow();
        }
    }
}
