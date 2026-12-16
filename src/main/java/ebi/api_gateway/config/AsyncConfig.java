package ebi.api_gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Enables scheduled jobs and the executor that writes audit logs.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

    public static final String AUDIT_EXECUTOR = "auditExecutor";

    /**
     * The queue is bounded so a slow database cannot exhaust memory. When it is full the
     * request thread writes the entry itself, which slows traffic but loses no audit records.
     */
    @Bean(AUDIT_EXECUTOR)
    public ThreadPoolTaskExecutor auditExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("audit-");
        // Leaves most of the connection pool to request handling
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(5_000);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        return executor;
    }
}
