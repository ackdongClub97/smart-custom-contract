# Smart Contract Template Platform 기획안

---

## 1. 프로젝트 개요

| 항목 | 내용 |
|---|---|
| 프로젝트명 | Smart Contract Template Platform |
| 한 줄 정의 | 계약서를 화면에서 직접 설계하고, 버전 관리 및 승인 프로세스를 거쳐 즉시 사용 가능한 동적 계약서 발급 플랫폼 |
| 핵심 가치 | 계약서 양식 변경에 개발자 배포가 더 이상 필요 없는 구조 |
| 타깃 사용자 | 계약서 양식을 관리하는 담당자(관리자), 실제 계약을 생성하는 실무 사용자 |
| 개발 기간 | (예: 202X.XX ~ 202X.XX, 1인 개발) |
| 배포 환경 | AWS EC2, Docker |

기존에는 계약서 양식이 바뀔 때마다 개발자가 HTML/PDF 템플릿 코드를 직접 수정하고 재배포해야 했습니다. 이 플랫폼은 그 과정을 담당자가 화면에서 직접 처리할 수 있는 구조로 바꾸는 것을 목표로 합니다. 단순 CRUD 게시판이 아니라, **버전 관리 · 승인 프로세스 · 동적 변수 치환 · PDF 생성**이라는 네 가지 축을 결합해 실제 기업 환경에서 쓰일 수 있는 형태를 지향합니다.

---

## 2. 문제 정의 (왜 만들었는가)

**면접에서 가장 중요하게 설명할 부분이므로 배경 – 문제 – 판단 – 결론 순서로 구조화합니다.**

**배경**
실무에서 계약서 양식 변경 요청은 분기마다 반복적으로 발생했습니다. 조항 문구 수정, 새로운 계약 항목 추가, 회사 정책 변경에 따른 문서 포맷 조정 등 요청 자체는 매번 사소했지만 빈도가 높았습니다.

**문제**
요청이 들어올 때마다 개발자가 HTML/PDF 템플릿 코드를 수정하고, 테스트하고, 배포하는 과정을 거쳐야 했습니다. 문제는 **변경의 난이도가 아니라 변경에 수반되는 운영 비용**이었습니다. 담당자는 요청만 할 수 있을 뿐 직접 수정할 수 없었고, 개발자는 매번 우선순위가 낮은 반복 작업에 시간을 써야 했습니다. 배포 사이클이 끼어들면서 담당자가 원하는 시점에 즉시 반영되지 않는 문제도 있었습니다.

**판단**
변경 자체는 없앨 수 없지만, "변경을 코드 수정 없이 반영할 수 있는 구조"로 바꾸면 운영 비용을 구조적으로 줄일 수 있다고 판단했습니다. 단, 계약서는 법적·재무적 문서이기 때문에 담당자가 임의로 수정한 내용이 검증 없이 바로 나가면 더 큰 리스크가 됩니다. 그래서 단순 편집기가 아니라 **버전 관리 + 승인 프로세스**가 반드시 결합된 구조로 설계해야 한다고 판단했습니다.

**결론**
개발자 개입 없이 담당자가 직접 계약서 양식을 설계·수정하되, 승인된 버전만 실제 계약 생성에 사용되도록 하는 플랫폼을 만들기로 했습니다. 이는 "운영 효율"과 "문서 신뢰성"이라는 두 가지 요구를 동시에 만족시키는 구조입니다.

---

## 3. 요구사항 분석

### 3.1 기능 요구사항

| 분류 | 요구사항 |
|---|---|
| 템플릿 설계 | 관리자가 텍스트, 표, 이미지, 서명란, 체크박스, 날짜 등의 요소를 화면에서 배치하여 템플릿을 만들 수 있어야 한다. 템플릿 생성 시 "재료비", "인건비" 같은 category를 지정해 분류할 수 있어야 한다. 내용은 HTML을 직접 입력하거나, 워드(.docx) 파일을 업로드해 자동으로 HTML 변환할 수 있어야 한다 — 단 둘 중 하나만 입력 가능하다 |
| 변수 관리 | 템플릿 **버전** 내 `{{variableName}}` 형태의 변수를 등록·관리하고, 렌더링 시 실제 값으로 치환할 수 있어야 한다. 변수는 버전에 종속되므로 버전마다 변수 구성(추가/삭제/타입 변경)이 달라질 수 있다 |
| 버전 관리 | 템플릿이 수정될 때마다 새 버전이 생성되어야 하며, 기존 계약은 생성 당시의 버전을 그대로 유지해야 한다. REVIEW 중인 버전을 편집하려는 경우에도 해당 버전을 직접 고치지 않고 새 DRAFT 버전을 분기 생성한다 |
| 승인 프로세스 | 템플릿(버전)은 DRAFT → REVIEW → APPROVED → PUBLISHED → ARCHIVED 상태를 거쳐야 하며, PUBLISHED 상태만 실제 계약 생성에 사용 가능하다. 한 템플릿에는 동시에 하나의 PUBLISHED 버전만 존재할 수 있으며, 새 버전이 PUBLISHED로 전이되면 기존 PUBLISHED 버전은 자동으로 ARCHIVED 처리된다. REVIEW 단계에서 검토자가 반려하면 REJECTED로 전이하며, 반려 사유(rejectionReason)를 필수로 기록한다 |
| 계약 생성 | 승인된 템플릿 버전 + JSON 데이터를 조합해 HTML 렌더링 후 PDF로 변환할 수 있어야 한다 |
| 이력 조회 | 특정 계약이 어떤 템플릿 버전으로 생성되었는지 추적 가능해야 한다 |
| 사용 기간 관리 | 템플릿 버전마다 사용 기간(validFrom~validTo)을 지정할 수 있어야 하며, 같은 템플릿의 다른 버전과 기간이 겹치면 안 된다. 사용 기간은 승인·발행 이후에도 수정 가능해야 한다. 사용 시작일이 도래하면 자동으로 PUBLISHED 상태가 되어야 한다 |

### 3.2 비기능 요구사항

| 분류 | 요구사항 |
|---|---|
| 성능 | 자주 조회되는 PUBLISHED 템플릿은 캐시를 통해 응답 속도를 개선해야 한다 |
| 데이터 무결성 | 상태 전이는 정의된 규칙 외의 흐름(예: DRAFT → PUBLISHED 직행)을 허용해서는 안 된다 |
| 이력 보존 | 이미 발급된 계약은 템플릿이 이후에 변경되어도 원본 내용이 바뀌지 않아야 한다 (불변성). PUBLISHED로 전이된 버전은 html 등 내용 필드를 수정할 수 없도록 도메인 계층에서 강제한다 |
| 보안 | 승인 권한과 편집 권한을 분리해야 한다 (Spring Security 기반 권한 분리). 또한 동일 인물이 작성(REVIEW 요청)한 버전을 스스로 승인할 수 없도록 자기 승인(self-approval)을 금지한다 |
| 동시성 제어 | 동일 템플릿 버전을 여러 관리자가 동시에 편집할 경우 낙관적 락으로 충돌을 감지해야 한다 |
| 감사 추적 | 각 버전의 REVIEW 요청자/시각, 승인자/시각을 기록하여 승인 이력을 추적할 수 있어야 한다 |
| 확장성 | 새로운 요소 타입(예: 전자서명, 체크리스트)이 추가되어도 기존 렌더링 로직을 크게 바꾸지 않아도 되는 구조여야 한다 |
| 저장소 | 생성된 PDF는 별도 오브젝트 스토리지(S3)에 저장하고 URL만 DB에서 관리한다 |

---

## 4. 핵심 기능

### 4.1 계약서 템플릿 생성
관리자가 화면에서 텍스트, 표, 이미지, 서명, 체크박스, 날짜 등의 요소를 추가해 템플릿을 구성합니다.

```
회사명        {{companyName}}
계약금액      {{price}}
계약일        {{contractDate}}
```

### 4.2 변수 관리
`companyName`, `manager`, `contractDate`, `amount`, `address` 등의 변수를 등록하면, 렌더링 시 실제 값으로 자동 치환됩니다.

```
{{companyName}}  →  삼성전자
```

### 4.3 계약서 생성
```
Template + Data(JSON) → HTML 렌더링 → PDF 변환
```

### 4.4 버전 관리 (핵심 기능)
```
v1 → v2 → v3
```
기존에 발급된 계약은 생성 당시의 버전(예: v1)을 그대로 참조하고, 새로 생성되는 계약은 최신 승인 버전(예: v3)을 사용합니다. 이 부분이 "실무에서 쓸 수 있는 시스템"과 "단순 CRUD"를 가르는 지점입니다.

### 4.5 승인 프로세스
```
DRAFT → REVIEW → APPROVED → PUBLISHED → ARCHIVED
              └→ REJECTED (반려, 사유 필수 기록)
```
PUBLISHED 상태의 템플릿 버전만 실제 계약 생성에 사용할 수 있습니다. REJECTED로 반려된 버전은 그 자체를 다시 고치지 않고, 반려 사유를 참고해 새 DRAFT 버전을 분기 생성해 재작성합니다.

### 4.6 계약 생성 플로우
```
Template 선택 → JSON 입력 → 렌더링 → PDF 생성 → 다운로드
```

---

## 5. 사용자 플로우

### 5.1 관리자(템플릿 설계자) 플로우
```
로그인
  → 템플릿 목록 조회
  → 신규 템플릿 생성 또는 기존 템플릿 편집 (자동으로 새 버전 생성)
  → 변수 등록 및 요소 배치
  → 상태를 REVIEW로 전환 요청
  → (승인권자) 검토
      ├─ 승인 → APPROVED 처리 → PUBLISHED로 전환 → 실사용자에게 노출
      └─ 반려 → REJECTED 처리 + 반려 사유 기록 → 관리자가 사유를 반영해 새 DRAFT 버전 분기 생성 후 재작성
  → 필요 시 이후 버전을 ARCHIVED 처리
```

### 5.2 실사용자(계약 생성자) 플로우
```
로그인
  → 사용 가능한(PUBLISHED) 템플릿 목록 조회
  → 템플릿 선택
  → 변수에 대응하는 값 입력 (JSON 폼)
  → 미리보기(HTML 렌더링) 확인 — `POST /api/contracts/preview` (저장 없이 렌더링만, 필수 변수 검증 동일 적용)
  → 계약 생성 요청 — `POST /api/contracts`
  → 서버에서 PDF 생성 및 S3 저장
  → 다운로드 링크 제공
```

### 5.3 예외 플로우
- 승인되지 않은 템플릿으로 계약 생성 시도 → 차단 및 에러 응답
- REVIEW 중인 템플릿을 편집하려는 시도 → **새 DRAFT 버전을 분기 생성** (REVIEW 중인 버전은 그대로 유지되며, 편집 내용은 새 버전에만 반영된다. 새 버전이 먼저 PUBLISHED되더라도 기존 REVIEW 버전의 승인 절차는 별도로 계속 진행되거나 관리자가 취소할 수 있다)
- 필수 변수 값 누락 → Validation 에러 반환

---

## 6. 화면(UI) 와이어프레임 (구성 설명)

### 6.1 템플릿 목록 화면
```
┌─────────────────────────────────────────────┐
│ [+ 새 템플릿]                     [검색창]     │
├─────────────────────────────────────────────┤
│ 제목        │ 최신버전 │ 상태      │ 수정일    │
│ 표준용역계약 │ v3      │ PUBLISHED │ 2026-06-01│
│ 자재구매계약 │ v2      │ REVIEW    │ 2026-06-20│
└─────────────────────────────────────────────┘
```

### 6.2 템플릿 편집 화면 (빌더)
```
┌───────────────┬───────────────────────────┐
│ 요소 팔레트    │  캔버스 (드래그 앤 드롭)      │
│ - 텍스트       │  [텍스트] 회사명: {{companyName}} │
│ - 표          │  [표] 항목 | 금액 | 비고     │
│ - 이미지       │  [서명란] ___________       │
│ - 서명        │                            │
│ - 체크박스     ├───────────────────────────┤
│ - 날짜        │  변수 패널                   │
│               │  companyName / string     │
│               │  contractDate / date       │
└───────────────┴───────────────────────────┘
       [REVIEW 요청]   [저장(새 버전 생성)]
```

### 6.3 계약 생성 화면
```
┌─────────────────────────────┐
│ 템플릿 선택: [표준용역계약 v3 ▼] │
├─────────────────────────────┤
│ companyName   [___________] │
│ price         [___________] │
│ contractDate  [___________] │
├─────────────────────────────┤
│         [미리보기]  [PDF 생성]│
└─────────────────────────────┘
```

---

## 7. 시스템 아키텍처

```
[Frontend]
    │  REST API (JSON)
    ▼
[Spring Boot Controller]
    ▼
[Service Layer]  ── Strategy Pattern (요소 타입별 렌더링 전략)
    ▼                Template Method (승인 상태 전이 처리)
[JPA / Repository]
    ▼
[MySQL] ←────────────┐
    │                │
    ▼                │
[Redis]  (PUBLISHED 템플릿 캐시)
    │
    ▼
[PDF Rendering: Thymeleaf → OpenHTMLToPDF]
    │
    ▼
[S3] (PDF 저장, URL 반환)
```

**계층별 역할**
- **Controller**: REST API 엔드포인트, 요청 검증(Bean Validation)
- **Service**: 비즈니스 로직, 상태 전이 규칙 검증, 캐시 무효화 처리
- **Repository(JPA)**: 템플릿/버전/계약/변수 엔티티 영속화
- **Redis**: PUBLISHED 상태 템플릿의 HTML 조회 캐시 (편집 시 무효화)
- **PDF 엔진**: Thymeleaf로 HTML 렌더링 후 OpenHTMLToPDF로 PDF 변환
- **S3**: 생성된 PDF 파일 저장, DB에는 URL만 저장

---

## 8. ERD

```
┌────────────────┐       ┌──────────────────────────┐
│ Template       │       │ TemplateVersion           │
├────────────────┤       ├──────────────────────────┤
│ id (PK)        │1     N│ id (PK)                   │
│ title          │───────│ templateId (FK)           │
│ category       │       │ versionNo                 │
│ createdAt      │       │ html                       │
└────────────────┘       │ status                     │
  (status 없음.            │ createdBy                  │
   최신 버전에서 파생)       │ createdAt                  │
                          │ reviewRequestedBy           │
                          │ reviewRequestedAt           │
                          │ approvedBy                  │
                          │ approvedAt                  │
                          │ rejectedBy                  │
                          │ rejectedAt                  │
                          │ rejectionReason             │
                          │ publishedAt                 │
                          │ validFrom                   │
                          │ validTo                     │
                          │ lockVersion (@Version, 낙관적 락)│
                          └─────────┬──────────────────┘
                                    │1          │1
                                    │N          │N
                          ┌─────────▼──────────┐  ┌──────────▼──────────┐
                          │ Contract            │  │ Variable             │
                          ├─────────────────────┤  ├──────────────────────┤
                          │ id (PK)             │  │ id (PK)              │
                          │ templateVersionId(FK)│  │ name                 │
                          │ memberId            │  │ type                 │
                          │ pdfUrl              │  │ defaultValue         │
                          │ status              │  │ templateVersionId(FK)│
                          │ createdAt           │  └──────────────────────┘
                          └─────────────────────┘

┌──────────────────────┐
│ User                  │
├──────────────────────┤
│ id (PK)               │  ← TemplateVersion.createdBy / reviewRequestedBy /
│ email                 │     approvedBy / rejectedBy, Contract.memberId가
│ passwordHash          │     참조하는 대상 (FK 제약 없이 id만 저장, 10장 참고)
│ role                  │
│ createdAt             │
└──────────────────────┘
```

**설계 포인트**
- `Contract`는 `Template`이 아니라 **`TemplateVersion`을 참조**합니다. 템플릿이 이후 몇 번을 개정하든 이미 발급된 계약은 생성 당시 버전 내용을 그대로 유지해야 하기 때문입니다.
- `Variable`도 `Template`이 아니라 **`TemplateVersion`에 종속**됩니다. 변수는 버전마다 추가·삭제·타입 변경이 있을 수 있으므로(예: v1의 `price` → v2의 `amount`), 템플릿 단위로 변수를 관리하면 버전 간 변수 구성 차이를 표현할 수 없습니다.
- `Template`에는 `status`를 두지 않습니다. "이 템플릿이 현재 PUBLISHED 상태인지"는 별도 컬럼으로 이중 관리하지 않고, **해당 템플릿의 `TemplateVersion` 중 `status = PUBLISHED`인 버전을 조회해서 파생**시킵니다. 이렇게 하면 버전 상태와 템플릿 대표 상태가 어긋나는 정합성 문제 자체가 발생하지 않습니다.
- `TemplateVersion`에는 `createdBy`(작성자), `reviewRequestedBy/At`(검토 요청자·시각), `approvedBy/At`(승인자·시각), `rejectedBy/At`(반려자·시각), `rejectionReason`(반려 사유), `publishedAt`을 두어 승인 프로세스의 각 단계를 누가 언제, 왜 수행했는지 추적합니다. 승인 시점에는 `approvedBy != createdBy`(자기 승인 방지)를 서비스 계층에서 검증하고, 반려 시점에는 `rejectionReason`이 비어있지 않은지 검증합니다.
- `Template.category`는 "재료비", "인건비" 같은 계약서 종류를 나타내는 자유 텍스트 필드입니다. 같은 종류를 표현하기 위해 서로 다른 `Template`(예: "재료비 계약서", "재료비 계약서 v2")을 여러 개 만들 수도 있는데, 이때 그 둘은 `TemplateVersion`으로 이어지지 않는 별개의 `Template` 로우입니다. 다만 사용 기간 겹침 검사(아래 `validFrom`/`validTo` 참고)는 category가 아니라 **같은 Template의 버전들끼리만** 적용됩니다 — category는 지금은 분류·조회용 메타데이터일 뿐, 검증 로직의 스코프는 아닙니다.
- `validFrom`/`validTo`는 이 버전이 "사용되는 기간"입니다. 시각이 아니라 **날짜만**(`LocalDate`) 가지며, `validTo`는 그 날짜까지 포함(inclusive)입니다. 요청·응답 모두 `yyyyMMdd`(예: `20260801`) 형식의 8자리 숫자 문자열로 주고받습니다 — 멀티파트 생성/수정 엔드포인트는 `@DateTimeFormat(pattern = "yyyyMMdd")`, JSON `validity-period` 엔드포인트는 `@JsonFormat(pattern = "yyyyMMdd")`로 동일하게 맞춰뒀습니다. 둘 다 선택이며(`null` = 그 방향으로 무제한), **템플릿(버전)을 만드는 시점**(`POST /api/templates` 또는 `PUT /api/templates/{id}`)에 작성자(EDITOR)가 함께 입력합니다. 승인 단계(REVIEW/APPROVE)에서 새로 입력받지 않는 이유는 "언제~언제까지 쓸지"를 결정하는 주체가 승인자가 아니라 실제로 계약서를 만들고 쓰는 EDITOR여야 하기 때문입니다. 다른 내용 필드(html 등)와 달리 APPROVED·PUBLISHED 상태에서도 계속 수정 가능합니다 — 실제 일정은 승인 이후에도 바뀌는 경우가 흔하기 때문입니다(9.3절 "예약 발행" 참고). REJECTED·ARCHIVED처럼 이미 끝난 버전에서는 수정할 이유가 없어 막아둡니다.
- `lockVersion`은 JPA의 `@Version` 필드로, 버전 번호를 나타내는 비즈니스 필드 `versionNo`(v1, v2, v3...)와는 별개입니다. 동일 `TemplateVersion` 로우를 두 관리자가 동시에 편집할 때 낙관적 락으로 충돌을 감지합니다.
- `User`는 `@ManyToOne` 연관관계가 아니라 `id` 값만 저장하는 방식으로 참조됩니다(예: `TemplateVersion.createdBy`, `Contract.memberId`는 그냥 `Long`). 인증/인가 세부 사항은 10장을 참고하세요.

---

## 9. 상태 전이 (State Machine)

### 9.1 정상 흐름
```
DRAFT → REVIEW → APPROVED → PUBLISHED → ARCHIVED
              └→ REJECTED   (반려, 종단 상태 — 재작성은 새 DRAFT 버전을 분기해서 진행)
```

### 9.2 금지된 전이 (예시)
```
DRAFT → PUBLISHED    (X)  ← 승인 절차 없이 배포 불가
REVIEW → PUBLISHED   (X)  ← 반드시 APPROVED를 거쳐야 함
PUBLISHED → DRAFT    (X)  ← 배포된 버전은 역행 불가, 수정하려면 새 버전 생성
REJECTED → APPROVED  (X)  ← 반려된 버전은 그 자체로 되살릴 수 없음, 새 DRAFT 버전을 분기해야 함
```

### 9.3 부가 규칙

- **PUBLISHED 단일성**: 한 `Template`에는 동시에 하나의 `TemplateVersion`만 PUBLISHED 상태일 수 있습니다. 새 버전이 `APPROVED → PUBLISHED`로 전이되는 순간, 같은 Template의 기존 PUBLISHED 버전은 트랜잭션 내에서 자동으로 `ARCHIVED` 처리됩니다. 이 규칙은 수동 PUBLISH든 아래 "예약 발행"에 의한 자동 PUBLISH든 동일하게 적용됩니다(같은 서비스 메서드를 거치기 때문).
- **예약 발행**: 템플릿(버전)을 생성/수정할 때(`POST /api/templates`, `PUT /api/templates/{id}`) "사용 기간"(`validFrom`~`validTo`)을 선택적으로 함께 입력할 수 있습니다. 값을 지정하면 REVIEW→APPROVE는 그 내용과 사용 기간을 한 묶음으로 검토·승인하는 절차가 되고, REVIEW/APPROVE 어느 단계에서도 날짜를 다시 입력받지 않습니다. 승인(APPROVED) 이후 `validFrom`이 도래하면 스케줄러가 주기적으로(기본 60초, `scp.scheduled-publish.check-interval-ms`) APPROVED 상태이면서 `validFrom`이 지난 버전을 찾아 자동으로 PUBLISH 전이시킵니다. 날짜를 지정하지 않고 생성한 경우에는 기존과 동일하게 승인권자가 수동으로 PUBLISH 액션을 호출해야 합니다. 즉 예약 발행은 수동 PUBLISH를 대체하는 게 아니라 선택지를 하나 추가하는 것이며, `validFrom`이 설정돼 있어도 승인권자가 그 전에 수동으로 즉시 PUBLISH하는 것은 언제든 가능합니다. `validFrom`/`validTo`는 REVIEW/APPROVE/PUBLISH 이후에도(REJECTED·ARCHIVED 제외) 별도의 `PATCH .../validity-period` 엔드포인트로 계속 수정할 수 있습니다 — 실제 일정은 승인 후에도 바뀌곤 하기 때문입니다.
- **사용 기간 겹침 금지**: 같은 `Template`에 속한 `TemplateVersion`들 중 APPROVED 또는 PUBLISHED 상태인 버전들끼리는 사용 기간(`validFrom`~`validTo`)이 서로 겹칠 수 없습니다. 생성/수정 시(날짜를 지정한 경우) 및 `validity-period` 수정 시 둘 다 이 검증을 거칩니다. DRAFT·REVIEW·REJECTED·ARCHIVED 상태의 버전은 겹침 검사 대상에서 제외됩니다 — 아직 확정되지 않았거나(DRAFT/REVIEW) 더 이상 유효하지 않은(REJECTED/ARCHIVED) 기간까지 막을 이유가 없기 때문입니다. 이 검사는 **같은 Template 내에서만** 적용되며, `category`가 같다고 해서 서로 다른 Template끼리 겹침을 막지는 않습니다.
- **REVIEW 중 편집**: REVIEW 상태인 버전은 직접 수정할 수 없습니다. 관리자가 편집을 시작하면 해당 버전을 복사해 새 DRAFT 버전을 생성하고, REVIEW 중이던 버전은 그대로 승인 절차를 진행합니다. 즉 하나의 Template이 "REVIEW 중인 버전"과 "편집 중인 새 DRAFT 버전"을 동시에 가질 수 있습니다.
- **자기 승인 금지**: `REVIEW → APPROVED` 전이 시 요청자(`approvedBy`)가 해당 버전의 `createdBy`(또는 `reviewRequestedBy`)와 동일하면 전이를 거부합니다.
- **반려 흐름**: 검토자는 `REVIEW → REJECTED`로 전이시킬 수 있으며, 이때 `rejectionReason`을 필수로 입력해야 합니다(비어 있으면 전이 자체를 거부). `REJECTED`는 `ARCHIVED`와 마찬가지로 더 이상 다른 상태로 전이하지 않는 종단 상태입니다. 반려된 내용을 고치려면 해당 버전을 직접 되돌리지 않고, "REVIEW 중 편집"과 동일한 방식으로 새 DRAFT 버전을 분기 생성해 재작성합니다.
- **PUBLISHED 이후 불변성**: `status`가 `PUBLISHED`(또는 그 이후 `ARCHIVED`)로 전이된 버전은 `html`, 변수 구성 등 내용 필드에 대한 수정 메서드 자체를 노출하지 않습니다. setter를 두지 않고, 상태를 확인한 뒤 예외를 던지는 도메인 메서드로만 접근을 허용합니다.
- **동시 수정 충돌 감지**: `TemplateVersion`의 `lockVersion`(`@Version`)을 통해 낙관적 락을 적용합니다. 동시에 같은 버전을 수정하려는 요청은 `ObjectOptimisticLockingFailureException`으로 감지되어 클라이언트에 충돌 응답을 반환합니다.

### 9.4 구현 방식
- 상태 전이 규칙은 `enum` + `Map<현재상태, Set<허용된다음상태>>` 형태로 정의하고, Service 계층에서 전이 요청 시 규칙표를 조회해 검증합니다.
- 잘못된 전이 요청은 `IllegalStateTransitionException` 같은 커스텀 예외로 처리하고, `@ControllerAdvice`로 일관된 에러 응답을 반환합니다.
- 자기 승인 시도는 `SelfApprovalNotAllowedException` 등으로 별도 처리합니다.
- 반려 사유 누락은 `IllegalArgumentException`(400)으로 처리해 `REJECTED` 전이 자체가 성립하지 않도록 합니다.
- 상태가 `PUBLISHED`로 바뀌는 시점(및 기존 PUBLISHED 버전이 자동 ARCHIVED되는 시점)에 Redis 캐시를 갱신(또는 무효화)합니다.
- 예약 발행은 `@Scheduled` 폴링 컴포넌트가 담당합니다: "APPROVED이면서 `validFrom`이 오늘(`LocalDate.now()`) 이전이거나 같은 버전"을 주기적으로 조회해, 각 버전마다 PUBLISH를 수행하는 서비스 메서드를 호출합니다. 한 버전의 발행이 실패해도(예: 낙관적 락 충돌) 나머지 버전 처리를 막지 않도록 버전 단위로 예외를 격리합니다.
- 사용 기간 겹침 검사는 `validTo`가 포함(inclusive)이라는 전제 하에, null을 "그 방향으로 무제한"으로 취급하는 구간 비교(`aStart <= bEnd && bStart <= aEnd`)로 구현합니다. 예를 들어 한 버전이 6/30까지, 다음 버전이 6/30부터면 같은 날을 공유하므로 겹침으로 판정되고, 다음 버전이 7/1부터면 겹치지 않습니다. 겹침이 발견되면 어느 버전(`versionNo`)과 겹치는지 메시지에 포함한 `InvalidRequestException`(400)을 반환합니다.

---

## 10. 인증/인가 (Authentication & Authorization)

### 10.1 인증 방식
JWT(Json Web Token) 기반 Stateless 인증을 사용합니다. 서버에 세션을 두지 않고, 클라이언트는 매 요청마다 `Authorization: Bearer <token>` 헤더로 액세스 토큰을 전달합니다. 로그인 성공 시 서버는 사용자 id와 role을 클레임(payload)에 담은 액세스 토큰을 발급합니다. Refresh Token은 초기 스캐폴드 범위에서 제외했습니다 (14장 향후 확장 참고).

### 10.2 User 엔티티
| 필드 | 설명 |
|---|---|
| id (PK) | |
| email | 로그인 식별자, 유니크 |
| passwordHash | BCrypt로 해시된 비밀번호 (평문 저장 금지) |
| role | `EDITOR` / `APPROVER` / `USER` / `ADMIN` 중 하나 |
| createdAt | |

`role`은 3.2절 "보안" 요구사항(편집 권한과 승인 권한 분리)의 실제 구현체입니다: `TemplateVersion` 편집(POST/PUT `/api/templates/**`)은 EDITOR, 계약 생성(`/api/contracts/**`)은 USER 권한이 필요합니다. 상태 전이(PATCH `.../status`)는 URL만으로는 REVIEW 요청과 APPROVE/REJECT/PUBLISH/ARCHIVE 결정을 구분할 수 없어(요청 본문의 `action` 값에 따라 다름), `SecurityConfig`는 EDITOR/APPROVER/ADMIN 모두에게 엔드포인트 자체는 허용하고, `TemplateVersionController`가 실제 요청된 action을 보고 REVIEW는 EDITOR, 나머지(APPROVE/REJECT/PUBLISH/ARCHIVE)는 APPROVER 권한을 요구하도록 세분화해서 검사합니다. `ADMIN`은 모든 역할을 포함하는 상위 역할입니다.

### 10.3 인증 API
| Method | Endpoint | 설명 |
|---|---|---|
| POST | `/api/auth/register` | 회원가입 (email, password, role) |
| POST | `/api/auth/login` | 로그인 → JWT 액세스 토큰 발급 |

### 10.4 인증된 사용자와 도메인 필드의 연동
`TemplateVersion.createdBy/reviewRequestedBy/approvedBy/rejectedBy`, `Contract.memberId`는 클라이언트가 요청 본문에 임의로 적어 보내는 값이 아니라, JWT에서 추출한 인증된 사용자 id를 서버가 직접 채웁니다. 그렇지 않으면 9.3절의 자기 승인 금지 같은 규칙을 "요청 본문의 id만 다른 사람인 척 바꿔서" 우회할 수 있기 때문입니다.

### 10.5 알려진 단순화 (추후 보완 필요)
- 회원가입 시 `role`을 사용자가 직접 선택합니다. 실제 운영 환경에서는 APPROVER/ADMIN처럼 민감한 역할은 관리자 승인 없이 자가 등록할 수 없도록 별도의 초대/승격 절차가 필요합니다.
- Refresh Token, 토큰 폐기(로그아웃/블랙리스트) 메커니즘은 아직 없습니다. 액세스 토큰은 만료 전까지는 유효합니다.

---

## 11. API 명세 (요약)

| Method | Endpoint | 설명 |
|---|---|---|
| POST | `/api/auth/register` | 회원가입 (email, password, role) |
| POST | `/api/auth/login` | 로그인 → JWT 액세스 토큰 발급 |
| POST | `/api/templates` | 템플릿 생성 (`multipart/form-data`: title, category, `html` 또는 `file`(.docx) 중 하나, 사용 기간 `validFrom`/`validTo` 선택 — `yyyyMMdd` 형식, 예: `20260801` — v1 자동 생성). `html`/`file` 둘 다 있거나 둘 다 없으면 400. 사용 기간 지정 시 같은 Template의 APPROVED/PUBLISHED 버전과 겹치면 400 |
| GET | `/api/templates` | 템플릿 목록 조회 |
| GET | `/api/templates/{id}` | 템플릿 상세 조회 |
| PUT | `/api/templates/{id}` | 템플릿 수정 → 새 버전 생성 (`multipart/form-data`: `html` 또는 `file`(.docx) 중 하나, 사용 기간 `validFrom`/`validTo` 선택 — `yyyyMMdd`). html/file 상호 배타 및 겹침 검증 동일 적용 |
| GET | `/api/templates/{id}/versions` | 버전 이력 조회 |
| PATCH | `/api/templates/{id}/versions/{versionId}/status` | 상태 전이 요청 (REVIEW/APPROVE/REJECT/PUBLISH/ARCHIVE). REJECT 시 반려 사유(`reason`) 필수. REVIEW는 순수 제출 액션으로, 날짜 필드를 받지 않음(사용 기간은 생성/수정 시점에 이미 확정) |
| PATCH | `/api/templates/{id}/versions/{versionId}/validity-period` | 사용 기간(`validFrom`/`validTo`, JSON body — `yyyyMMdd` 형식 문자열) 수정 — REVIEW/APPROVE/PUBLISH 이후에도 가능(REJECTED/ARCHIVED 제외), 겹침 검증 동일 적용 |
| POST | `/api/templates/{id}/variables` | 변수 등록 |
| GET | `/api/templates/published` | PUBLISHED 템플릿 목록 (Redis 캐시 적용) |
| POST | `/api/contracts/preview` | 계약 미리보기 — 저장 없이 렌더링된 HTML만 반환 (검증은 생성과 동일) |
| POST | `/api/contracts` | 계약 생성 (templateVersionId + JSON 데이터). 등록된 필수 변수(default 값 없는 Variable)가 데이터에 없으면 400 |
| GET | `/api/contracts/{id}` | 계약 상세 및 PDF URL 조회 |
| GET | `/api/contracts/{id}/download` | PDF 다운로드 |

---

## 12. 기술 스택 선정 이유

| 기술 | 선정 이유 |
|---|---|
| Java 21 / Spring Boot | 상태 전이·검증 로직이 많은 도메인이라 타입 안정성과 예외 처리가 중요했고, 기존 실무 스택과의 연속성도 고려 |
| Spring Data JPA | Template–TemplateVersion–Contract 간 연관관계가 명확한 관계형 구조라 ORM 매핑이 적합 |
| Spring Security | 편집 권한과 승인 권한을 역할 기반으로 분리해야 하는 요구사항 충족 |
| JJWT | Stateless JWT 발급/검증을 위한 라이브러리. 세션 저장소 없이 여러 인스턴스(오토스케일링)에서 인증 상태를 공유할 수 있어 배포 환경(EC2/Docker)과 궁합이 좋음 |
| MySQL | 트랜잭션 무결성이 중요한 계약/버전 데이터에 적합, 관계형 제약조건 활용 |
| Redis | PUBLISHED 템플릿은 조회는 잦고 변경은 드문 데이터라 캐시 적합도가 높음 |
| Thymeleaf + OpenHTMLToPDF | 서버사이드에서 HTML을 그대로 PDF로 변환할 수 있어 템플릿 편집 결과와 최종 산출물의 일치성을 보장 |
| docx4j | 워드(.docx) 업로드 → HTML 변환. 순수 자바 라이브러리라 LibreOffice 같은 외부 프로그램을 서버에 설치할 필요가 없어 배포가 단순함 (jakarta 네임스페이스라 Spring Boot 3과도 호환) |
| Docker / AWS EC2 | 배포 환경 일관성 확보, 향후 오토스케일링 확장을 고려한 컨테이너화 |
| S3 | PDF와 같은 정적 바이너리 파일을 DB에 직접 저장하지 않고 분리해 DB 부하와 백업 비용을 줄임 |

**보여줄 수 있는 기술 포인트**: JPA 연관관계 설계, 상태 전이(State Machine) 구현, Strategy Pattern(요소 타입별 렌더링), Template Method(승인 프로세스 공통 흐름), JWT 인증/역할 기반 인가, Redis 캐시 무효화 전략, Docker/AWS 배포, PDF 렌더링, Spring Validation, 커스텀 예외 처리.

---

## 13. 트러블슈팅 예상 (미리 준비해두면 좋은 시나리오)

| 상황 | 원인 | 대응 방향 |
|---|---|---|
| PUBLISHED 템플릿 수정 시 캐시가 갱신되지 않아 옛 버전이 노출됨 | Redis 캐시 무효화 타이밍 누락 | 상태 전이 이벤트에 캐시 evict 로직을 명시적으로 연결 (또는 Spring의 `@CacheEvict` 활용) |
| 동시에 두 관리자가 같은 템플릿을 편집해 버전이 꼬임 | 동시 수정 충돌 미감지 | `TemplateVersion`의 `lockVersion`(`@Version`) 필드로 동시 수정 충돌 감지 (본 기획에 이미 반영, 9.3절 참고) |
| 이미 발급된 계약의 PDF 내용이 템플릿 수정 후 바뀌어 보임 | Contract가 Template을 참조(버전 미고정) | Contract는 반드시 TemplateVersion을 참조하도록 설계 (본 기획에 이미 반영) |
| 대용량 표/이미지가 포함된 템플릿의 PDF 변환이 느림 | 렌더링 엔진의 동기 처리 | 비동기 처리 + 상태 폴링(또는 WebSocket 알림) 구조 도입 검토 |
| 변수 타입 불일치로 렌더링 시 예외 발생 (예: date 필드에 문자열 입력) | 클라이언트 입력값 검증 부족 | Variable에 정의된 type 기준으로 서버 측 Bean Validation 및 커스텀 Validator 적용 (아직 미구현 — 아래 항목과 달리 "타입"까지는 검증하지 않음) |
| 필수 변수 값이 빠졌는데도 계약이 조용히 생성됨 (해당 자리만 빈 칸으로 렌더링) | 등록된 Variable과 계약 생성 시 넘어온 데이터를 대조하지 않음 | 계약 생성/미리보기 시 `Variable`을 조회해 `defaultValue`가 없는 변수가 데이터에 없으면 `InvalidRequestException`(400)으로 거부. `defaultValue`가 있는 변수는 누락 시 자동으로 채움 (본 기획에 이미 반영, `ContractLifecycleService#resolveEffectiveData`) |
| 워드로 만든 템플릿에서 `{{변수명}}`이 치환되지 않음 | 타이핑 도중 서식(굵게/색상 등)을 바꾸면 워드가 그 지점에서 텍스트를 별도 run으로 쪼개고, docx4j가 이를 `<span>{{pr</span><span>ice}}</span>`처럼 태그로 나눠 변환해 `PdfRenderService`의 정규식이 태그 경계를 못 건너뜀 | 운영 가이드로 안내: `{{변수명}}`은 서식 변경 없이 한 번에 입력. 근본적으로 막으려면 HTML 태그를 무시하고 텍스트 노드만 이어붙여 변수를 찾는 방식(jsoup 등)으로 `PdfRenderService`를 보강해야 함 (아직 미구현) |
| 상태 전이 API를 우회해 잘못된 상태값이 직접 저장됨 | 상태값을 단순 문자열/컬럼으로만 관리 | 상태 변경은 반드시 Service의 전이 검증 메서드를 통해서만 가능하도록 setter 미노출, JPA `@Enumerated` + 도메인 메서드로 캡슐화 |

---

## 14. 향후 확장 방향

- **전자서명 연동**: 체크박스/서명 요소를 실제 전자서명 서비스(예: 시프트, 도큐사인 API)와 연동
- **다국어 계약서 지원**: 템플릿에 언어별 버전을 두고, 변수 치환 시 로케일 기반 렌더링
- **알림/워크플로우 확장**: 승인 요청 시 담당자에게 Slack/이메일 알림 발송 (이벤트 기반 아키텍처로 확장)
- **감사 로그(Audit Log)**: 누가 언제 어떤 버전을 승인/반려했는지 이력을 별도 테이블로 관리해 규제 대응력 강화
- **템플릿 간 상속/모듈화**: 공통 조항(예: 표준 약관)을 공유 블록으로 분리해 여러 템플릿에서 재사용
- **멀티 테넌시**: 여러 기업/부서가 각자의 템플릿 세트를 독립적으로 관리할 수 있도록 테넌트 단위 분리
- **Refresh Token / 토큰 폐기**: 현재는 액세스 토큰만 발급하며 로그아웃·탈취 시 강제 무효화 수단이 없음. Refresh Token 발급과 Redis 기반 블랙리스트 도입 검토
- **역할 승격 절차**: 현재 회원가입 시 role을 자가 선택 가능. APPROVER/ADMIN 승격은 관리자 초대·검토를 거치도록 분리

---

## 참고: 면접 설명 포인트 요약

1. **왜 만들었는가**: 반복되는 계약서 양식 변경 요청의 운영 비용을 줄이기 위해
2. **왜 단순 CRUD가 아닌가**: 계약서는 법적 문서이므로 버전 고정(불변성)과 승인 없이는 배포되지 않는 구조가 필수였기 때문
3. **가장 핵심적으로 설계한 부분**: Contract가 Template이 아니라 TemplateVersion을 참조하도록 한 것 — 이 한 가지 결정이 "실무에서 쓸 수 있는 시스템"과 "장난감 CRUD"를 가르는 지점
