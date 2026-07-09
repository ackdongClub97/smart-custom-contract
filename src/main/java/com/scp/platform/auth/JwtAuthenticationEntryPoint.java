package com.scp.platform.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scp.platform.common.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Without this, Spring Security's default entry point (Http403ForbiddenEntryPoint) would
 * return a bare 403 for a request with no/invalid token, indistinguishable from an
 * authenticated-but-wrong-role 403. This returns 401 with the same ErrorResponse shape
 * GlobalExceptionHandler uses everywhere else.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ErrorResponse body = ErrorResponse.of(
                HttpStatus.UNAUTHORIZED.value(),
                HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                "인증이 필요합니다. Authorization 헤더에 유효한 Bearer 토큰을 포함하세요.");
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
