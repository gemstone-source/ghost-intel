package com.sentinel.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the PoC feature-flag properties. Self-contained so the main
 * application class does not need modification.
 */
@Configuration
@EnableConfigurationProperties(PoCFeatureProperties.class)
public class PoCConfig {
}