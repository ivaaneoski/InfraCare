package com.infracare.api.security.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.api.security.persistence.AppUserRepository;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.Role;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    public static final int MAX_FAILED_LOGINS = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final AppUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final Clock clock;

    public UserService(
            AppUserRepository repository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            Clock clock) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<AppUserEntity> listUsers(Pageable pageable) {
        return repository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public List<AppUserEntity> findAssignableUsers() {
        return repository.findByRoleInAndEnabledTrue(List.of(Role.ENGINEER, Role.LEAD, Role.ADMIN));
    }

    @Transactional(readOnly = true)
    public List<AppUserEntity> findLeadsAndAdmins() {
        return repository.findByRoleInAndEnabledTrue(List.of(Role.LEAD, Role.ADMIN));
    }

    @Transactional(readOnly = true)
    public AppUserEntity requireById(UUID id) {
        return repository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "USER_NOT_FOUND",
                                        "User not found: " + id));
    }

    @Transactional(readOnly = true)
    public Optional<AppUserEntity> findByUsername(String username) {
        return repository.findByUsernameIgnoreCase(username);
    }

    @Transactional
    public AppUserEntity createUser(
            String username,
            String rawPassword,
            String displayName,
            String email,
            Role role,
            String actorUsername) {
        String cleanUsername = username.trim();
        if (repository.findByUsernameIgnoreCase(cleanUsername).isPresent()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "USERNAME_EXISTS",
                    "Username already exists: " + cleanUsername);
        }
        Instant now = clock.instant();
        AppUserEntity user =
                new AppUserEntity(
                        UUID.randomUUID(),
                        cleanUsername,
                        passwordEncoder.encode(rawPassword),
                        displayName.trim(),
                        email.trim(),
                        role,
                        true,
                        now);
        AppUserEntity saved = repository.save(user);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "USER_CREATED",
                "APP_USER",
                saved.getId().toString(),
                null,
                Map.of("username", saved.getUsername(), "role", saved.getRole().name()));
        return saved;
    }

    @Transactional
    public AppUserEntity updateUser(
            UUID id,
            Role role,
            Boolean enabled,
            String displayName,
            String email,
            String resetPassword,
            String actorUsername) {
        AppUserEntity user = requireById(id);
        Instant now = clock.instant();
        if (role != null) {
            user.setRole(role);
        }
        if (enabled != null) {
            user.setEnabled(enabled);
            if (Boolean.TRUE.equals(enabled)) {
                user.setFailedLogins(0);
                user.setLockedUntil(null);
            }
        }
        if (displayName != null && !displayName.isBlank()) {
            user.setDisplayName(displayName.trim());
        }
        if (email != null && !email.isBlank()) {
            user.setEmail(email.trim());
        }
        if (resetPassword != null && !resetPassword.isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(resetPassword));
            user.setFailedLogins(0);
            user.setLockedUntil(null);
        }
        user.setUpdatedAt(now);
        AppUserEntity saved = repository.save(user);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "USER_UPDATED",
                "APP_USER",
                saved.getId().toString(),
                null,
                Map.of(
                        "username",
                        saved.getUsername(),
                        "role",
                        saved.getRole().name(),
                        "enabled",
                        saved.isEnabled()));
        return saved;
    }

    @Transactional
    public void ensureSeedUser(
            String username, String rawPassword, String displayName, String email, Role role) {
        if (rawPassword == null || rawPassword.isBlank()) {
            return;
        }
        if (repository.findByUsernameIgnoreCase(username).isPresent()) {
            return;
        }
        Instant now = clock.instant();
        AppUserEntity user =
                new AppUserEntity(
                        UUID.randomUUID(),
                        username,
                        passwordEncoder.encode(rawPassword),
                        displayName,
                        email,
                        role,
                        true,
                        now);
        repository.save(user);
        auditService.record(
                ActorType.SYSTEM,
                "system",
                "USER_SEEDED",
                "APP_USER",
                user.getId().toString(),
                null,
                Map.of("username", username, "role", role.name()));
    }

    @Transactional(noRollbackFor = DomainException.class)
    public AppUserEntity authenticate(String username, String rawPassword) {
        Instant now = clock.instant();
        AppUserEntity user =
                repository
                        .findByUsernameIgnoreCase(username == null ? "" : username.trim())
                        .orElse(null);
        if (user == null) {
            auditService.record(
                    ActorType.SYSTEM,
                    "anonymous",
                    "AUTH_LOGIN_FAILURE",
                    "APP_USER",
                    username == null ? "unknown" : username.trim(),
                    null,
                    Map.of("reason", "invalid_credentials"));
            throw new DomainException(
                    HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }
        if (!user.isEnabled()) {
            auditService.record(
                    ActorType.USER,
                    user.getUsername(),
                    "AUTH_LOGIN_FAILURE",
                    "APP_USER",
                    user.getId().toString(),
                    null,
                    Map.of("reason", "disabled"));
            throw new DomainException(
                    HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }
        if (user.getLockedUntil() != null && now.isBefore(user.getLockedUntil())) {
            auditService.record(
                    ActorType.USER,
                    user.getUsername(),
                    "AUTH_LOGIN_LOCKED",
                    "APP_USER",
                    user.getId().toString(),
                    null,
                    Map.of("lockedUntil", user.getLockedUntil().toString()));
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "ACCOUNT_LOCKED",
                    "Too many failed login attempts. Try again later.");
        }
        if (!passwordEncoder.matches(
                rawPassword == null ? "" : rawPassword, user.getPasswordHash())) {
            int failures = user.getFailedLogins() + 1;
            user.setFailedLogins(failures);
            if (failures >= MAX_FAILED_LOGINS) {
                user.setLockedUntil(now.plus(LOCK_DURATION));
            }
            user.setUpdatedAt(now);
            repository.save(user);
            auditService.record(
                    ActorType.USER,
                    user.getUsername(),
                    "AUTH_LOGIN_FAILURE",
                    "APP_USER",
                    user.getId().toString(),
                    null,
                    Map.of("failedAttempts", failures));
            if (failures >= MAX_FAILED_LOGINS) {
                throw new DomainException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "ACCOUNT_LOCKED",
                        "Too many failed login attempts. Try again later.");
            }
            throw new DomainException(
                    HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }
        user.setFailedLogins(0);
        user.setLockedUntil(null);
        user.setUpdatedAt(now);
        AppUserEntity saved = repository.save(user);
        auditService.record(
                ActorType.USER,
                saved.getUsername(),
                "AUTH_LOGIN_SUCCESS",
                "APP_USER",
                saved.getId().toString(),
                null,
                Map.of("role", saved.getRole().name()));
        return saved;
    }
}
