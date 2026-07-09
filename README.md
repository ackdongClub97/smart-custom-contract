# Smart Contract Template Platform

기획 문서는 [PLANNING.md](./PLANNING.md) 참고.

## Local run

MySQL's host port is mapped to 3307 (not 3306) in docker-compose.yml to avoid clashing
with a locally-installed MySQL server. When running the app outside Docker (`./gradlew
bootRun` on the host, not via `docker compose up app`), point it at that port:

```bash
docker compose up -d mysql redis
DB_PORT=3307 ./gradlew bootRun
```

## Build

```bash
./gradlew build
```

## Status

초기 스캐폴드 단계입니다. 아래는 구현되지 않았습니다:

- 실제 인증(JWT/OAuth2) — `SecurityConfig`는 역할 기반 인가 규칙만 정의되어 있고 인증 메커니즘은 비어 있습니다.
- DB 마이그레이션(Flyway/Liquibase) — `application.yml`은 `ddl-auto: validate`로 스키마 자동 생성을 막아두었으므로, 실행 전 스키마를 직접 마련해야 합니다.
- S3 버킷 라이프사이클 정책 등은 PLANNING.md에 남아있는 미해결 갭입니다.
