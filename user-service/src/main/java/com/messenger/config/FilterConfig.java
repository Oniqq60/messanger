package com.messenger.config;

import com.messenger.filter.RateLimitFilter;
import com.messenger.service.RateLimitService;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FilterConfig {

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilter(
            RateLimitService rateLimitService) {

        RateLimitFilter filter = new RateLimitFilter(rateLimitService);

        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(filter);
        registration.addUrlPatterns("/messenger.user.v1.UserService/*");
        registration.setOrder(1);
        return registration;
    }
}