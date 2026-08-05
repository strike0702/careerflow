package com.careerflow.common.feign;

import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.context.SecurityContextHolder;

@AutoConfiguration
@ConditionalOnClass({RequestInterceptor.class, SecurityContextHolder.class})
public class FeignAuthAutoConfiguration {

    @Bean
    RequestInterceptor feignAuthInterceptor() {
        return new FeignAuthInterceptor();
    }
}
