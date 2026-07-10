# Smart Contract Template Platform

기획 문서는 [PLANNING.md](./PLANNING.md) 참고.

## Stack

Java 21 / Spring Boot 3.3.4, Spring Data JPA + MySQL, Spring Security + JWT, Redis(캐시),
Thymeleaf + OpenHTMLToPDF(계약서 PDF 렌더링), docx4j(Word(.docx) → HTML 변환),
AWS SDK v2(S3), springdoc-openapi(Swagger UI), Spring Boot Actuator.

## Local run

MySQL의 호스트 포트는 로컬에 이미 떠 있는 MySQL과 충돌하지 않도록 docker-compose.yml에서
3306이 아니라 3307로 매핑되어 있습니다. Docker 밖에서(`./gradlew bootRun`을 호스트에서 직접
실행) 앱을 띄울 때는 이 포트를 명시해야 합니다.

DB 마이그레이션 도구(Flyway/Liquibase)가 아직 없고 `application.yml`은 기본적으로
`ddl-auto: validate`(스키마 자동 생성 안 함)이므로, 최초 실행 시에는 `ddl-auto`를 임시로
`update`로 덮어써서 Hibernate가 테이블을 생성하도록 해야 합니다.

```bash
docker compose up -d mysql redis

# 최초 실행 (스키마가 아직 없을 때)
DB_PORT=3307 SPRING_JPA_HIBERNATE_DDL_AUTO=update ./gradlew bootRun

# 이후 실행 (스키마가 이미 있을 때)
DB_PORT=3307 ./gradlew bootRun
```

## API 문서 / Swagger UI

앱 실행 후 http://localhost:8080/swagger-ui/index.html 에서 확인 가능합니다.

1. `POST /api/auth/register`로 계정 생성 (email, password, role: EDITOR/APPROVER/USER/ADMIN)
2. `POST /api/auth/login`으로 로그인 → 응답의 `accessToken` 복사
3. 우측 상단 **Authorize** 버튼 클릭 → 토큰 붙여넣기 (Bearer 접두어 불필요)
4. 이후 모든 "Try it out" 요청에 자동으로 Bearer 토큰이 실려 나갑니다.

## 템플릿 생성/수정

`POST /api/templates`, `PUT /api/templates/{id}`는 `multipart/form-data`로 받습니다:

- `title`, `category` (생성 시 필수)
- `html`(직접 입력) 또는 `file`(.docx 업로드) 중 **정확히 하나만** — 둘 다 있거나 둘 다 없으면 400
- `validFrom`, `validTo` (선택, `yyyyMMdd` 형식, 예: `20260801`) — 이 버전이 사용되는 기간.
  같은 Template의 APPROVED/PUBLISHED 버전과 기간이 겹치면 400. `validFrom`이 도래하면
  스케줄러가 자동으로 PUBLISH 전이시킵니다(수동 PUBLISH도 그대로 가능).

## 계약서 생성

`POST /api/contracts`는 템플릿에 등록된 `Variable` 중 `defaultValue`가 없는 필수 변수가
누락되면 400을 반환합니다(`defaultValue`가 있는 변수는 미입력 시 자동으로 채워짐).
저장 전 값 확인이 필요하면 `POST /api/contracts/preview`로 실제 저장 없이 렌더링 결과만
미리 확인할 수 있습니다.

## 헬스체크

`GET /actuator/health` — 인증 없이 접근 가능 (`{"status":"UP"}`). 그 외 Actuator 엔드포인트는
기본적으로 웹에 노출되지 않고, 노출되더라도 인증이 필요합니다.

## 테스트

```bash
./gradlew test
```

상태 전이(State Machine), 자기 승인 금지·반려 사유 필수 같은 도메인 규칙, JWT 발급/검증,
회원가입·로그인, PDF 변수 치환 로직 등 핵심/위험도 높은 기능 위주로만 작성되어 있습니다
(전수 커버리지 아님).

## Build

```bash
./gradlew build
```

## Status

아래는 아직 구현되지 않은, 알려진 갭입니다:

- DB 마이그레이션(Flyway/Liquibase) — 위 "Local run"의 `ddl-auto=update` 우회는 로컬 개발용
  임시 조치이며, 실제 운영 전에는 정식 마이그레이션 도구로 대체해야 합니다.
- Refresh Token / 토큰 폐기(로그아웃, 블랙리스트) — 액세스 토큰은 만료 전까지만 유효합니다.
- 회원가입 시 role을 사용자가 직접 선택 — APPROVER/ADMIN 같은 민감한 역할의 자가 등록 방지를
  위한 초대/승격 절차가 없습니다.
- S3 버킷 라이프사이클 정책 등은 PLANNING.md에 남아있는 미해결 갭입니다.
