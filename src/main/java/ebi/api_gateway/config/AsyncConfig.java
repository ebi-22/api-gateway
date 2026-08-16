package ebi.api_gateway.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables async execution (@Async) used by AuditLogService
 * and scheduling support for future background jobs.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {
}
