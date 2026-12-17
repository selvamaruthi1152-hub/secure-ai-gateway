package com.securegateway.ratelimit;

import java.util.List;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;

    private static final DefaultRedisScript<String> RATE_LIMIT_SCRIPT;

    static {
        RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();

        RATE_LIMIT_SCRIPT.setScriptText("""
            -- Use Redis time so multiple gateway instances share one clock.
            local redisTime = redis.call('TIME')
            local now = tonumber(redisTime[1]) * 1000
                + math.floor(tonumber(redisTime[2]) / 1000)

            local shortWindow = tonumber(ARGV[1])
            local longWindow = tonumber(ARGV[2])
            local shortLimit = tonumber(ARGV[3])
            local longLimit = tonumber(ARGV[4])
            local token = ARGV[5]

            local shortCutoff = now - shortWindow
            local longCutoff = now - longWindow

            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[1],
                '-inf',
                shortCutoff
            )

            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[2],
                '-inf',
                longCutoff
            )

            local shortCount = redis.call('ZCARD', KEYS[1])
            local longCount = redis.call('ZCARD', KEYS[2])

            -- Check the 1-second limit first.
            if shortCount >= shortLimit then

                local oldest = redis.call(
                    'ZRANGE',
                    KEYS[1],
                    0,
                    0,
                    'WITHSCORES'
                )

                local retryMillis = shortWindow

                if oldest[2] then
                    retryMillis = shortWindow -
                        (now - tonumber(oldest[2]))
                end

                return '0:' ..
                    math.max(0, longLimit - longCount) .. ':' ..
                    math.max(0, shortLimit - shortCount) .. ':' ..
                    math.max(1, math.ceil(retryMillis)) ..
                    ':short'
            end

            -- Check the sustained window.
            if longCount >= longLimit then

                local oldest = redis.call(
                    'ZRANGE',
                    KEYS[2],
                    0,
                    0,
                    'WITHSCORES'
                )

                local retryMillis = longWindow

                if oldest[2] then
                    retryMillis = longWindow -
                        (now - tonumber(oldest[2]))
                end

                return '0:' ..
                    math.max(0, longLimit - longCount) .. ':' ..
                    math.max(0, shortLimit - shortCount) .. ':' ..
                    math.max(1, math.ceil(retryMillis)) ..
                    ':long'
            end

            -- Both limits have capacity. Record the request in both.
            redis.call('ZADD', KEYS[1], now, token)
            redis.call('ZADD', KEYS[2], now, token)

            redis.call('PEXPIRE', KEYS[1], shortWindow * 2)
            redis.call('PEXPIRE', KEYS[2], longWindow * 2)

            return '1:' ..
                math.max(0, longLimit - longCount - 1) .. ':' ..
                math.max(0, shortLimit - shortCount - 1) ..
                ':0:none'
            """);

        RATE_LIMIT_SCRIPT.setResultType(String.class);
    }

    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public Decision check(
            String tenantId,
            int requestsPerSecond,
            int windowSeconds) {

        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("Tenant ID is required");
        }

        if (requestsPerSecond <= 0 || windowSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Rate limit values must be positive"
            );
        }

        long longLimit = Math.multiplyExact(
                (long) requestsPerSecond,
                windowSeconds
        );

        long shortWindowMillis = 1000L;

        long longWindowMillis = Math.multiplyExact(
                (long) windowSeconds,
                1000L
        );

        String shortKey =
                "gateway:rate-limit:short:" + tenantId;

        String longKey =
                "gateway:rate-limit:long:" + tenantId;

        String result = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                List.of(shortKey, longKey),
                String.valueOf(shortWindowMillis),
                String.valueOf(longWindowMillis),
                String.valueOf(requestsPerSecond),
                String.valueOf(longLimit),
                UUID.randomUUID().toString()
        );

        if (result == null) {
            throw new IllegalStateException(
                    "Redis returned an empty rate-limit result"
            );
        }

        String[] values = result.split(":");

        if (values.length != 5) {
            throw new IllegalStateException(
                    "Redis returned an invalid rate-limit result"
            );
        }

        return new Decision(
                "1".equals(values[0]),
                longLimit,
                Long.parseLong(values[1]),
                Long.parseLong(values[3]),
                windowSeconds,
                requestsPerSecond,
                Long.parseLong(values[2]),
                values[4]
        );
    }

    public record Decision(
            boolean allowed,
            long limit,
            long remaining,
            long retryAfterMillis,
            int windowSeconds,
            int shortLimit,
            long shortRemaining,
            String exceededWindow
    ) {
    }
}
