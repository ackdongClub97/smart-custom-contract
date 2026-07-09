package com.scp.platform.config;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the "bearerAuth" scheme referenced by BEARER_AUTH and applies it as a global
 * security requirement, so Swagger UI shows an Authorize button: paste the accessToken
 * from POST /api/auth/login there and every "Try it out" call sends it as a Bearer header.
 * AuthController opts individual operations out of this default (see its @SecurityRequirements)
 * since register/login themselves need no token.
 */
@Configuration
@SecurityScheme(
        name = OpenApiConfig.BEARER_AUTH,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "POST /api/auth/login 응답의 accessToken 값을 그대로 붙여넣으세요 (Bearer 접두어 불필요)."
)
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI smartContractPlatformOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Contract Template Platform API")
                        .description("계약서 템플릿 버전 관리 · 승인 프로세스 · 계약 생성 API (PLANNING.md 참고)")
                        .version("v1"))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
