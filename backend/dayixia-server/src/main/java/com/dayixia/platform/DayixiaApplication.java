package com.dayixia.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 应用启动类。
 * 扫描范围固定为 com.dayixia，覆盖 common / ai / user / server 各模块的组件；
 * 配置绑定类由 {@link ConfigurationPropertiesScan} 统一注册，业务模块不再逐个声明。
 */
@SpringBootApplication(scanBasePackages = "com.dayixia")
@ConfigurationPropertiesScan("com.dayixia")
public class DayixiaApplication {

    public static void main(String[] args) {
        SpringApplication.run(DayixiaApplication.class, args);
    }
}
