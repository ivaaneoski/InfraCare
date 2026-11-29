package com.infracare.api.security.web;

import com.infracare.api.common.web.PageResponse;
import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.api.security.domain.UserService;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.contracts.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public PageResponse<AdminUserDto> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                userService
                        .listUsers(PageRequest.of(Math.max(page, 0), safeSize, Sort.by("username")))
                        .map(AdminUserDto::from));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminUserDto create(
            @Valid @RequestBody CreateUserRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        AppUserEntity saved =
                userService.createUser(
                        request.username(),
                        request.password(),
                        request.displayName(),
                        request.email(),
                        request.role(),
                        actor.getUsername());
        return AdminUserDto.from(saved);
    }

    @PatchMapping("/{id}")
    public AdminUserDto update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal InfraCareUserDetails actor) {
        AppUserEntity saved =
                userService.updateUser(
                        id,
                        request.role(),
                        request.enabled(),
                        request.displayName(),
                        request.email(),
                        request.resetPassword(),
                        actor.getUsername());
        return AdminUserDto.from(saved);
    }

    public record CreateUserRequest(
            @NotBlank @Size(min = 2, max = 64) String username,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 128) String displayName,
            @NotBlank @Email @Size(max = 255) String email,
            @NotNull Role role) {}

    public record UpdateUserRequest(
            Role role,
            Boolean enabled,
            @Size(max = 128) String displayName,
            @Email @Size(max = 255) String email,
            @Size(min = 8, max = 128) String resetPassword) {}

    public record AdminUserDto(
            UUID id,
            String username,
            String displayName,
            String email,
            Role role,
            boolean enabled,
            int failedLogins,
            Instant lockedUntil,
            Instant createdAt) {
        public static AdminUserDto from(AppUserEntity e) {
            return new AdminUserDto(
                    e.getId(),
                    e.getUsername(),
                    e.getDisplayName(),
                    e.getEmail(),
                    e.getRole(),
                    e.isEnabled(),
                    e.getFailedLogins(),
                    e.getLockedUntil(),
                    e.getCreatedAt());
        }
    }
}
