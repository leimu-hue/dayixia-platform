package com.dayixia.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 应用启动类。
 * 扫描范围固定为 com.dayixia，覆盖 common / ai / user / server 各模块的组件。
 */
@SpringBootApplication(scanBasePackages = "com.dayixia")
public class DayixiaApplication {

    public static void main(String[] args) {
        SpringApplication.run(DayixiaApplication.class, args);
    }
}
