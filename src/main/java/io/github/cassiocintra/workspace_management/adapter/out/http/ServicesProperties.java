package io.github.cassiocintra.workspace_management.adapter.out.http;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties(prefix = "services")
public record ServicesProperties(URI msAuthUrl, URI featureFlagsUrl, Duration timeout) {}
