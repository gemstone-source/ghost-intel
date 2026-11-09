package com.sentinel.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the CVE feature-flag properties. Self-contained so the main
 * application class does not need modification.
 */
@Configuration
@EnableConfigurationProperties(CveFeatureProperties.class)
public class CveConfig {
}