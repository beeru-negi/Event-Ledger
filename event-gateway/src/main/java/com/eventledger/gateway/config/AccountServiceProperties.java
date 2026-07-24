package com.eventledger.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "account.service")
public record AccountServiceProperties(
        String baseUrl,
        Duration timeout
) {
}