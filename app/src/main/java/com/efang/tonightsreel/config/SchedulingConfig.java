package com.efang.tonightsreel.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Off in tests so doesn't affect live
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "fetch.enabled", havingValue = "true")
public class SchedulingConfig {
}
