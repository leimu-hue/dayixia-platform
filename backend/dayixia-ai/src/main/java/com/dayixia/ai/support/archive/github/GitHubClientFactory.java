package com.dayixia.ai.support.archive.github;

import com.dayixia.ai.support.archive.model.ArchiveLimits;
import org.kohsuke.github.GitHub;
import org.kohsuke.github.GitHubAbuseLimitHandler;
import org.kohsuke.github.GitHubBuilder;
import org.kohsuke.github.GitHubRateLimitHandler;

import java.net.URI;
import java.util.function.Consumer;

/**
 * 按访问配置创建 GitHub 客户端构建器。
 */
public final class GitHubClientFactory {

    private GitHubClientFactory() {
    }

    public static GitHubBuilder builder(String apiBaseUrl, String token, ArchiveLimits limits,
                                        Consumer<URI> validateUrl) {
        GitHubBuilder builder = new GitHubBuilder()
                .withEndpoint(apiBaseUrl)
                .withRateLimitHandler(GitHubRateLimitHandler.FAIL)
                .withAbuseLimitHandler(GitHubAbuseLimitHandler.FAIL)
                .withConnector(new GuardedGitHubConnector(limits, validateUrl));
        if (token != null && !token.isBlank()) {
            builder.withOAuthToken(token);
        }
        return builder;
    }
}
