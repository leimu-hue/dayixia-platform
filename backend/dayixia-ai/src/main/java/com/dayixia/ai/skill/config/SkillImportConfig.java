package com.dayixia.ai.skill.config;

import com.dayixia.ai.skill.importer.GuardedGitHubConnector;
import com.dayixia.ai.skill.importer.RemoteUrlGuard;
import lombok.extern.slf4j.Slf4j;
import org.kohsuke.github.GitHub;
import org.kohsuke.github.GitHubAbuseLimitHandler;
import org.kohsuke.github.GitHubBuilder;
import org.kohsuke.github.GitHubRateLimitHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.http.HttpClient;

/**
 * 技能导入装配。
 *
 * <p>重定向固定为 {@code NEVER}：每一跳都要重新校验 scheme、主机、端口与解析后的地址，
 * 交给 JDK 自动跟随会绕过 SSRF 校验。
 */
@Slf4j
@Configuration
public class SkillImportConfig {

    @Bean
    public HttpClient skillImportHttpClient(SkillImportProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * GitHub 客户端：地址、配额策略与连接控制集中在这里。
     *
     * <p>配置了 token 就按 token 的配额访问（匿名每小时 60 次，带 token 5000 次）；token 只进
     * {@code Authorization} 头，不进 URL，也不写日志。限流与滥用限制都用 {@code FAIL}：
     * 一次导入只允许失败一次，不在这里休眠等待配额恢复。构建过程不发网络请求，不会阻塞启动。
     */
    @Bean
    public GitHub skillImportGithub(SkillImportProperties properties, RemoteUrlGuard guard) throws IOException {
        if (properties.allowLocalAddress()) {
            log.warn("Skill import accepts loopback and private addresses, dev profile only allowedHosts={}",
                    properties.allowedHosts());
        }
        return githubBuilder(properties, guard).build();
    }

    /**
     * 包内可见：token 是否真的进了请求头，由装配测试直接断言。
     */
    static GitHubBuilder githubBuilder(SkillImportProperties properties, RemoteUrlGuard guard) {
        GitHubBuilder builder = new GitHubBuilder()
                .withEndpoint(properties.githubApiBaseUrl())
                .withRateLimitHandler(GitHubRateLimitHandler.FAIL)
                .withAbuseLimitHandler(GitHubAbuseLimitHandler.FAIL)
                .withConnector(new GuardedGitHubConnector(properties, guard));
        if (!properties.githubToken().isEmpty()) {
            builder.withOAuthToken(properties.githubToken());
        }
        return builder;
    }
}
