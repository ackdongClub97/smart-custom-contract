# Smart Contract Template Platform

기획 문서는 [PLANNING.md](./PLANNING.md) 참고.

## Stack

Java 21 / Spring Boot 3.3.4, Spring Data JPA + MySQL, Spring Security + JWT, Redis(PUBLISHED
템플릿 캐시 + 리프레시 토큰/로그아웃 블랙리스트 저장소), Thymeleaf + OpenHTMLToPDF(계약서
PDF 렌더링), docx4j(Word(.docx) → HTML 변환), AWS SDK v2(S3), springdoc-openapi(Swagger UI),
Spring Boot Actuator.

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
2. `POST /api/auth/login`으로 로그인 → 응답의 `accessToken`, `refreshToken` 복사
3. 우측 상단 **Authorize** 버튼 클릭 → `accessToken` 붙여넣기 (Bearer 접두어 불필요)
4. 이후 모든 "Try it out" 요청에 자동으로 Bearer 토큰이 실려 나갑니다.

액세스 토큰은 기본 60분 후 만료됩니다(`JWT_ACCESS_TOKEN_TTL_MINUTES`). 재로그인 없이 갱신하려면
`POST /api/auth/refresh`에 `refreshToken`을 보내면 새 액세스/리프레시 토큰 쌍을 발급받습니다 —
리프레시 토큰은 1회용이라 응답으로 받은 새 토큰으로 교체해야 합니다(기본 14일,
`JWT_REFRESH_TOKEN_TTL_DAYS`). 로그아웃은 `POST /api/auth/logout`을 현재 액세스 토큰으로 호출하면
됩니다 — 그 토큰은 즉시 Redis 블랙리스트에 등록되어 남은 유효기간과 무관하게 바로 무효화되고,
body에 `refreshToken`을 같이 보내면 그것도 함께 폐기됩니다.

## 템플릿 생성/수정

`POST /api/templates`, `PUT /api/templates/{id}`는 `multipart/form-data`로 받습니다:

- `title`, `category` (생성 시 필수)
- `html`(직접 입력) 또는 `file`(.docx 업로드) 중 **정확히 하나만** — 둘 다 있거나 둘 다 없으면 400
- `validFrom`, `validTo` (선택, `yyyyMMdd` 형식, 예: `20260801`) — 이 버전이 사용되는 기간.
  같은 Template의 APPROVED/PUBLISHED 버전과 기간이 겹치면 400. `validFrom`이 도래하면
  스케줄러가 자동으로 PUBLISH 전이시킵니다(수동 PUBLISH도 그대로 가능).

## 계약서 생성 및 승인/거부

`POST /api/contracts`는 `templateVersionId`, `counterpartyEmail`(계약 상대방의 가입 이메일),
`data`(변수 값)를 받습니다 — 상대방을 userId가 아니라 **이메일**로 지정하면 서버가 내부적으로
해당 User를 찾아 id로 변환합니다(가입되지 않은 이메일이면 400). 템플릿에 등록된 `Variable`
중 `defaultValue`가 없는 필수 변수가 누락되면 400을 반환합니다(`defaultValue`가 있는 변수는
미입력 시 자동으로 채워짐). 작성자 본인의 이메일을 상대방으로 넣으면 400입니다. 저장 전 값
확인이 필요하면 `POST /api/contracts/preview`로 실제 저장 없이 렌더링 결과만 미리 확인할 수
있습니다.

계약 생성이 성공하면(PDF 렌더링 + S3 업로드까지 완료) 즉시 완료되는 게 아니라 `PENDING`
상태로 상대방의 결정을 기다립니다. 그 계약의 `counterpartyId`(위에서 이메일로 지정한 사람)로
`PATCH /api/contracts/{id}/status`로 승인(`{"action":"APPROVE"}`)/거부(`{"action":"REJECT","reason":"..."}`,
사유 필수)할 수 있고, 이미 결정이 난 계약은 다시 승인/거부할 수 없습니다. 자세한 상태
의미는 아래 "상태(Status)" 표 참고.

## 헬스체크

`GET /actuator/health` — 인증 없이 접근 가능 (`{"status":"UP"}`). 그 외 Actuator 엔드포인트는
기본적으로 웹에 노출되지 않고, 노출되더라도 인증이 필요합니다.

## 테스트

```bash
./gradlew test
```

상태 전이(State Machine), 자기 승인 금지·반려 사유 필수 같은 도메인 규칙, 계약 상대방
승인/거부(본인 확인, 거부 사유 필수, 중복 결정 방지), JWT 발급/검증, 리프레시 토큰 1회성
회전(rotation)과 로그아웃 블랙리스트 처리, 회원가입·로그인, PDF 변수 치환 로직 등
핵심/위험도 높은 기능 위주로만 작성되어 있습니다(전수 커버리지 아님).

## 권한 (Roles & Permissions)

| Role | 할 수 있는 일 |
|---|---|
| EDITOR | 템플릿 생성/수정, REVIEW 요청 |
| APPROVER | 템플릿 승인/반려/배포/보관 처리 (단, 본인이 작성/요청한 건은 승인 불가) |
| USER | 계약 생성, 본인이 상대방인 계약의 승인/거부 |
| ADMIN | 위 전체 권한 superset |

4가지 role이 있습니다: `EDITOR`(템플릿 작성), `APPROVER`(템플릿 승인), `USER`(계약 생성/승인),
`ADMIN`(전체 superset). `PATCH .../status`처럼 하나의 URL에 여러 액션이 몰려있는 엔드포인트는
`SecurityConfig`의 URL 규칙이 role을 넓게(코스하게) 허용한 뒤, 컨트롤러/엔티티 안에서
액션별로 다시 좁혀서 검사합니다 — 예를 들어 EDITOR가 `PATCH .../status`에 `APPROVE`를
보내면 URL은 통과하지만 컨트롤러의 역할 검사에서 403이 납니다.

| 엔드포인트 | 필요 role (URL 레벨) | 추가 제약 |
|---|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | 없음(공개) | — |
| `POST/PUT /api/templates` (템플릿 생성/수정) | `EDITOR`, `ADMIN` | — |
| `GET /api/templates`, `GET /api/templates/{id}`, `GET .../versions`, `GET .../preview`, `GET /api/templates/published` | 인증만 되면 누구나 | — |
| `PATCH .../versions/{id}/status` action=`REVIEW` | `EDITOR`, `ADMIN` (URL: `EDITOR`/`APPROVER`/`ADMIN`) | 컨트롤러에서 액션별 재검사 |
| `PATCH .../versions/{id}/status` action=`APPROVE`/`REJECT`/`PUBLISH`/`ARCHIVE` | `APPROVER`, `ADMIN` | 승인자는 작성자·검토요청자 본인이 될 수 없음(자기 승인 금지) |
| `PATCH .../versions/{id}/validity-period` | `EDITOR`, `APPROVER`, `ADMIN` | — |
| `POST /api/contracts`, `POST /api/contracts/preview` | `USER`, `ADMIN` | `counterpartyEmail`이 존재하지 않거나 작성자 본인이면 400 |
| `PATCH /api/contracts/{id}/status` (승인/거부) | `USER`, `ADMIN` (URL) | **그 계약의 `counterpartyId` 본인만** 가능 — role이 맞아도 상대방이 아니면 403 |
| `GET /api/contracts/{id}`, `GET /api/contracts/{id}/download` | `USER`, `ADMIN` | 다운로드는 `pdfUrl`이 있어야(=PDF 생성까지는 성공) 가능 |
| `GET /actuator/health` | 없음(공개) | — |
| `/swagger-ui/**`, `/v3/api-docs/**` | 없음(공개) | — |

## 상태 (Status)

`TemplateVersion.status`와 `Contract.status`는 서로 다른 개념입니다 — 전자는 "이 템플릿
내용이 검토·승인됐는가", 후자는 "PDF가 기술적으로 잘 만들어졌는가"와 "상대방이 승인했는가"
두 가지가 하나의 컬럼에 섞여 있지 않도록 이름을 분리해뒀습니다(아래 Contract 표 참고).

**TemplateVersion.status**

| 상태 | 의미 | 다음 가능한 전이 |
|---|---|---|
| `DRAFT` | 작성 중, 자유롭게 수정 가능 | → `REVIEW` |
| `REVIEW` | 승인 요청됨, 내용 잠김(수정하려면 새 DRAFT 버전 분기) | → `APPROVED`, `REJECTED` |
| `APPROVED` | 승인됨, PUBLISH 대기 | → `PUBLISHED` |
| `PUBLISHED` | 현재 서비스 중인 버전(Template당 동시에 하나만) | → `ARCHIVED` |
| `ARCHIVED` | 더 이상 유효하지 않은 과거 버전 | 종단 상태 |
| `REJECTED` | 반려됨(사유 필수) | 종단 상태 — 새 DRAFT로 재작성 |

**Contract.status** — `GENERATING`/`GENERATION_FAILED`는 PDF 렌더링·S3 업로드라는 자동화된
기술적 처리 과정, `PENDING`/`COMPLETED`/`FAILED`는 계약 상대방의 실제 승인/거부 결정입니다.

| 상태 | 의미 |
|---|---|
| `GENERATING` | 방금 생성 요청됨, PDF 렌더링/S3 업로드 진행 중(매우 짧은 전이 상태) |
| `GENERATION_FAILED` | PDF 렌더링 또는 S3 업로드 자체가 기술적으로 실패 — 상대방 결정과 무관 |
| `PENDING` | PDF까지는 정상 생성됨, 상대방(`counterpartyId`)의 승인/거부 대기 중 |
| `COMPLETED` | 상대방이 승인함 — 계약 성사 |
| `FAILED` | 상대방이 거부함(`rejectionReason`에 사유 기록) |

## Build

```bash
./gradlew build
```

## 운영 배포 시 계획

지금은 로컬 개발 편의를 위해 `ddl-auto: update`를 우회로 쓰고 있지만(위 "Local run" 참고),
실제 운영 환경으로 넘어갈 때는 Flyway/Liquibase 같은 정식 마이그레이션 도구로 전환할
계획입니다. 이번 개발 과정에서 스키마 드리프트로 인한 버그를 두 번 겪었는데(예: `@Lob`이
MySQL `TINYTEXT`로 매핑되어 용량이 부족했던 문제, enum 값을 추가했는데 기존 테이블의 MySQL
네이티브 `ENUM` 컬럼이 갱신되지 않아 insert가 실패한 문제) — 둘 다 마이그레이션 도구였다면
리뷰 가능한 SQL로 변경 이력이 남고 어느 환경에서든 예측 가능하게 적용됐을 문제입니다. 다만
지금까지 자동 생성된 스키마 위에서 개발해왔기 때문에, 전환 시점에는 기존 테이블 전체를
베이스라인 마이그레이션으로 역산하는 작업이 먼저 필요합니다.

이 프로젝트는 독립된 서비스가 아니라 다른 시스템에 연결되는 API로 쓰일 목적이므로, 지금 있는
`POST /api/auth/register`(이메일/비밀번호로 직접 가입하면서 role까지 스스로 선택하는 방식)는
로컬 개발·테스트 편의용입니다. 실제 운영에서는 자체 회원가입을 열어두지 않고, 사용자 정보와
권한(role)을 외부 시스템(사내 SSO/IdP 등)에서 가져와 신뢰하는 방식으로 전환할 계획입니다 —
그래야 APPROVER/ADMIN 같은 민감한 역할을 아무나 자가 등록으로 얻을 수 없습니다.

## 알려진 갭 (Known Gaps)

아래는 아직 구현되지 않은, 알려진 갭입니다:

- S3 버킷 라이프사이클 정책 등은 PLANNING.md에 남아있는 미해결 갭입니다.
