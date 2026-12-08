package com.dayixia.ai.skill.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;

/**
 * 技能导入装配。
 *
 * <p>重定向固定为 {@code NEVER}：每一跳都要重新校验 scheme、主机、端口与解析后的地址，
 * 交给 JDK 自动跟随会绕过 SSRF 校验。
 */
@Configuration
public class SkillImportConfig {

    @Bean
    public HttpClient skillImportHttpClient(SkillImportProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }
}
