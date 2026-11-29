package com.infracare.api.security.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.withDefaultRolePrefix()
                .role("ADMIN")
                .implies("LEAD")
                .role("LEAD")
                .implies("ENGINEER")
                .role("ENGINEER")
                .implies("VIEWER")
                .build();
    }

    @Bean
    @Order(1)
    public SecurityFilterChain webhookSecurityFilterChain(
            HttpSecurity http, InfraCareProperties properties, PasswordEncoder encoder)
            throws Exception {
        String webhookUser =
                properties.webhook() != null && properties.webhook().username() != null
                        ? properties.webhook().username()
                        : "alertmanager";
        String webhookPass =
                properties.webhook() != null && properties.webhook().password() != null
                        ? properties.webhook().password()
                        : "";
        UserDetailsService webhookUsers =
                new InMemoryUserDetailsManager(
                        User.withUsername(webhookUser)
                                .password(encoder.encode(webhookPass))
                                .roles("WEBHOOK")
                                .build());

        return http.securityMatcher("/api/v1/webhooks/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .userDetailsService(webhookUsers)
                .httpBasic(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole("WEBHOOK"))
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain appSecurityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfRepo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepo.setCookiePath("/");

        return http.csrf(
                        csrf ->
                                csrf.csrfTokenRepository(csrfRepo)
                                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                                        .ignoringRequestMatchers("/api/v1/auth/login"))
                .sessionManagement(
                        sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .headers(
                        headers ->
                                headers.frameOptions(fo -> fo.sameOrigin())
                                        .contentTypeOptions(Customizer.withDefaults()))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/health",
                                                "/api/v1/ready",
                                                "/api/v1/auth/csrf",
                                                "/v3/api-docs/**",
                                                "/swagger-ui/**",
                                                "/swagger-ui.html",
                                                "/actuator/health/**",
                                                "/actuator/info",
                                                "/actuator/prometheus")
                                        .permitAll()
                                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login")
                                        .permitAll()
                                        .anyRequest()
                                        .authenticated())
                .exceptionHandling(
                        ex ->
                                ex.authenticationEntryPoint(
                                                (req, res, e) -> {
                                                    res.setStatus(HttpStatus.UNAUTHORIZED.value());
                                                    res.setContentType(
                                                            MediaType
                                                                    .APPLICATION_PROBLEM_JSON_VALUE);
                                                    res.getWriter()
                                                            .write(
                                                                    "{\"title\":\"UNAUTHORIZED\",\"status\":401,\"code\":\"UNAUTHORIZED\",\"detail\":\"Authentication required\"}");
                                                })
                                        .accessDeniedHandler(
                                                (req, res, e) -> {
                                                    res.setStatus(HttpStatus.FORBIDDEN.value());
                                                    res.setContentType(
                                                            MediaType
                                                                    .APPLICATION_PROBLEM_JSON_VALUE);
                                                    res.getWriter()
                                                            .write(
                                                                    "{\"title\":\"FORBIDDEN\",\"status\":403,\"code\":\"FORBIDDEN\",\"detail\":\"Insufficient permissions\"}");
                                                }))
                .build();
    }

    static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();

        @Override
        public void handle(
                HttpServletRequest request,
                HttpServletResponse response,
                Supplier<CsrfToken> csrfToken) {
            this.plain.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            return this.plain.resolveCsrfTokenValue(request, csrfToken);
        }
    }
}
