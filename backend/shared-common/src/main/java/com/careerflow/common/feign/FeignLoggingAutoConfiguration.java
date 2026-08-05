package com.careerflow.common.feign;

import feign.Logger;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@AutoConfigureBefore(name = "org.springframework.cloud.openfeign.FeignAutoConfiguration")
@ConditionalOnClass(Logger.class)
@ConditionalOnProperty(prefix = "careerflow.feign.logging", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FeignLoggingAutoConfiguration {

    @Bean
    Logger feignLogger() {
        return new FeignRequestResponseLogger();
    }

    @Bean
    Logger.Level feignLoggerLevel() {
        return Logger.Level.FULL;
    }
}
