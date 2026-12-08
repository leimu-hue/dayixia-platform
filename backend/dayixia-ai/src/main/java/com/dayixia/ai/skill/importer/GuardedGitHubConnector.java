package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import org.jspecify.annotations.NonNull;
import org.kohsuke.github.connector.GitHubConnector;
import org.kohsuke.github.connector.GitHubConnectorRequest;
import org.kohsuke.github.connector.GitHubConnectorResponse;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;

/**
 * 带允许列表校验与超时的 github-api 连接器。
 *
 * <p>连接层只在这里建立：建连前过 {@link RemoteUrlGuard}，并设置连接 / 读取超时与 {@code User-Agent}。
 * 关闭自动重定向——跳转由 github-api 重新发起请求，每一跳都会回到本类重新校验，
 * 与手写下载路径保持同一套 SSRF 校验。
 */
public class GuardedGitHubConnector implements GitHubConnector {

    private final SkillImportProperties properties;
    private final RemoteUrlGuard guard;

    public GuardedGitHubConnector(SkillImportProperties properties, RemoteUrlGuard guard) {
        this.properties = properties;
        this.guard = guard;
    }

    /**
     * 超时时间转毫秒，超出 int 范围按上限截断（{@link HttpURLConnection} 只接受 int）。
     */
    private static int millis(Duration duration) {
        return (int) Math.min(duration.toMillis(), Integer.MAX_VALUE);
    }

    @Override
    public GitHubConnectorResponse send(GitHubConnectorRequest request) throws IOException {
        guard.validate(URI.create(request.url().toString()));
        HttpURLConnection connection = (HttpURLConnection) request.url().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(millis(properties.connectTimeout()));
        connection.setReadTimeout(millis(properties.readTimeout()));
        if (request.header("User-Agent") == null) {
            connection.setRequestProperty("User-Agent", properties.userAgent());
        }
        request.allHeaders().forEach((name, values) -> {
            if (name != null) {
                values.forEach(value -> connection.addRequestProperty(name, value));
            }
        });
        return new ConnectionResponse(request, connection);
    }

    /**
     * 把 {@link HttpURLConnection} 的响应交给 github-api：状态码、响应头与响应体。
     *
     * <p>库自带的适配器是包内可见的，只能用这个最小的响应包装。
     */
    private static final class ConnectionResponse extends GitHubConnectorResponse {

        private final HttpURLConnection connection;

        private ConnectionResponse(GitHubConnectorRequest request, HttpURLConnection connection) throws IOException {
            super(request, connection.getResponseCode(), connection.getHeaderFields());
            this.connection = connection;
        }

        @Override
        public @NonNull InputStream bodyStream() throws IOException {
            InputStream body = statusCode() >= 400 ? connection.getErrorStream() : connection.getInputStream();
            // github-api 默认发送 Accept-Encoding: gzip，HttpURLConnection 不会透明解压；
            // 必须复用父类的解码钩子，否则 gzip 字节会直接交给 Jackson 解析。
            return body == null ? InputStream.nullInputStream() : wrapStream(body);
        }

        @Override
        public void close() {
            connection.disconnect();
        }
    }
}
