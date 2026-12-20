package com.dayixia.server.config;

import com.dayixia.server.enums.DbDialect;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 有界项目导入线程池：非 SQLite 方言核心/最大 2 线程，SQLite 降为单线程避免占用单写锁。
 */
@Configuration
public class ProjectImportExecutorConfig {

    private static final int DEFAULT_THREADS = 2;
    private static final int SQLITE_THREADS = 1;
    private static final int QUEUE_CAPACITY = 100;
    private static final int AWAIT_TERMINATION_SECONDS = 30;

    /**
     * 构造按方言调整并发度的项目导入线程池 Bean。
     *
     * @param dialect 数据库方言
     * @return 项目导入线程池
     */
    @Bean(name = "projectImportExecutor")
    public ThreadPoolTaskExecutor projectImportExecutor(DbDialect dialect) {
        return createExecutor(dialect);
    }

    /**
     * 构造线程池，供测试直接验证方言参数。
     *
     * @param dialect 数据库方言
     * @return 项目导入线程池
     */
    public ThreadPoolTaskExecutor createExecutor(DbDialect dialect) {
        int threads = dialect == DbDialect.SQLITE ? SQLITE_THREADS : DEFAULT_THREADS;
        return build(threads);
    }

    private ThreadPoolTaskExecutor build(int threads) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix("project-import-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);
        executor.initialize();
        return executor;
    }
}
