package com.resume_analyzer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * Executor for AI scoring tasks
     */
    @Bean(name = "aiExecutor")
    public Executor aiExecutor() {

        ThreadPoolTaskExecutor executor =
                new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(4);        // safe baseline
        executor.setMaxPoolSize(8);         // limit concurrency
        executor.setQueueCapacity(50);      // prevent overload
        executor.setThreadNamePrefix("AI-Scoring-");

        executor.initialize();
        return executor;
    }
}