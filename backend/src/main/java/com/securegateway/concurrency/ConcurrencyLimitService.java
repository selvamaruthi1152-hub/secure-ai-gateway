package com.securegateway.concurrency;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class ConcurrencyLimitService {

    private static final DefaultRedisScript<Long> ACQUIRE_SCRIPT;
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT;

    static {
        ACQUIRE_SCRIPT = new DefaultRedisScript<>();

        ACQUIRE_SCRIPT.setScriptText("""
            -- Use Redis time so multiple gateway instances share one clock.
            local redisTime = redis.call('TIME')
            local now = tonumber(redisTime[1]) * 1000
                + math.floor(tonumber(redisTime[2]) / 1000)

            local leaseMillis = tonumber(ARGV[1])
            local expiry = now + leaseMillis

            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now)
            redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)

            local globalCount = redis.call('ZCARD', KEYS[1])
            local tenantCount = redis.call('ZCARD', KEYS[2])

            if globalCount >= tonumber(ARGV[2]) then
                return 0
            end

            if tenantCount >= tonumber(ARGV[3]) then
                return -1
            end

            redis.call('ZADD', KEYS[1], expiry, ARGV[4])
            redis.call('ZADD', KEYS[2], expiry, ARGV[4])

            redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[5]))
            redis.call('PEXPIRE', KEYS[2], tonumber(ARGV[5]))

            return 1
            """);

        ACQUIRE_SCRIPT.setResultType(Long.class);

        RELEASE_SCRIPT = new DefaultRedisScript<>();

        RELEASE_SCRIPT.setScriptText("""
            redis.call('ZREM', KEYS[1], ARGV[1])
            redis.call('ZREM', KEYS[2], ARGV[1])

            if redis.call('ZCARD', KEYS[1]) == 0 then
                redis.call('DEL', KEYS[1])
            end

            if redis.call('ZCARD', KEYS[2]) == 0 then
                redis.call('DEL', KEYS[2])
            end

            return 1
            """);

        RELEASE_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final int globalLimit;
    private final int tenantLimit;
    private final int leaseSeconds;

    public ConcurrencyLimitService(
            StringRedisTemplate redisTemplate,
            @Value("${gateway.concurrency.global-limit:2}") int globalLimit,
            @Value("${gateway.concurrency.tenant-limit:1}") int tenantLimit,
            @Value("${gateway.concurrency.lease-seconds:600}") int leaseSeconds) {

        if (globalLimit <= 0 || tenantLimit <= 0 || leaseSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Concurrency limits must be positive"
            );
        }

        this.redisTemplate = redisTemplate;
        this.globalLimit = globalLimit;
        this.tenantLimit = tenantLimit;
        this.leaseSeconds = leaseSeconds;
    }

    public AcquireResult tryAcquire(String tenantId) {

        String globalKey = "gateway:concurrency:global";
        String tenantKey = "gateway:concurrency:tenant:" + tenantId;

        String token = UUID.randomUUID().toString();

        long keyTtl = leaseSeconds * 2000L;

        Long result = redisTemplate.execute(
                ACQUIRE_SCRIPT,
                List.of(globalKey, tenantKey),
                String.valueOf(leaseSeconds * 1000L),
                String.valueOf(globalLimit),
                String.valueOf(tenantLimit),
                token,
                String.valueOf(keyTtl)
        );

        if (result == null) {
            throw new IllegalStateException(
                    "Redis returned an empty concurrency result"
            );
        }

        if (result == 1L) {
            return new AcquireResult(Status.ACQUIRED, token);
        }

        if (result == -1L) {
            return new AcquireResult(Status.TENANT_LIMIT, null);
        }

        return new AcquireResult(Status.GLOBAL_LIMIT, null);
    }

    public void release(String tenantId, String token) {

        if (token == null || token.isBlank()) {
            return;
        }

        String globalKey = "gateway:concurrency:global";
        String tenantKey = "gateway:concurrency:tenant:" + tenantId;

        redisTemplate.execute(
                RELEASE_SCRIPT,
                List.of(globalKey, tenantKey),
                token
        );
    }

    public enum Status {
        ACQUIRED,
        TENANT_LIMIT,
        GLOBAL_LIMIT
    }

    public record AcquireResult(Status status, String token) {
    }
}
