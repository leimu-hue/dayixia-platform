package com.dayixia.fileresource.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;

@ConfigurationProperties(prefix = "dayixia.file-resource")
public record FileResourceProperties(
        String storeType,
        Local local,
        Cleanup cleanup,
        Duration writingTimeout) {

    public FileResourceProperties {
        storeType = storeType == null || storeType.isBlank() ? "LOCAL" : storeType.trim().toUpperCase();
        local = local == null ? new Local(null) : local;
        cleanup = cleanup == null ? new Cleanup(null, null, null, null) : cleanup;
        writingTimeout = writingTimeout == null || writingTimeout.isZero() || writingTimeout.isNegative()
                ? Duration.ofMinutes(10) : writingTimeout;
        if (!"LOCAL".equals(storeType)) {
            throw new IllegalArgumentException("Only LOCAL file resource storage is supported");
        }
    }

    public record Local(String root) {
        public Local {
            root = root == null || root.isBlank() ? "./data/file-resources" : root.trim();
        }

        public Path rootPath() {
            return Path.of(root).toAbsolutePath().normalize();
        }
    }

    public record Cleanup(Boolean enabled, Integer batchSize, Duration initialBackoff, Duration maxBackoff) {
        public Cleanup {
            enabled = enabled == null || enabled;
            batchSize = batchSize == null || batchSize < 1 ? 100 : Math.min(batchSize, 1000);
            initialBackoff = initialBackoff == null || initialBackoff.isNegative() || initialBackoff.isZero()
                    ? Duration.ofMinutes(1) : initialBackoff;
            maxBackoff = maxBackoff == null || maxBackoff.compareTo(initialBackoff) < 0
                    ? Duration.ofHours(6) : maxBackoff;
        }
    }
}
