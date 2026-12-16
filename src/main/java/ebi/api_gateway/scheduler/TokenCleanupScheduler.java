package ebi.api_gateway.scheduler;

import ebi.api_gateway.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purges expired refresh tokens so the table does not grow without bound.
 * Idempotent: if several instances run it at once, the later ones find nothing to delete.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCleanupScheduler {

    private final RefreshTokenRepository refreshTokenRepository;

    /** Failures are logged by Spring's scheduler and the job runs again at the next trigger. */
    @Scheduled(cron = "${jwt.cleanup-cron:0 0 2 * * *}", zone = "UTC")
    @Transactional
    public void purgeExpiredTokens() {
        log.info("Purged {} expired refresh token(s)", refreshTokenRepository.deleteExpired());
    }
}
