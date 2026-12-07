package com.securegateway.concurrency;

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

import com.securegateway.concurrency.ConcurrencyLimitService.AcquireResult;
import com.securegateway.concurrency.ConcurrencyLimitService.Status;

@Testcontainers(disabledWithoutDocker = true)
class ConcurrencyLimitRedisIntegrationTest {

    @Container
    static final GenericContainer<?> redis =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;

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
    void clearTestKeys() {

        redisTemplate.delete(List.of(
                "gateway:concurrency:global",
                "gateway:concurrency:tenant:tenant-a",
                "gateway:concurrency:tenant:tenant-b",
                "gateway:concurrency:tenant:tenant-concurrent"
        ));
    }

    @Test
    void shouldAcquireSlotInRealRedis() {

        ConcurrencyLimitService service =
                new ConcurrencyLimitService(redisTemplate, 2, 1, 600);

        AcquireResult result = service.tryAcquire("tenant-a");

        assertEquals(Status.ACQUIRED, result.status());
        assertNotNull(result.token());

        service.release("tenant-a", result.token());
    }

    @Test
    void shouldEnforceTenantLimitInRealRedis() {

        ConcurrencyLimitService service =
                new ConcurrencyLimitService(redisTemplate, 5, 1, 600);

        AcquireResult first = service.tryAcquire("tenant-a");
        AcquireResult second = service.tryAcquire("tenant-a");

        assertEquals(Status.ACQUIRED, first.status());
        assertEquals(Status.TENANT_LIMIT, second.status());

        service.release("tenant-a", first.token());
    }

    @Test
    void shouldEnforceGlobalLimitAcrossTenants() {

        ConcurrencyLimitService service =
                new ConcurrencyLimitService(redisTemplate, 1, 1, 600);

        AcquireResult first = service.tryAcquire("tenant-a");
        AcquireResult second = service.tryAcquire("tenant-b");

        assertEquals(Status.ACQUIRED, first.status());
        assertEquals(Status.GLOBAL_LIMIT, second.status());

        service.release("tenant-a", first.token());
    }

    @Test
    void shouldAllowNewRequestAfterSlotRelease() {

        ConcurrencyLimitService service =
                new ConcurrencyLimitService(redisTemplate, 1, 1, 600);

        AcquireResult first = service.tryAcquire("tenant-a");

        assertEquals(Status.ACQUIRED, first.status());

        service.release("tenant-a", first.token());

        AcquireResult second = service.tryAcquire("tenant-a");

        assertEquals(Status.ACQUIRED, second.status());

        service.release("tenant-a", second.token());
    }

    @Test
    void shouldCleanExpiredSlots() throws InterruptedException {

        ConcurrencyLimitService service =
                new ConcurrencyLimitService(redisTemplate, 1, 1, 1);

        AcquireResult first = service.tryAcquire("tenant-a");

        assertEquals(Status.ACQUIRED, first.status());

        // Wait until the one-second lease expires.
        Thread.sleep(1300);

        AcquireResult second = service.tryAcquire("tenant-a");

        assertEquals(Status.ACQUIRED, second.status());

        service.release("tenant-a", second.token());
    }

    @Test
    void shouldEnforceGlobalLimitDuringConcurrentRequests()
            throws Exception {

        int threadCount = 10;

        ConcurrencyLimitService service =
                new ConcurrencyLimitService(redisTemplate, 2, 10, 600);

        ExecutorService executor =
                Executors.newFixedThreadPool(threadCount);

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);

        List<String> acquiredTokens = new ArrayList<>();

        try {
            List<Future<AcquireResult>> futures = new ArrayList<>();

            for (int i = 0; i < threadCount; i++) {

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "Concurrent test start timed out"
                        );
                    }

                    return service.tryAcquire("tenant-concurrent");
                }));
            }

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS),
                    "All test threads should be ready"
            );

            start.countDown();

            int acquired = 0;
            int rejected = 0;

            for (Future<AcquireResult> future : futures) {

                AcquireResult result = future.get(10, TimeUnit.SECONDS);

                if (result.status() == Status.ACQUIRED) {
                    acquired++;
                    acquiredTokens.add(result.token());

                } else if (result.status() == Status.GLOBAL_LIMIT) {
                    rejected++;
                }
            }

            assertEquals(2, acquired);
            assertEquals(8, rejected);

        } finally {

            start.countDown();

            // Release slots only after all concurrent requests have finished.
            for (String token : acquiredTokens) {
                service.release("tenant-concurrent", token);
            }

            executor.shutdownNow();
        }
    }

}
