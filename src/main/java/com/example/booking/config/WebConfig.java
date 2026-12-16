package com.example.booking.config;

import com.example.booking.interceptor.AuthInterceptor;
import com.example.booking.interceptor.TraceIdInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
//    要用构造器注入，下面两个是必须的
    private final TraceIdInterceptor traceIdInterceptor;
    private final AuthInterceptor authInterceptor;

    public WebConfig(TraceIdInterceptor traceIdInterceptor, AuthInterceptor authInterceptor) {
        this.traceIdInterceptor = traceIdInterceptor;
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
//        先添加Traceid，全拦
        registry.addInterceptor(traceIdInterceptor)
                .addPathPatterns("/**");
//        添加一个拦截器，然后默认全拦截，后面是白名单
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/auth/register", "/auth/login", "/auth/refresh", "/health", "/health/**", "/error");
    }
}

