package com.dayixia.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 应用启动类。
 * 放在根包 com.dayixia.platform 下，便于扫描 common / ai / server 各模块的组件。
 */
@SpringBootApplication
public class DayixiaApplication {

    public static void main(String[] args) {
        SpringApplication.run(DayixiaApplication.class, args);
    }
}
