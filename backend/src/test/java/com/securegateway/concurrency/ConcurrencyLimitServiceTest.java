package com.securegateway.concurrency;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import com.securegateway.concurrency.ConcurrencyLimitService.AcquireResult;
import com.securegateway.concurrency.ConcurrencyLimitService.Status;

class ConcurrencyLimitServiceTest {

    private StringRedisTemplate redisTemplate;
    private ConcurrencyLimitService service;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);

        service = new ConcurrencyLimitService(
                redisTemplate,
                2,
                1,
                600
        );
    }

    @Test
    void shouldAcquireSlotSuccessfully() {

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<Long>>any(),
                ArgumentMatchers.<List<String>>any(),
                ArgumentMatchers.any(Object[].class)
        )).thenReturn(1L);

        AcquireResult result = service.tryAcquire("tenant-1");

        assertEquals(Status.ACQUIRED, result.status());
        assertNotNull(result.token());
        assertFalse(result.token().isBlank());
    }

    @Test
    void shouldRejectWhenTenantLimitReached() {

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<Long>>any(),
                ArgumentMatchers.<List<String>>any(),
                ArgumentMatchers.any(Object[].class)
        )).thenReturn(-1L);

        AcquireResult result = service.tryAcquire("tenant-1");

        assertEquals(Status.TENANT_LIMIT, result.status());
        assertNull(result.token());
    }

    @Test
    void shouldRejectWhenGlobalLimitReached() {

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<Long>>any(),
                ArgumentMatchers.<List<String>>any(),
                ArgumentMatchers.any(Object[].class)
        )).thenReturn(0L);

        AcquireResult result = service.tryAcquire("tenant-1");

        assertEquals(Status.GLOBAL_LIMIT, result.status());
        assertNull(result.token());
    }

    @Test
    void shouldThrowWhenRedisReturnsNull() {

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<Long>>any(),
                ArgumentMatchers.<List<String>>any(),
                ArgumentMatchers.any(Object[].class)
        )).thenReturn(null);

        assertThrows(
                IllegalStateException.class,
                () -> service.tryAcquire("tenant-1")
        );
    }

    @Test
    void shouldReleaseAcquiredSlot() {

        service.release("tenant-1", "test-token");

        verify(redisTemplate).execute(
                ArgumentMatchers.<RedisScript<Long>>any(),
                eq(List.of(
                        "gateway:concurrency:global",
                        "gateway:concurrency:tenant:tenant-1"
                )),
                eq("test-token")
        );
    }

    @Test
    void shouldIgnoreNullReleaseToken() {

        service.release("tenant-1", null);

        verifyNoInteractions(redisTemplate);
    }

    @Test
    void shouldIgnoreBlankReleaseToken() {

        service.release("tenant-1", " ");

        verifyNoInteractions(redisTemplate);
    }

    @Test
    void shouldRejectZeroGlobalLimit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ConcurrencyLimitService(
                        redisTemplate,
                        0,
                        1,
                        600
                )
        );
    }

    @Test
    void shouldRejectZeroTenantLimit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ConcurrencyLimitService(
                        redisTemplate,
                        2,
                        0,
                        600
                )
        );
    }

    @Test
    void shouldRejectZeroLeaseDuration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ConcurrencyLimitService(
                        redisTemplate,
                        2,
                        1,
                        0
                )
        );
    }
}
