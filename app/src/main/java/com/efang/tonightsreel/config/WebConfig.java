package com.efang.tonightsreel.config;

import com.efang.tonightsreel.web.UploadRateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final UploadRateLimitInterceptor uploadLimit;

    public WebConfig(UploadRateLimitInterceptor uploadLimit) {
        this.uploadLimit = uploadLimit;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(uploadLimit);
    }
}
