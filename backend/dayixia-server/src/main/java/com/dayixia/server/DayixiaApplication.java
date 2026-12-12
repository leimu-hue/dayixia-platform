package com.dayixia.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 应用启动类。
 * 扫描范围固定为 com.dayixia，覆盖 common / ai / user / server 各模块的组件；
 * 配置绑定类由 {@link ConfigurationPropertiesScan} 统一注册，业务模块不再逐个声明。
 * 定时任务开关在这里统一打开；任务的触发方式集中在 {@code com.dayixia.server.job}，
 * 业务模块只提供可重复执行的任务方法，不感知调度。
 */
@SpringBootApplication(scanBasePackages = "com.dayixia")
@ConfigurationPropertiesScan("com.dayixia")
@EnableScheduling
public class DayixiaApplication {

    public static void main(String[] args) {
        SpringApplication.run(DayixiaApplication.class, args);
    }
}
