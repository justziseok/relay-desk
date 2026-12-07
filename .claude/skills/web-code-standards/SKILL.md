---
name: "web-code-standards"
description: "relay-desk 웹 프론트엔드(web/, Vite·React·TypeScript)의 코드 구조와 작성 규칙집: 네이밍, 컴포넌트 구조, Clean Architecture·DDD·포트/어댑터, 상태와 데이터, 에러 처리, 백엔드 연동(쿠키 리프레시 토큰, 스트리밍), 접근성, 테스트. web/의 .ts/.tsx 코드를 새로 만들거나 수정·리팩터링·리뷰할 때 사용. pstack의 architect, 구현, 리뷰 단계에서 web/ 코드를 다룰 때도 설계 입력으로 읽는다. 디자인·스타일 값은 제외. 백엔드(backend/)에는 쓰지 않는다."
---

# Web Code Standards

relay-desk 웹 프론트엔드를 확장 가능하고 테스트하기 쉽게 만드는 코드 표준이다. React 웹 앱 전반에 쓰는 범용 규칙을 바탕으로, 맨 앞의 "relay-desk에서 정한 것"과 "백엔드 연동"에 이 프로젝트의 결정을 더했다.

원본은 alexandrebenkendorf/agents-playbooks의 `code-standards`와 `react-component-structure`(MIT, [UPSTREAM_LICENSE](UPSTREAM_LICENSE))이다. 이전 프로젝트에서 React Native용으로 바꿨던 것을 다시 웹 기준으로 정리했다.

relay-desk는 사내 관리 도구이고 지원 직무는 백엔드다. 화면은 정확하게 동작하고 실패 상태를 빠뜨리지 않는 데 집중하고, 화려한 UI나 프론트엔드 최적화에 시간을 쓰지 않는다.

## relay-desk에서 정한 것

범용 규칙이 여러 선택지를 열어 둔 곳은 아래로 고정한다. 바꿀 때는 type:decision Issue와 ADR을 남긴다.

| 주제 | 결정 | 근거 |
|---|---|---|
| 앱 기반 | Vite + React + TypeScript 단일 페이지 앱 | 로그인 뒤에만 쓰는 사내 도구라 검색 노출과 서버 렌더링이 필요 없다 |
| 라우팅 | React Router. 라우트 정의는 `src/app/routes/` 한 곳에 둔다 | 웹 표준 선택지 |
| 서버 상태 | TanStack Query. 캐시 키 팩토리를 처음부터 넣는다 | 9장 |
| UI 컴포넌트 | shadcn/ui(Radix 기반) + Tailwind. 스타일 값 규칙은 이 문서 범위 밖이다 | 표, 대화상자, 폼을 빨리 만들고 접근성을 기본으로 얻는다 |
| 폼 | React Hook Form + zod | 9장, 5장 |
| 토큰 저장 | 액세스 토큰은 메모리에만, 리프레시 토큰은 백엔드가 내려주는 HttpOnly 쿠키 | 백엔드 연동 |
| 개발 서버 | Vite `server.proxy`로 `/api`를 백엔드에 넘긴다. 운영도 같은 출처로 서빙한다 | `SameSite=Strict` 쿠키가 동작하려면 같은 출처여야 한다 |
| 단위·컴포넌트 테스트 | Vitest + React Testing Library + MSW | [references/testing.md](references/testing.md) |
| E2E | Playwright. 역할·라벨로 찾고, 안 될 때만 `data-testid` | 12장 |
| 기능 폴더 이름 | 백엔드 컨텍스트와 같게: `auth`, `chat`, `gateway`, `guard`, `usage`, `template`, `audit` | 같은 개념에 같은 이름(1-5) |
| 자동 검사 | `web/`을 만들 때 `tsc` strict와 ESLint 레이어 규칙([references/automation.md](references/automation.md))을 처음부터 넣는다 | 규칙을 사람보다 도구가 먼저 잡게(13장) |

**화면과 기능 폴더** (화면 ID는 서비스 개요 문서 기준)

| 화면 | 기능 폴더 | 페이지 컴포넌트 |
|---|---|---|
| S-01 로그인·가입 | `auth` | `LoginPage`, `SignupPage` |
| S-02 채팅 | `chat` | `ChatPage` |
| S-03, S-04 템플릿 목록·편집 | `template` | `TemplateListPage`, `TemplateEditPage` |
| S-05 내 사용량 | `usage` | `MyUsagePage` |
| S-06 문의하기 | `support` (확장 단계) | `SupportPage` |
| S-07 관리 대시보드 | `audit` | `AdminDashboardPage` |
| S-08 사용자·부서 관리 | `auth` | `MemberAdminPage` |
| S-09 모델 관리 | `gateway` | `ModelAdminPage` |
| S-10 민감정보 정책 | `guard` | `PiiPolicyPage` |
| S-11 감사 로그 | `audit` | `AuditLogPage` |
| S-12 문의 관리 | `support` (확장 단계) | `SupportAdminPage` |

**아직 정하지 않은 것** (정할 때까지 괄호 안을 기본값으로 쓴다)

- 엔티티·값 객체 표현(7-6의 두 방식 중 `type` + 순수 함수. pstack `typescript-best-practices`의 판별 유니온과 잘 맞는다)
- 전역 클라이언트 상태(`useState`와 Context. 전역 스토어 라이브러리는 필요해질 때 정한다)
- API 타입 생성(백엔드 OpenAPI 명세가 생기면 `openapi-typescript`로 생성한다. 그 전에는 `infrastructure/dto`에 손으로 쓰고 zod로 검증한다)
- 응답 스트리밍 형식(백엔드 스킬의 "응답 스트리밍"과 함께 정한다. 그 전에는 응답을 한 번에 받는다)

## 백엔드 연동

백엔드 규칙은 `backend-architecture` 스킬에 있다. 웹은 아래를 맞춘다.

- **용어:** 백엔드 용어 사전(`.claude/skills/backend-architecture/references/contexts.md`)과 같은 단어를 쓴다. 예: 예약은 `reservation`, 대체 모델 사용 여부는 `fallbackUsed`, 마스킹 건수는 `maskedCount`, 환산 비용은 `costMicros`.
- **에러:** 백엔드 에러 응답은 `{ code, message }`이고 HTTP 상태로 종류가 나뉜다. `core/http` 어댑터에서 아래처럼 `AppError`로 바꾸고, 서버의 `code`(예: `QUOTA_EXCEEDED`, `BLOCKED_BY_POLICY`)는 `serverCode`로 함께 넘긴다. 화면은 HTTP 상태를 직접 보지 않는다(11장).

  | HTTP | AppErrorCode | 화면에서 |
  |---|---|---|
  | 400 | `INVALID` | 입력 옆에 메시지. `BLOCKED_BY_POLICY`면 "민감정보가 있어 보내지 않았습니다"를 보여 주고 입력은 지우지 않는다 |
  | 401 | `UNAUTHORIZED` | `serverCode`로 나눈다. `INVALID_CREDENTIALS`(로그인 실패)면 로그인 폼에 "이메일 또는 비밀번호가 맞지 않습니다"를 보이고 재발급하지 않는다. `REFRESH_TOKEN_INVALID`(재발급 실패)면 메모리 토큰을 지우고 로그인 화면으로. 본문이 없으면(Spring Security가 액세스 토큰 오류에 빈 본문으로 응답) 재발급 흐름으로 |
  | 403 | `FORBIDDEN` | 권한 없음 안내 |
  | 404 | `NOT_FOUND` | 없음 안내. 남의 대화도 404로 온다 |
  | 409 | `CONFLICT` | 상태가 바뀌었으니 다시 불러오라는 안내 |
  | 429 | `RATE_LIMITED` | `QUOTA_EXCEEDED`면 이번 달 한도 소진 안내와 사용량 화면 링크, 아니면 잠시 뒤 다시 시도 |
  | 502 | `EXTERNAL` | 모든 모델이 응답하지 않음. 다시 시도 버튼 |
  | 그 밖의 5xx | `UNKNOWN` | 일반 오류 |
  | 응답 없음, 타임아웃 | `NETWORK` | 연결 확인 안내 |

- **인증 토큰:** 액세스 토큰(30분 JWT)은 `core/http`의 메모리 변수에만 두고 `Authorization: Bearer` 헤더로 보낸다. `localStorage`, `sessionStorage`, 일반 쿠키에 두지 않는다. XSS가 나면 그대로 읽힌다. 리프레시 토큰은 브라우저가 HttpOnly 쿠키로 들고 있으므로 자바스크립트는 손대지 않는다. 재발급(`POST /api/v1/auth/refresh`)과 로그아웃만 `credentials: 'include'`로 부른다.
- **새로고침:** 페이지를 새로고침하면 메모리의 액세스 토큰이 사라진다. 앱 시작 때 재발급을 한 번 부르고, 성공하면 로그인 상태로, 실패하면 로그인 화면으로 보낸다. 그동안은 전체 로딩을 보여 주고 보호된 화면을 그리지 않는다.
- **401 처리:** 로그인(`/auth/login`)과 재발급(`/auth/refresh`)이 아닌 요청이 401을 받으면 재발급을 한 번 하고 원래 요청을 한 번 다시 보낸다. 로그인과 재발급의 401은 재발급을 부르지 않는다(무한 반복 방지). 재발급도 실패하면 메모리 토큰을 지우고 로그인 화면으로 보낸다.
- **재발급은 한 번에 하나만:** 백엔드 리프레시 토큰은 한 번 쓰면 사라진다. 요청 여러 개가 동시에 401을 받아도 재발급 요청은 하나만 보내고, 나머지는 그 Promise를 기다린다. 동시에 보내면 첫 요청만 성공하고 나머지는 로그아웃된다.
- **역할과 부서:** 메뉴를 숨기는 데만 액세스 토큰의 `role`, `dept` 클레임을 쓴다. 화면에서 숨겨도 진짜 검사는 서버가 한다. 요청 본문에 memberId나 부서를 넣지 않는다.
- **민감정보:** 사용자가 입력한 메시지 원문을 `localStorage`, 콘솔, 분석 도구, 에러 리포트에 남기지 않는다. 임시 저장이 필요하면 메모리에만 둔다. 화면에 보여 주는 질문은 서버가 돌려준 마스킹된 본문이다.
- **사용량과 비용:** 남은 한도, 비용은 서버 응답 값을 그대로 보여 준다. 웹에서 토큰 수를 계산하지 않는다. 비용은 `costMicros`를 표시할 때만 달러로 바꾼다.

## pstack과 함께 쓰기

작업 흐름은 pstack(`poteto-mode`, architect, tdd, 리뷰 등)을 따른다. 이 스킬은 그 흐름 안에서 웹 코드를 어디에 어떤 모양으로 둘지 정할 때 참고하는 규칙집이다. architect가 "변경이 닿는 시스템"을 추적할 때 이 문서를 함께 읽고, 두 가지 모양을 그릴 때도 둘 다 이 규칙 안에서 그린다.

pstack에 맡기는 것:

- **TypeScript 세부 규칙:** pstack `typescript-best-practices`를 먼저 따른다. 5장은 거기에 없는 보충 규칙만 담는다.
- **주석:** pstack `no-comments` 기준을 따른다(외부 플랫폼·라이브러리 제약, 공개 API 계약, 라이선스만 남긴다).
- **나머지 원칙:** 최소 diff, 경계 검증, 판별 유니온, 결과로 증명하기 등은 pstack 그대로다.

pstack 원칙을 덮어쓰는 예외는 두 가지뿐이다.

1. **의도한 경계는 합치지 않는다.** 7-5의 포트(원격 API, 브라우저 저장소, 시간)와 그 어댑터, `core/di`의 composition root는 실제 구현이 하나뿐이어도 Minimize Reader Load나 Laziness Protocol의 인라인 대상이 아니다. 테스트의 페이크와 MSW가 두 번째 구현이다. 그 밖의 전달만 하는 래퍼에는 pstack 원칙을 적용한다.
2. **컨벤션을 바꾸는 재설계는 제안만 한다.** architect나 Redesign from First Principles가 7-3 폴더 구조나 7-2 레이어 자체를 바꾸는 모양을 고르면 구현하지 않는다. 이유와 두 모양을 정리해 type:decision Issue로 넘기고, 이번 작업은 현재 구조 안에서 진행한다.

domain과 use case를 바꾸면 단위 테스트를 같이 작성하는 규칙([references/testing.md](references/testing.md))은 pstack `tdd`(테스트를 먼저 쓸지)와 별개로 유지한다.

## AI가 만든 코드 검증

AI 코딩 도구가 만든 화면 코드에서 자주 틀리는 곳은 실패 상태, 토큰 처리, 접근성이다. 테스트가 통과해도 14장 체크리스트를 직접 확인한다. 잘못을 찾아 고쳤으면 PR 본문의 "AI 검증" 항목에 무엇이 틀렸고, 어떻게 찾았고, 어떻게 고쳤는지 한 줄씩 적는다.

## 0. 적용 원칙

- **프로젝트에 이미 정한 규칙이 있으면 그것을 우선한다.** 이 문서는 정해지지 않은 부분의 기본값이다. 충돌하면 프로젝트 규칙을 따르고 차이를 알린다.
- **범위 밖:** 색상, 타이포, 간격, 애니메이션 같은 디자인·스타일 규칙.
- 리팩터링으로 파일을 옮기거나 지우면 결과 보고에 목록으로 적는다. git에 커밋되지 않은 파일을 지울 때는 되돌릴 수 없다는 점을 먼저 알린다.

### 작업별로 볼 섹션

| 작업 | 볼 섹션 |
|---|---|
| 이름 정하기 | 1. 네이밍 |
| 새 컴포넌트·페이지 | 1, 2 |
| 유틸·헬퍼 함수 | 4. 헬퍼 함수 |
| 타입 정의 | 5. TypeScript |
| 폴더 구조·레이어 결정 | 7. 아키텍처 |
| 백엔드 API 호출, 에러, 토큰 | 백엔드 연동 |
| pstack 워크플로 안에서 쓸 때 | pstack과 함께 쓰기 |
| 브라우저 API(저장소, 클립보드) | 8. 브라우저 API |
| 목록이 느림, 번들이 큼 | 10. 성능 ([references/performance.md](references/performance.md)) |
| 코드 리뷰 | 3, 6, 14 체크리스트 |

---

## 1. 네이밍

### 1-1. 요약표

| 대상 | 규칙 | 예시 |
|---|---|---|
| 컴포넌트 | PascalCase | `ModelSelect` |
| 컴포넌트 파일 | PascalCase, 컴포넌트명과 동일 | `ModelSelect.tsx` |
| 페이지 컴포넌트 | `~Page` 접미사 | `ChatPage` |
| 레이아웃 컴포넌트 | `~Layout` 접미사 | `AdminLayout` |
| 훅 | camelCase, `use` 접두사 | `useSendMessage.ts` |
| 기능·도메인 폴더 | kebab-case | `chat/`, `usage/` |
| 복합 컴포넌트 폴더 | PascalCase (공개 컴포넌트 1개 + 비공개 하위) | `MessageList/` |
| 함수형 유틸 파일 | kebab-case | `format-cost.ts` |
| 유틸 클래스·서비스 | PascalCase | `TokenRefresher.ts` |
| 타입·인터페이스 | PascalCase | `Message`, `MemberRole` |
| 도메인 엔티티·값 객체 | PascalCase, 파일명 = 타입명 | `domain/entities/Conversation.ts` |
| 포트(인터페이스) | `~Port` 또는 `~Repository` | `ClockPort`, `ConversationRepository` |
| 어댑터 | `<구현방식><포트명>` | `HttpConversationRepository`, `MemoryTokenStore` |
| use case | PascalCase + `UseCase`, 또는 동사형 함수 | `SendMessageUseCase`, `sendMessage` |
| 상수 | UPPER_SNAKE_CASE | `MAX_MESSAGE_LENGTH` |
| `data-testid` | kebab-case, `<페이지>-<요소>` | `chat-send-button` |

### 1-2. 라우트

- URL 경로는 **kebab-case**: `/admin/audit-logs`.
- 경로 파라미터는 camelCase: `/conversations/:conversationId`.
- 라우트 정의는 `src/app/routes/`에만 둔다. 페이지는 각 기능의 `presentation/pages/`에 있고, 라우트 파일은 그것을 import해 연결만 한다.
- 관리 화면은 `/admin/*` 아래에 두고 `AdminLayout` 하나에서 역할을 확인한다.

### 1-3. 복합 컴포넌트 폴더

```txt
chat/presentation/components/
  MessageList/
    MessageList.tsx      # 공개 컴포넌트
    MessageBubble.tsx    # 비공개 하위 컴포넌트
    index.ts             # 공개 컴포넌트만 export
```

- PascalCase 폴더는 **공개 컴포넌트 하나**를 나타낸다.
- `index.ts`는 공개 컴포넌트만 명시적으로 export한다. 하위 컴포넌트는 내부 구현이다.

### 1-4. 접두사 규칙

| 접두사 | 용도 | 예시 |
|---|---|---|
| `use` | 훅 | `useAuth` |
| `is` / `has` / `can` / `should` | 불리언 | `isLoading`, `canSubmit` |
| `get` | 동기 조회 | `getRemainingTokens` |
| `fetch` | 비동기 원격 조회 | `fetchConversations` |
| `handle` | 컴포넌트 안의 이벤트 처리 함수 | `handleSubmit` |
| `on` | 이벤트 콜백 props | `onClick`, `onSubmit` |
| `render` | JSX 반환 함수 | `renderRow` |
| `create` | 팩토리 | `createHttpClient` |
| `validate` / `format` / `parse` | 검증·포맷·파싱 | `validateTemplate`, `formatCost` |

### 1-5. 원칙

- 이름은 **의도**를 드러낸다. 구현 방식이 아니다.
- 도메인 용어는 **유비쿼터스 언어**로 통일한다. 백엔드와 같은 단어를 쓰고, 한 개념에 이름을 여러 개 붙이지 않는다.
- 파일명, 폴더명, export 심볼이 **같은 이야기**를 해야 한다.
- 의미 없는 이름 금지: `data`, `info`, `temp`, `utils.ts`, `helpers.ts`, `common.ts`.

---

## 2. 컴포넌트 구조

### 2-1. function 선언을 쓴다

```tsx
// ❌ Don't
const UsageBar: React.FC<Props> = ({ used, limit }) => <div>{used}</div>;

// ✅ Do
interface UsageBarProps {
  usedTokens: number;
  limitTokens: number;
}

export function UsageBar({ usedTokens, limitTokens }: UsageBarProps) {
  return (
    <section aria-label="이번 달 사용량">
      <progress value={usedTokens} max={limitTokens} />
      <p>{usedTokens.toLocaleString()} / {limitTokens.toLocaleString()} 토큰</p>
    </section>
  );
}
```

이유: 에러 스택에 이름이 잘 보이고, 호이스팅되며, `React.FC`의 암묵적 `children`과 제네릭 문제를 피한다.

- props 타입은 `<컴포넌트명>Props`로 짓는다.
- 파일 하나에 export하는 컴포넌트는 하나다.
- named export를 쓴다. `React.lazy`로 불러오는 페이지도 named export를 `lazy(() => import(...).then(...))`로 감싼다.

### 2-2. 단일 책임

- 컴포넌트는 한 가지 일만 한다. 설명하는 데 "그리고"가 들어가면 나눈다.
- **페이지는 조립만** 한다: 데이터 훅 호출, 하위 컴포넌트 배치, 경로 이동 연결.
- 표시 컴포넌트는 props만 받아 그린다. 데이터 패칭, 브라우저 API 호출을 하지 않는다.
- 로딩·에러·빈 상태를 항상 처리한다.

```tsx
// ❌ Don't: 패칭, 가공, 표시가 한 컴포넌트에
export function AuditLogPage() {
  const [logs, setLogs] = useState<AuditLog[]>([]);
  useEffect(() => {
    fetch('/api/v1/admin/audit-logs').then((r) => r.json()).then(setLogs);
  }, []);
  // ...200줄
}

// ✅ Do: 페이지는 조립, 데이터는 훅, 표시는 하위 컴포넌트
export function AuditLogPage() {
  const { logs, isPending, error } = useAuditLogs(filters);
  if (isPending) {
    return <TableSkeleton />;
  }
  if (error) {
    return <ErrorView error={error} />;
  }
  if (logs.length === 0) {
    return <EmptyView message="조건에 맞는 기록이 없습니다" />;
  }
  return <AuditLogTable logs={logs} onSelect={handleSelect} />;
}
```

### 2-3. 라우트 파일은 얇게

```tsx
// src/app/routes/ConversationRoute.tsx
export function ConversationRoute() {
  const { conversationId } = useParams();
  const id = parseConversationId(conversationId);
  if (!id) {
    return <NotFoundPage />;
  }
  return <ChatPage conversationId={id} />;
}
```

- 라우트 파일에는 파라미터 읽기와 검증, 페이지 렌더링, 라우트 가드만 둔다.
- 경로 파라미터와 쿼리스트링은 문자열이다. 경계에서 숫자·유니온으로 파싱한다(5장).

### 2-4. 헬퍼 함수 위치

**컴포넌트 파일에 둔다 (컴포넌트 아래쪽에):**
- 이 컴포넌트에서만 쓰고, 1~5줄이며, 단순 포맷·변환이다.

**별도 파일로 뺀다:**
- 2개 이상 컴포넌트에서 쓴다.
- 10줄이 넘는다.
- 비즈니스 규칙이다 → `domain/`
- 따로 테스트해야 한다.

컴포넌트 위에 헬퍼를 여러 개 쌓지 않는다. 파일을 열면 컴포넌트가 먼저 보여야 한다.

### 2-5. 파일 내부 순서

1. import
2. props 타입
3. export 컴포넌트
4. 비공개 하위 컴포넌트
5. 짧은 헬퍼 함수

### 2-6. 웹 컴포넌트 규칙과 접근성

- 누르는 요소는 `<button type="button">`, 이동은 `<a>`(React Router `Link`)로 만든다. `div`에 `onClick`을 달지 않는다. 키보드와 스크린리더가 쓸 수 없다.
- 폼 안의 제출 버튼만 `type="submit"`이다. 폼 제출은 `<form onSubmit>`으로 받는다.
- 입력에는 `<label>`을 연결한다. shadcn/ui의 `Form`, `Label`을 쓰면 연결된다.
- 아이콘만 있는 버튼에는 `aria-label`을 단다.
- 조건부 렌더링에 숫자를 `&&`로 쓰지 않는다. `0`이 화면에 그대로 찍힌다.

```tsx
// ❌ maskedCount가 0이면 "0"이 보임
{maskedCount && <MaskedBadge count={maskedCount} />}

// ✅
{maskedCount > 0 && <MaskedBadge count={maskedCount} />}
```

- 렌더 중에 무거운 계산이나 부수 효과를 넣지 않는다.
- 동작이 정해지지 않은 요소는 누를 수 있게 만들지 않는다. 핸들러(`onClick`)를 선택 prop으로 두고, 없으면 버튼 대신 일반 요소로 렌더링한다.
- 처리 중인 제출 버튼은 비활성화하고 처리 중임을 표시한다. 메시지 전송은 한도를 예약하므로 두 번 눌려 두 번 나가면 안 된다.
- 사용자 입력이나 모델 응답을 `dangerouslySetInnerHTML`로 넣지 않는다. 모델 응답의 마크다운을 그릴 때는 HTML을 허용하지 않는 렌더러를 쓴다.

---

## 3. 일반 코드 규칙

### 3-1. 함수 설계

- 화살표 함수보다 **이름 있는 function 선언**을 선호한다 (콜백 인라인은 예외).
- 함수 이름은 **동작(동사)** 으로: `calculateRemaining`, `sendMessage`.
- 파라미터는 3개 이하. 넘으면 객체 하나로 받는다.
- **플래그 파라미터 금지.** 분기마다 함수를 나눈다. 여기서 플래그는 함수의 동작을 바꾸는 boolean 인자를 말한다. pstack Laziness Protocol의 "결정을 한 곳에서 내리고 결과를 단순한 값으로 넘긴다"는 계산된 결과 값을 넘기는 것이라 이 규칙과 부딪히지 않는다.

```ts
// ❌ Don't
function saveTemplate(template: Template, isDraft: boolean) {}

// ✅ Do
function saveTemplate(template: Template) {}
function saveTemplateDraft(template: Template) {}
```

### 3-2. 명령-조회 분리 (CQS)

- 값을 돌려주는 함수는 상태를 바꾸지 않는다. 상태를 바꾸는 함수는 값을 돌려주지 않는다.

### 3-3. 제어 흐름

- **early return**으로 중첩을 없앤다. 중첩은 2단계까지.
- return 뒤의 `else`는 쓰지 않는다.
- 제어문은 한 줄이어도 **항상 중괄호**를 쓴다.

```ts
// ❌ Don't
if (!member) return null;

// ✅ Do
if (!member) {
  return null;
}
```

### 3-4. 크기와 범위

- 함수는 5~20줄을 목표로 한다.
- 변수는 쓰는 곳 가까이, 가장 좁은 범위에 선언한다.
- 한 줄에 변수 하나만 선언한다.
- 함수 안에 빈 줄을 넣지 않는다. 빈 줄이 필요할 만큼 길면 함수를 나눈다.

### 3-5. 매직 넘버와 주석

- 매직 넘버는 이름 있는 상수로 뺀다: `const MAX_MESSAGE_LENGTH = 8_000;` (백엔드 검증값과 같게)
- 주석은 pstack `no-comments` 기준을 따른다. 무엇을 하는지는 이름으로 드러내고, 주석은 우리가 바꿀 수 없는 외부 제약(브라우저, 라이브러리, 프로토콜)이나 공개 API 계약에만 쓴다.
- `console.log`를 커밋하지 않는다. 운영 빌드에 그대로 남고, 메시지 원문이 찍히면 민감정보가 브라우저에 남는다.

```ts
// ❌ 사용량 비율을 계산한다
const ratio = used / limit;

// ✅ Spring Security는 토큰 오류에 빈 본문으로 401을 보낸다
const body = response.status === 401 ? null : await response.json();
```

### 3-6. Clean Code

- **의미 있는 이름:** 이름만 보고 역할을 알 수 있어야 한다.
- **한 가지 일:** 함수·컴포넌트·훅 모두.
- **에러 코드보다 예외:** 실패는 `throw`하거나 타입이 있는 결과(`Result`)로 돌려준다. `-1`, `null`로 실패를 숨기지 않는다.
- **DRY:** 같은 로직이 세 번 나오면 뺀다. 두 번은 지켜본다.
- **부수 효과 피하기:** 이름에 드러나지 않는 상태 변경을 하지 않는다.
- 여러 OR 조건은 배열로 모아 읽기 쉽게:

```ts
const hasAnyError = [nameError, contentError, scopeError].some(Boolean);
```

---

## 4. 헬퍼 함수

### 4-1. 종류

| 종류 | 역할 | 예시 | 위치 |
|---|---|---|---|
| Formatter | 표시용 변환 | `formatCost`, `formatDateTime` | `shared/lib/` |
| Validator | 입력 검증 | `isTemplateVariable` | 비즈니스 규칙이면 `domain/` |
| Parser | 형식 변환 | `parseConversationId` | `shared/lib/` |
| Calculator | 표시용 계산 | `calculateUsageRatio` | `domain/` |
| Guard | 타입 좁히기 | `isDefined`, `isAppError` | `shared/lib/` |

### 4-2. 규칙

- **순수 함수**로 만든다. 같은 입력에 같은 출력, 외부 상태 변경 없음.
- 이름은 동작으로, 시그니처는 단순하게.
- 헬퍼는 React와 브라우저 API를 import하지 않는다. 그래야 어디서나 쓰고 쉽게 테스트한다.
- 날짜·숫자·비용 포맷은 **한 함수로만** 한다. 페이지마다 따로 포맷하지 않는다. 날짜는 `Asia/Seoul` 기준 `Intl.DateTimeFormat`으로.

### 4-3. 구성

- `shared/lib/` 아래 평평하게 시작한다. 파일이 10개를 넘으면 종류별 폴더(`formatters/`, `parsers/`)에 각각 `index.ts` 배럴을 둔다.
- 새 유틸을 만들면 배럴 `index.ts`에 export를 추가한다. 깊은 경로로 import하지 않는다.

### 4-4. 안티패턴

- ❌ `utils.ts` 하나에 수백 줄 몰아넣기
- ❌ 감싸는 의미가 없는 한 줄짜리 헬퍼
- ❌ 포맷과 비즈니스 계산을 한 함수에 섞기

---

## 5. TypeScript

TypeScript 규칙은 pstack `typescript-best-practices`(판별 유니온, 브랜드 타입, `unknown`, `as` 금지, `satisfies`, 경계에서 파싱, 스키마에서 타입 추론, 객체 인자 등)를 먼저 따른다. 아래는 거기에 없는 보충 규칙이다.

- `tsconfig`는 `strict: true`, `noUncheckedIndexedAccess: true`로 둔다.
- 웹에서 신뢰하지 않는 입력: 서버 응답, `JSON.parse`, **경로 파라미터와 쿼리스트링**, **`localStorage`에서 읽은 값**, 폼 입력. 모두 경계에서 zod로 검증한다.
- export하는 함수, 포트(인터페이스), 공개 훅은 반환 타입을 명시한다. 내부 함수는 추론에 맡긴다.
- 객체 모양은 `interface`, 유니온·튜플·원시 타입 별칭·매핑 타입은 `type`으로 쓴다.
- `enum` 대신 문자열 리터럴 유니온을 쓴다: `type MemberRole = 'MEMBER' | 'DEPT_ADMIN' | 'ADMIN'`. 백엔드 enum 값과 철자를 같게 한다.
- `null | undefined`는 `Nullable<T>`로 통일한다.

```ts
type Nullable<T> = T | null | undefined;
```

- 서버 DTO와 도메인 타입을 분리하고, 변환은 어댑터(infrastructure)에서 한다.
- 서버의 `long`(id, 토큰 수, `costMicros`)은 자바스크립트 `number`로 받는다. 이 서비스의 값은 `Number.MAX_SAFE_INTEGER`를 넘지 않는다. 넘을 수 있는 값이 생기면 문자열로 받도록 백엔드와 맞춘다.

---

## 6. SOLID (웹 관점)

| 원칙 | 웹에서 이렇게 적용 |
|---|---|
| **S** 단일 책임 | 페이지는 조립, 훅은 데이터·상태, 표시 컴포넌트는 그리기, 어댑터는 외부 연동 |
| **O** 개방-폐쇄 | 변형은 props·컴포지션으로 확장한다. 컴포넌트 안에 `if (role === ...)` 분기를 계속 추가하지 않는다 |
| **L** 리스코프 치환 | 같은 포트의 어댑터는 서로 바꿔 끼워도 동작해야 한다 (HTTP ↔ 페이크) |
| **I** 인터페이스 분리 | 거대한 `ApiService` 대신 기능별 `ConversationRepository`, `UsageRepository`로 나눈다. 컴포넌트 props도 필요한 것만 받는다 |
| **D** 의존성 역전 | 도메인·use case는 `fetch`가 아니라 포트에 의존한다. 구현은 composition root에서 주입한다 |

```ts
// ❌ use case가 fetch에 직접 의존
export async function sendMessage(conversationId: number, content: string) {
  const response = await fetch(`/api/v1/conversations/${conversationId}/messages`, { method: 'POST' });
  // ...
}

// ✅ 포트에 의존
export interface ConversationRepository {
  sendMessage(input: SendMessageInput): Promise<SentMessage>;
}

export async function sendMessage(deps: { conversations: ConversationRepository }, input: SendMessageInput) {
  return deps.conversations.sendMessage(input);
}
```

SOLID는 복잡도가 생긴 곳에 적용한다. 단순한 페이지에 추상화를 미리 만들지 않는다.

---

## 7. 아키텍처: Clean Architecture + DDD + 포트/어댑터

### 7-1. 핵심 규칙

**의존성은 항상 안쪽(domain)으로.** 안쪽 레이어는 바깥 레이어를 모른다.

```
presentation(페이지·컴포넌트·훅) ──▶ application(use case, 포트 정의) ──▶ domain(엔티티·규칙)
                                            ▲
infrastructure(HTTP·브라우저 저장소 어댑터) ─┘ (포트를 구현)
```

### 7-2. 레이어

| 레이어 | 역할 | 의존 가능 | 금지 |
|---|---|---|---|
| **domain** | 엔티티, 값 객체, 표시용 규칙, 도메인 에러 | 없음 | React, 브라우저 API, HTTP, 저장소 |
| **application** | use case, 포트(인터페이스) 정의 | domain | React, 구체 구현 |
| **infrastructure** | 포트 구현(어댑터), DTO ↔ 도메인 변환, zod 스키마 | application, domain | 화면 상태, 비즈니스 판단 |
| **presentation** | 페이지, 컴포넌트, 훅 | application, domain | `fetch`·브라우저 저장소 직접 호출 |

### 7-3. 폴더 구조: 기능 우선 + 기능 안의 레이어

```
web/src/
├── app/                      # 앱 루트, Provider, 라우트 정의(routes/)
├── features/
│   └── <feature-name>/       # auth, chat, gateway, guard, usage, template, audit
│       ├── presentation/
│       │   ├── pages/
│       │   ├── components/
│       │   └── hooks/
│       ├── application/
│       │   ├── ports/
│       │   └── use-cases/
│       ├── domain/
│       │   ├── entities/
│       │   └── value-objects/
│       ├── infrastructure/
│       │   ├── adapters/
│       │   ├── dto/
│       │   └── mappers/
│       └── index.ts          # 기능의 공개 API
├── core/                     # 앱 전역 기반 (비즈니스 규칙 없음)
│   ├── di/                   # composition root
│   ├── http/                 # HTTP 클라이언트, 토큰, 재발급, 에러 변환
│   ├── auth/                 # 세션 상태(로그인 여부, 역할), 라우트 가드
│   └── errors/
└── shared/                   # 기능 공통 순수 UI·유틸
    ├── ui/                   # shadcn/ui 컴포넌트
    └── lib/
```

- 기능 밖에서는 `features/<name>/index.ts`로만 가져온다. 다른 기능의 내부 파일을 직접 import하지 않는다.
- 쓰지 않는 레이어 폴더는 만들지 않는다. 대부분의 관리 화면은 조회 위주라 presentation + infrastructure + domain만으로 충분하다.
- `shared/`에는 비즈니스 의미가 없는 것만 둔다. 의미가 생기면 해당 기능의 domain으로 옮긴다.

### 7-4. use case를 만드는 기준

다음 중 하나에 해당할 때만 만든다. 아니면 훅에서 어댑터를 바로 쓴다.

- 포트 두 개 이상을 순서대로 조합한다.
- 구현을 바꿔 끼울 수 있어야 한다.
- 성공·실패·취소·재시도 분기가 있어 테스트로 고정해야 한다.

relay-desk에서 처음 만들 use case는 로그인(로그인 → 세션 저장)과 앱 시작 시 세션 복구(재발급 → 내 정보 조회) 정도다. 메시지 전송은 서버가 흐름을 조율하므로 웹은 어댑터 호출과 캐시 갱신만 한다.

### 7-5. 포트/어댑터를 쓰는 곳

**바뀔 수 있거나, 테스트에서 가짜로 바꿔야 하는 외부 의존성**에 쓴다.

- 원격 API (`ConversationRepository` ← `HttpConversationRepository`)
- 액세스 토큰 보관 (`TokenStore` ← `MemoryTokenStore`)
- 브라우저 저장소 (`PreferenceStore` ← `LocalStoragePreferenceStore`): 마지막에 고른 모델처럼 민감하지 않은 설정만
- 시간 (`ClockPort`): 이번 달, 남은 기간처럼 시간에 따라 표시가 바뀌는 로직을 테스트할 때

### 7-6. DDD 전술 패턴 (웹에서는 가볍게)

- **엔티티·값 객체:** 클래스 또는 `type` + 순수 함수 둘 다 허용한다. 프로젝트에서 하나로 통일한다.
- **값 객체**는 생성 시 검증하고 불변으로 둔다.

```ts
export type TemplateVariable = string & { readonly brand: 'TemplateVariable' };

const VARIABLE_PATTERN = /^\{\{[가-힣A-Za-z0-9_]{1,30}\}\}$/;

export function createTemplateVariable(raw: string): TemplateVariable {
  if (!VARIABLE_PATTERN.test(raw)) {
    throw new InvalidTemplateVariableError(raw);
  }
  return raw as TemplateVariable;
}
```

- **서버가 규칙의 원본이다.** 한도 계산, 민감정보 탐지, 비용 계산, 권한 판단을 웹에서 다시 구현하지 않는다. 웹은 입력 검증과 표시용 계산만 한다. 민감정보를 입력 중에 미리 보여 주고 싶어도 서버의 정책 테스트 API를 부른다(S-10).

### 7-7. Composition Root

- 어댑터 생성과 주입은 **한 곳**(`core/di/`)에서만 한다.
- 앱 루트(`app/App.tsx`)에서 Context Provider로 페이지와 훅에 전달한다.
- 환경(개발·테스트·운영)에 따라 어댑터를 바꾸는 것도 여기서만 한다.

```ts
// core/di/container.ts
export function createContainer(env: AppEnv): Container {
  const tokens = new MemoryTokenStore();
  const http = createHttpClient({ baseUrl: env.apiBaseUrl, tokens });
  return {
    tokens,
    conversations: new HttpConversationRepository(http),
    usage: new HttpUsageRepository(http),
    preferences: new LocalStoragePreferenceStore(window.localStorage),
  };
}
```

---

## 8. 브라우저 API

- `window`, `document`, `localStorage`, `navigator.clipboard` 같은 브라우저 API는 **presentation 또는 infrastructure에만** 둔다. domain과 application은 브라우저를 모른다.
- 여러 곳에서 쓰는 브라우저 기능은 훅(`useCopyToClipboard`)이나 어댑터 하나로 모은다.
- `localStorage`에는 민감하지 않은 화면 설정만 둔다. 토큰, 메시지 원문, 개인정보는 두지 않는다. 읽은 값은 zod로 검증하고, 형식이 틀리면 기본값으로 돌아간다.
- 이벤트 리스너, `setInterval`, `AbortController`는 `useEffect` cleanup에서 정리한다. 페이지를 떠나면 진행 중인 요청을 취소한다(TanStack Query는 `signal`을 어댑터까지 넘긴다).

---

## 9. 상태와 데이터

- **서버 상태와 클라이언트 상태를 분리한다.**
  - 서버 상태(대화 목록, 사용량, 모델 목록, 감사 로그): TanStack Query에 둔다. 전역 스토어에 복사하지 않는다.
  - 클라이언트 상태: `useState`를 기본으로, 정말 전역인 것(세션, 역할)만 Context에.
  - 폼 상태: React Hook Form. 스키마는 zod로 만들고 `zodResolver`로 연결한다.
  - URL 상태: 감사 로그 필터, 페이지 번호처럼 공유·새로고침해도 남아야 하는 값은 쿼리스트링에 둔다.
- 서버 상태 캐시 키는 기능마다 팩토리 하나로 관리한다.

```ts
export const conversationKeys = {
  all: ['conversation'] as const,
  list: () => [...conversationKeys.all, 'list'] as const,
  messages: (conversationId: number) => [...conversationKeys.all, 'messages', conversationId] as const,
};
```

- 데이터를 바꾸는 작업 뒤에는 관련 캐시를 무효화한다. 메시지를 보낸 뒤에는 그 대화의 메시지와 내 사용량(`usageKeys.mine()`)을 함께 무효화한다. 한도가 줄었기 때문이다.
- 메시지 전송은 낙관적 업데이트를 하지 않는다. 서버가 마스킹한 본문으로 바뀌어야 하고, 차단 정책에 걸릴 수 있다. 전송 중에는 입력을 그대로 두고 처리 중을 표시한다.
- 브라우저 탭에 다시 들어오거나 네트워크가 다시 연결되면 TanStack Query가 알아서 다시 조회한다. 관리 대시보드처럼 자주 바뀌는 화면만 `refetchInterval`을 쓴다.
- 비밀 키(API 키 등)를 웹 번들이나 `VITE_` 환경 변수에 넣지 않는다. 번들에 그대로 들어가 누구나 볼 수 있다. LLM 제공사 키는 백엔드에만 있다.

---

## 10. 성능

목록 가상화, 코드 분할, 렌더링, JS 일반 규칙은 [references/performance.md](references/performance.md)를 본다. 이 프로젝트는 측정해서 문제가 보일 때만 최적화한다.

---

## 11. 에러 처리

- HTTP 에러는 어댑터에서 **앱 에러 타입**으로 바꾼다. 페이지는 HTTP 상태 코드를 직접 보지 않는다.

```ts
export type AppErrorCode =
  | 'INVALID'
  | 'UNAUTHORIZED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'RATE_LIMITED'
  | 'EXTERNAL'
  | 'NETWORK'
  | 'UNKNOWN';

export class AppError extends Error {
  constructor(
    public readonly code: AppErrorCode,
    message: string,
    public readonly serverCode?: string,
    public readonly cause?: unknown,
  ) {
    super(message);
  }
}
```

- 사용자 메시지는 에러 코드(와 `serverCode`)별로 한 곳(`core/errors/messages.ts`)에서 정한다.
- 한도 초과, 민감정보 차단, 모든 모델 실패는 **정상 흐름의 일부**로 화면에서 안내한다. 일반 오류 화면으로 보내지 않는다.
- 페이지 단위로 Error Boundary를 둔다. 한 페이지의 렌더 에러가 앱 전체를 멈추지 않게 한다.
- **이미 받은 데이터가 있으면 백그라운드 재조회 에러로 화면을 에러 화면으로 바꾸지 않는다.** 데이터는 그대로 보여 주고, 에러는 토스트로 알린다. 전체 에러 화면은 보여 줄 데이터가 없을 때만 쓴다.
- 재시도 중에는 로딩을 표시한다. TanStack Query v5는 재시도 중 `isPending`이 아니라 `isFetching`이 `true`다. 재시도 버튼을 눌러도 화면이 그대로면 사용자는 고장으로 안다.
- 빈 `catch {}` 금지. 에러를 삼키지 않는다.

---

## 12. 테스트

테스트 도구, 언제 테스트를 작성하는지, 작성 방법은 [references/testing.md](references/testing.md)를 본다.

---

## 13. 자동 검사

`tsc`, ESLint 규칙, 레이어 경계 검사 설정은 [references/automation.md](references/automation.md)를 본다.

---

## 14. 체크리스트

**코드를 쓰기 전**
- [ ] 어느 기능(화면 ID)에 속하는지 정했다
- [ ] 어느 레이어에 둘지 7-2 표로 확인했다
- [ ] use case·포트가 필요한지 7-4, 7-5 기준으로 판단했다
- [ ] 도메인 용어를 백엔드와 같게 썼다

**리뷰할 때**
- [ ] 네이밍이 1장 규칙을 따른다
- [ ] 컴포넌트가 function 선언이고 `React.FC`를 쓰지 않는다
- [ ] 페이지는 조립만 하고, 표시 컴포넌트는 패칭·브라우저 API 호출을 하지 않는다
- [ ] 라우트 파일에 로직이 없고, 경로 파라미터를 파싱했다
- [ ] domain에 외부 import가 없다
- [ ] 다른 기능은 `index.ts`로만 가져왔다
- [ ] 서버 데이터를 전역 스토어에 복사하지 않았다
- [ ] 토큰, 메시지 원문을 `localStorage`, 콘솔, 번들에 두지 않았다
- [ ] 한도·비용·권한을 웹에서 다시 계산하지 않았다
- [ ] 로딩·에러·빈 상태, 한도 초과, 민감정보 차단, 모델 실패를 처리했다
- [ ] 누르는 요소가 `button`·`a`이고, 입력에 라벨이 있고, 키보드로 쓸 수 있다
- [ ] 사용자 입력·모델 응답을 HTML로 넣지 않았다
- [ ] 전송 버튼이 처리 중에 비활성화된다
- [ ] 리스너·타이머·요청을 cleanup에서 정리했다
- [ ] `any`, 빈 `catch`, 매직 넘버, 중괄호 없는 if, 동작 없는 버튼, `console.log`가 없다
- [ ] 데이터가 있을 때 재조회 에러로 화면을 지우지 않고, 재시도 중 로딩을 표시한다
- [ ] domain·use case를 바꿨다면 단위 테스트를 같이 작성했다 (테스트 환경이 없으면 그 사실과 대상을 보고했다)
- [ ] 파일을 옮기거나 지웠다면 보고에 목록으로 적었다
- [ ] `tsc`, ESLint, 테스트가 통과한다

---

## 이전 버전(React Native)에서 바꾼 것

| React Native 버전 | 이 스킬 |
|---|---|
| Expo, Expo Router, EAS Build | Vite, React Router |
| `View`, `Text`, `Pressable`, `testID` | 시맨틱 HTML, shadcn/ui, 접근성 규칙, Playwright 역할 기반 선택 |
| 리프레시 토큰을 `expo-secure-store`에 저장 | HttpOnly 쿠키(자바스크립트가 못 읽음), 액세스 토큰은 메모리, 새로고침 때 세션 복구 |
| `focusManager`·`onlineManager`를 직접 연결 | 웹은 TanStack Query 기본 동작으로 충분 |
| iOS/Android 플랫폼별 코드 | 브라우저 API 규칙 |
| `FlatList` 가상화, JS/UI 스레드 | TanStack Virtual, 라우트 단위 코드 분할 |
| Jest, RN Testing Library, Maestro | Vitest, React Testing Library, MSW, Playwright |
| 티켓 도메인(주문, 결제, 토스 SDK) | AI 게이트웨이 도메인(대화, 한도, 민감정보, 감사 로그) |
| — | 추가: 화면 ID와 기능 폴더 표, 한도 초과·차단·모델 실패 화면 처리, 민감정보를 브라우저에 남기지 않기, XSS 규칙, AI 코드 검증 |
