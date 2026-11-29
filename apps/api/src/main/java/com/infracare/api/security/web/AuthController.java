package com.infracare.api.security.web;

import com.infracare.api.security.domain.InfraCareUserDetails;
import com.infracare.api.security.domain.UserService;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.contracts.Role;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }

    @PostMapping("/login")
    public UserSessionDto login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AppUserEntity user = userService.authenticate(request.username(), request.password());
        InfraCareUserDetails details = new InfraCareUserDetails(user);
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        details, null, details.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);

        HttpSession session = httpRequest.getSession(true);
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return UserSessionDto.from(details);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public UserSessionDto me(@AuthenticationPrincipal InfraCareUserDetails user) {
        return UserSessionDto.from(user);
    }

    @GetMapping("/assignees")
    public List<UserSummaryDto> assignees() {
        return userService.findAssignableUsers().stream().map(UserSummaryDto::from).toList();
    }

    public record LoginRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Size(max = 128) String password) {}

    public record CsrfResponse(String headerName, String token) {}

    public record UserSessionDto(
            UUID id, String username, String displayName, String email, Role role) {
        public static UserSessionDto from(InfraCareUserDetails u) {
            return new UserSessionDto(
                    u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(), u.getRole());
        }
    }

    public record UserSummaryDto(UUID id, String username, String displayName, Role role) {
        public static UserSummaryDto from(AppUserEntity e) {
            return new UserSummaryDto(e.getId(), e.getUsername(), e.getDisplayName(), e.getRole());
        }
    }
}
