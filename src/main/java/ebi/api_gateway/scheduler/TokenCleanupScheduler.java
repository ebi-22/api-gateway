package ebi.api_gateway.scheduler;

import ebi.api_gateway.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Scheduled job to purge expired and revoked refresh tokens.
 *
 * Without this, the refresh_tokens table grows unbounded.
 * Runs daily at 02:00 UTC with random jitter to spread load across multiple instances.
 * The job is idempotent — safe to re-run.
 *
 * PRODUCTION NOTE: In multi-instance deployments, all nodes will execute this job.
 * Consider using ShedLock or database-level advisory locks to ensure only one node
 * runs the cleanup at a time, or accept redundant execution (idempotent design).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCleanupScheduler {

    private final RefreshTokenRepository refreshTokenRepository;
    private final Random random = new Random();

    /**
     * Delete all refresh tokens that are either expired or explicitly revoked.
     * Runs daily at 02:00 UTC + random jitter (0-10 minutes).
     *
     * Jitter prevents thundering herd problem when multiple instances run simultaneously,
     * spreading database load over a 10-minute window instead of a single second.
     */
    @Scheduled(cron = "0 0 2 * * *", zone = "UTC")
    @Transactional
    public void purgeExpiredAndRevokedTokens() {
        try {
            // Random jitter: 0-10 minutes
            int jitterMs = random.nextInt((int) TimeUnit.MINUTES.toMillis(10));
            if (jitterMs > 0) {
                log.debug("TokenCleanupScheduler: applying jitter of {}ms", jitterMs);
                Thread.sleep(jitterMs);
            }

            log.info("TokenCleanupScheduler: starting expired/revoked token purge");
            int deleted = refreshTokenRepository.deleteExpiredAndRevoked();
            log.info("TokenCleanupScheduler: purged {} token(s)", deleted);
        } catch (InterruptedException e) {
            log.warn("TokenCleanupScheduler: interrupted during jitter sleep");
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("TokenCleanupScheduler: purge failed — {}", e.getMessage(), e);
            // Do not rethrow — scheduler failures must not crash the application context
        }
    }
}
