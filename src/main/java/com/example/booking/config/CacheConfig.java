package com.example.booking.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@EnableCaching
@Configuration
public class CacheConfig {

    public static final String COURSE_LIST = "courseList";              //课程表
    public static final String COURSE_DETAIL = "courseDetail";          //课程详情
    public static final String USER_STATUS = "userStatus";              //用户状态

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(Duration.ofSeconds(60)));

        manager.registerCustomCache(COURSE_DETAIL, Caffeine.newBuilder()
                .maximumSize(1000)
                .expireAfterWrite(Duration.ofSeconds(10)).build());

        manager.registerCustomCache(USER_STATUS,
                Caffeine.newBuilder().maximumSize(2000).expireAfterWrite(Duration.ofSeconds(10)).build());

        return manager;
    }
}
