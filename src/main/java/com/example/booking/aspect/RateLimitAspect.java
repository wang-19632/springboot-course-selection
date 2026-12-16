package com.example.booking.aspect;


import com.example.booking.annotation.RateLimit;
import com.example.booking.common.TooManyRequestsException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.common.util.concurrent.RateLimiter;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;


@Aspect
@Component
public class RateLimitAspect {

    /**
     * 每"用户 × 资源"一个限流器，10 分钟不活跃回收
     */
    private final Cache<String, RateLimiter> limiters = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterAccess(Duration.ofMinutes(10))
            .build();

    @Around("@annotation(limit)")
    public Object around(@NotNull ProceedingJoinPoint pjp, RateLimit limit) throws Throwable {
        String key = currentKey() + ":" + pjp.getSignature().toShortString();
        RateLimiter limiter = limiters.get(key,
                k -> RateLimiter.create(limit.permitsPerSecond()));
        if (!limiter.tryAcquire()) {
            throw new TooManyRequestsException("操作太频繁，请稍后再试");
        }
        return pjp.proceed();
    }

    /**
     * 优先 userId，取不到用 IP 兜底
     */
    @NotNull
    private String currentKey() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            Object userId = sra.getRequest().getAttribute("userId");
            if (userId != null) {
                return "u:" + userId;
            }
            return "ip:" + sra.getRequest().getRemoteAddr();
        }
        return "unknown";
    }
}
