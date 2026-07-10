package com.scp.platform.config;

import com.scp.platform.auth.JwtAuthenticationEntryPoint;
import com.scp.platform.auth.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Enforces editor/approver separation at the HTTP layer per PLANNING.md 3.2 보안: an
 * EDITOR can author and submit a version for review but only an APPROVER can approve or
 * publish it. Self-approval (same user in both roles for the same version) is still
 * checked in TemplateVersion#approve since roles alone can't express "not this user".
 *
 * Authentication is JWT-based (see com.scp.platform.auth): JwtAuthenticationFilter reads
 * the Bearer token and sets a UsernamePasswordAuthenticationToken whose principal is the
 * user's id (a Long) — no UserDetailsService/DaoAuthenticationProvider is involved, so
 * a no-op UserDetailsService bean is defined below purely to stop Spring Boot's
 * auto-configuration from generating its own default in-memory user.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint))
                .authorizeHttpRequests(auth -> auth
                        // Otherwise Boot's internal forward to /error after an AccessDeniedException
                        // re-enters this chain as an anonymous request (JwtAuthenticationFilter, being
                        // a OncePerRequestFilter, skips ERROR dispatches by default) and gets denied
                        // again — clobbering the original 403 with a 401 from jwtAuthenticationEntryPoint.
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        // Only "health" is exposed over HTTP by Boot's default
                        // management.endpoints.web.exposure.include, so this doesn't open up
                        // the rest of Actuator (env, beans, etc.) — those stay behind auth.
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        // Coarse gate only: any of these three may call the endpoint at all.
                        // TemplateVersionController enforces the actual per-action role
                        // (REVIEW needs EDITOR, APPROVE/REJECT/PUBLISH/ARCHIVE need APPROVER)
                        // since that distinction lives in the request body, not the URL.
                        .requestMatchers(HttpMethod.PATCH, "/api/templates/*/versions/*/status").hasAnyRole("EDITOR", "APPROVER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/templates/*/versions/*/validity-period").hasAnyRole("EDITOR", "APPROVER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/templates/**").hasAnyRole("EDITOR", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/templates/**").hasAnyRole("EDITOR", "ADMIN")
                        .requestMatchers("/api/contracts/**").hasAnyRole("USER", "ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException(
                    "Authentication is handled entirely by JwtAuthenticationFilter; UserDetailsService is unused.");
        };
    }
}
