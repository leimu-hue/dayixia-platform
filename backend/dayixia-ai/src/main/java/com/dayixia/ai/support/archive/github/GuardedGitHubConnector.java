package com.dayixia.ai.support.archive.github;

import com.dayixia.ai.support.archive.model.ArchiveLimits;
import org.jspecify.annotations.NonNull;
import org.kohsuke.github.connector.GitHubConnector;
import org.kohsuke.github.connector.GitHubConnectorRequest;
import org.kohsuke.github.connector.GitHubConnectorResponse;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * 在建立 GitHub 连接前校验目标地址，并限制连接行为。
 */
final class GuardedGitHubConnector implements GitHubConnector {

    private final ArchiveLimits limits;
    private final Consumer<URI> validateUrl;

    GuardedGitHubConnector(ArchiveLimits limits, Consumer<URI> validateUrl) {
        this.limits = limits;
        this.validateUrl = validateUrl;
    }

    @Override
    public GitHubConnectorResponse send(GitHubConnectorRequest request) throws IOException {
        validateUrl.accept(URI.create(request.url().toString()));
        HttpURLConnection connection = (HttpURLConnection) request.url().openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(timeoutMillis(limits.connectTimeout()));
            connection.setReadTimeout(timeoutMillis(limits.readTimeout()));
            if (request.header("User-Agent") == null) {
                connection.setRequestProperty("User-Agent", limits.userAgent());
            }
            request.allHeaders().forEach((name, values) -> {
                if (name != null) {
                    values.forEach(value -> connection.addRequestProperty(name, value));
                }
            });
            return new Response(request, connection);
        } catch (IOException | RuntimeException e) {
            connection.disconnect();
            throw e;
        }
    }

    private static int timeoutMillis(Duration duration) {
        long maxTimeout = Integer.MAX_VALUE;
        if (duration.compareTo(Duration.ofMillis(maxTimeout)) >= 0) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.max(1, duration.toMillis());
    }

    private static final class Response extends GitHubConnectorResponse {

        private final HttpURLConnection connection;

        private Response(GitHubConnectorRequest request, HttpURLConnection connection) throws IOException {
            super(request, connection.getResponseCode(), connection.getHeaderFields());
            this.connection = connection;
        }

        @Override
        public @NonNull InputStream bodyStream() throws IOException {
            InputStream body = statusCode() >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return body == null ? InputStream.nullInputStream() : wrapStream(body);
        }

        @Override
        public void close() {
            connection.disconnect();
        }
    }
}
