package com.efang.tonightsreel.config;

import com.efang.tonightsreel.core.TmdbClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TmdbConfig {

    // No disk cache on the server, the films table is the cache
    @Bean
    TmdbClient tmdbClient(@Value("${tmdb.token}") String token, @Value("${tmdb.base-url}") String base) {
        return new TmdbClient(token, null, base);
    }
}
