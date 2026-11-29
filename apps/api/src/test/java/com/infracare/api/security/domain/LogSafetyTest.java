package com.infracare.api.security.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.api.security.persistence.AppUserRepository;
import com.infracare.contracts.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class LogSafetyTest {

    @Test
    void authenticationFailureNeverLogsRawPassword() {
        Logger rootLogger = (Logger) LoggerFactory.getLogger("com.infracare");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        rootLogger.addAppender(appender);

        try {
            AppUserRepository repo = mock(AppUserRepository.class);
            BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
            AuditService auditService = mock(AuditService.class);
            String secretAttempt = "VerySecretAttemptPassword987!";
            AppUserEntity user =
                    new AppUserEntity(
                            UUID.randomUUID(),
                            "e.eng",
                            encoder.encode("ActualPassword!"),
                            "Evan",
                            "e.eng@infracare.local",
                            Role.ENGINEER,
                            true,
                            Instant.now());
            when(repo.findByUsernameIgnoreCase("e.eng")).thenReturn(Optional.of(user));
            when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            UserService userService =
                    new UserService(
                            repo,
                            encoder,
                            auditService,
                            Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC));

            assertThatThrownBy(() -> userService.authenticate("e.eng", secretAttempt))
                    .isInstanceOf(DomainException.class);

            for (ILoggingEvent ev : appender.list) {
                assertThat(ev.getFormattedMessage()).doesNotContain(secretAttempt);
            }
        } finally {
            rootLogger.detachAppender(appender);
        }
    }
}
