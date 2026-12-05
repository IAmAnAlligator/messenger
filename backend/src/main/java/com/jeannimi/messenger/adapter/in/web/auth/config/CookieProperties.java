package com.jeannimi.messenger.adapter.in.web.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth.cookie")
public record CookieProperties(boolean secure) {}
