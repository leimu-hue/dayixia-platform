package com.dayixia.fileresource.persistence;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@MapperScan("com.dayixia.fileresource.mapper")
public class FileResourcePersistenceConfig {
}
