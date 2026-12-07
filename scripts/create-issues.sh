#!/usr/bin/env bash
# MVP·확장 마일스톤, type:test 라벨, 기능·배포·실험·훈련 Issue를 만듭니다.
# 같은 제목의 Issue(열림·닫힘 모두)나 마일스톤이 이미 있으면 새로 만들지 않고, 그 Issue 번호로 {{키}}를 채웁니다.
# 그래서 다시 실행해도 중복이 생기지 않습니다. 이미 있는 Issue의 본문은 고치지 않습니다.
# 본문의 {{키}}는 그 키로 만든 Issue 번호(#N)로 바뀝니다. 참조하는 Issue를 항상 먼저 선언합니다.
# 실행: scripts/create-issues.sh [--dry-run]   (--dry-run은 만들 것과 건너뛸 것만 출력)
set -euo pipefail

dry_run=false
[[ "${1:-}" == "--dry-run" ]] && dry_run=true

MVP="MVP (12/16)"
EXT="확장"

declare -A number_by_title=()
declare -A number_by_key=()
declare -a created=() skipped=()

while IFS=$'\t' read -r n t; do
  [[ -n "$n" ]] && number_by_title["$t"]="$n"
done < <(gh issue list --state all --limit 1000 --json number,title --jq '.[] | "\(.number)\t\(.title)"')

ensure_milestone() {
  local title="$1" due="${2:-}"
  if gh api "repos/{owner}/{repo}/milestones?state=all&per_page=100" --jq '.[].title' | grep -Fxq "$title"; then
    echo "마일스톤 있음: $title"
    return
  fi
  if $dry_run; then echo "[dry-run] 마일스톤 만들기: $title ${due}"; return; fi
  local args=(-f "title=$title")
  [[ -n "$due" ]] && args+=(-f "due_on=$due")
  gh api -X POST "repos/{owner}/{repo}/milestones" "${args[@]}" --jq '"마일스톤 만듦: \(.title) \(.due_on // "")"'
}

ensure_label() {
  local name="$1" color="$2" description="$3"
  if gh label list --limit 200 --json name --jq '.[].name' | grep -Fxq "$name"; then
    echo "라벨 있음: $name"
  elif $dry_run; then
    echo "[dry-run] 라벨 만들기: $name"
  else
    gh label create "$name" --color "$color" --description "$description"
  fi
}

resolve_refs() {
  local body="$1" key
  while [[ "$body" =~ \{\{([a-z0-9-]+)\}\} ]]; do
    key="${BASH_REMATCH[1]}"
    [[ -n "${number_by_key[$key]:-}" ]] || { echo "선언되지 않은 키를 참조합니다: $key" >&2; exit 1; }
    body="${body//"{{$key}}"/"#${number_by_key[$key]}"}"
  done
  printf '%s' "$body"
}

# issue <키> <제목> <라벨(쉼표)> <마일스톤>, 본문은 표준 입력
issue() {
  local key="$1" title="$2" labels="$3" milestone="$4" body
  body=$(resolve_refs "$(cat)")
  if [[ -n "${number_by_title[$title]:-}" ]]; then
    number_by_key[$key]="${number_by_title[$title]}"
    skipped+=("#${number_by_title[$title]} $title")
    return
  fi
  if $dry_run; then
    number_by_key[$key]="?$key"
    created+=("(새) $title [$labels] [$milestone]")
    return
  fi
  local url
  url=$(gh issue create --title "$title" --label "$labels" --milestone "$milestone" --body-file - <<<"$body")
  number_by_key[$key]="${url##*/}"
  number_by_title[$title]="${url##*/}"
  created+=("#${url##*/} $title")
}

ensure_label "type:test" "bfd4f2" "테스트, 실험"
ensure_milestone "$MVP" "2026-12-16T00:00:00Z"   # GitHub는 마감일의 날짜만 저장합니다
ensure_milestone "$EXT"

# ───────────────────────── MVP 백엔드 ─────────────────────────

issue f01 "[F-01] 가입·로그인 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-01 · 화면 S-01

### 영역
backend

### 목표
이메일 가입과 로그인, JWT 액세스 토큰과 HttpOnly 쿠키 리프레시 토큰을 만듭니다. 이후 모든 보호 API의 인증 기반입니다.

### API
- `POST /api/v1/auth/signup`, `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`
- `GET /api/v1/members/me`
- 명세: docs/api/auth.md, 공통 규칙 docs/api/README.md "인증"

### 테이블
`member`(쓰기), `department`(읽기), Redis `refresh:{token}`. docs/erd.md

### 화면
S-01 로그인·가입, 모든 화면의 401 처리

### 완료 조건
- [ ] 성공: 가입하면 `PENDING` 회원이 생기고 비밀번호는 해시로 저장된다
- [ ] 성공: 승인된 회원 로그인 시 30분 액세스 토큰(`sub`=memberId, `role`, `dept` 클레임)과 `refreshToken` 쿠키(HttpOnly, Secure, SameSite=Strict, Path=/api/v1/auth, 14일)를 받는다. 응답 본문에는 리프레시 토큰이 없다
- [ ] 성공: `refresh`는 한 번 쓰면 새 토큰으로 교체되고, `logout`은 Redis 값을 지우고 쿠키를 만료시킨다
- [ ] 실패: 중복 이메일 `409 EMAIL_TAKEN`, 비밀번호 틀림 `401 INVALID_CREDENTIALS`
- [ ] 실패: 이미 쓴·만료된 리프레시 토큰 `401 REFRESH_TOKEN_INVALID`
- [ ] 실패: `PENDING` 로그인 `403 MEMBER_NOT_APPROVED`, `REJECTED` 로그인 `403 MEMBER_REJECTED`
- [ ] 실패: 토큰 없이 보호 경로 호출 시 401

### 테스트 기준
- Testcontainers(MySQL, Redis) 통합 테스트: 가입 → 승인 상태 픽스처 → 로그인 → refresh → 같은 토큰 재사용 거절 → logout
- 위 실패 code마다 테스트 하나. 로그에 비밀번호와 토큰 값이 남지 않는다

### 선행 이슈
- 없음(뼈대 #27 완료)
EOF

issue f02 "[F-02] 역할 기반 권한 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-02 · 화면 S-08

### 영역
backend

### 목표
MEMBER ⊂ DEPT_ADMIN ⊂ ADMIN 역할 계층과 부서 범위 규칙을 모든 엔드포인트에 적용합니다.

### API
- `POST /api/v1/auth/login`(`role` 클레임), `GET /api/v1/members/me`
- `GET /api/v1/admin/members`, `PATCH /api/v1/admin/members/{memberId}/role`
- 명세: docs/api/auth.md, 권한 규칙 docs/api/README.md "인증"

### 테이블
`member.role`

### 화면
S-08 사용자·부서 관리

### 완료 조건
- [ ] 성공: ADMIN이 회원 역할을 바꾸면 다음 로그인 토큰의 `role`이 바뀐다
- [ ] 성공: DEPT_ADMIN의 `GET /admin/members`는 자기 부서 회원만 돌려준다(키셋 페이지)
- [ ] 실패: MEMBER가 `/api/v1/admin/**`를 부르면 403
- [ ] 실패: DEPT_ADMIN이 역할 변경을 부르면 403
- [ ] 실패: DEPT_ADMIN이 다른 부서 회원 id를 부르면 404, 다른 부서 id를 필터로 넘기면 `403 DEPARTMENT_ACCESS_DENIED`

### 테스트 기준
- 역할 × 엔드포인트 권한 표를 파라미터화 테스트로 검사
- 부서 범위 규칙(404와 403)을 각각 테스트

### 선행 이슈
- {{f01}}
EOF

issue f03 "[F-03] 부서와 가입 승인 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-03 · 화면 S-01, S-08

### 영역
backend

### 목표
부서를 만들고, 가입한 회원을 부서 관리자나 플랫폼 관리자가 승인·거절합니다.

### API
- `GET /api/v1/auth/departments`(공개)
- `GET·POST /api/v1/admin/departments`
- `POST /api/v1/admin/members/{memberId}/approve`, `POST /api/v1/admin/members/{memberId}/reject`
- `PATCH /api/v1/admin/members/{memberId}/department`
- 명세: docs/api/auth.md

### 테이블
`department`, `member.status`, `member.department_id`

### 화면
S-01(부서 선택, 승인 대기 안내), S-08(승인·거절 버튼)

### 완료 조건
- [ ] 성공: 가입 화면에서 부서 목록을 토큰 없이 받는다
- [ ] 성공: DEPT_ADMIN(자기 부서)·ADMIN이 승인하면 `APPROVED`가 되어 로그인할 수 있고, 거절하면 `REJECTED`
- [ ] 성공: ADMIN이 부서를 만들고 회원의 부서를 옮긴다
- [ ] 실패: `PENDING`이 아닌 회원을 승인·거절하면 `409 MEMBER_NOT_PENDING`
- [ ] 실패: 없는 회원 `404 MEMBER_NOT_FOUND`, 다른 부서 회원 404
- [ ] 실패: DEPT_ADMIN이 부서 생성·부서 이동을 부르면 403

### 테스트 기준
- 가입 → 승인 → 로그인 성공, 가입 → 거절 → 로그인 `403 MEMBER_REJECTED` 통합 테스트
- 승인 대기 목록에서 승인·거절된 회원이 빠진다

### 선행 이슈
- {{f01}}
- {{f02}}
EOF

issue f05 "[F-05] 대화 생성·목록·삭제 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-05 · 화면 S-02

### 영역
backend

### 목표
직원이 자기 대화를 만들고, 목록으로 보고, 지웁니다.

### API
- `POST /api/v1/conversations`, `GET /api/v1/conversations`, `DELETE /api/v1/conversations/{conversationId}`
- `GET /api/v1/conversations/{conversationId}/messages`
- 명세: docs/api/chat.md, 키셋 페이지네이션 docs/api/README.md

### 테이블
`conversation`, `message`(읽기). `idx_conversation_member`

### 화면
S-02 왼쪽 대화 목록

### 완료 조건
- [ ] 성공: 대화를 만들고(`title` 0~100자, 없으면 null), 내 대화만 id 내림차순 키셋 페이지로 본다
- [ ] 성공: 지운 대화는 목록과 메시지 조회에서 사라진다
- [ ] 실패: 남의 대화·없는 대화·지운 대화는 `404 CONVERSATION_NOT_FOUND`
- [ ] 실패: `title` 101자, `size` 101은 `400 INVALID`, 해석할 수 없는 커서는 `400 INVALID_CURSOR`

### 테스트 기준
- 페이지 경계: 마지막 페이지의 `nextCursor`가 null, 페이지 사이에 빠지거나 겹치는 항목이 없다
- 다른 회원의 대화 id로 세 API를 부르면 모두 404

### 선행 이슈
- {{f01}}
EOF

issue f21 "[F-21] 모델 등록과 부서별 허용 모델 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-21 · 화면 S-09, S-08, S-02

### 영역
backend

### 목표
플랫폼 관리자가 모델과 토큰 단가, 대체 모델을 등록하고, 부서마다 쓸 수 있는 모델을 정합니다.

### API
- `GET /api/v1/models`(내 부서에 허용된 모델)
- `GET·POST /api/v1/admin/models`, `PATCH /api/v1/admin/models/{modelId}`
- `GET·PUT /api/v1/admin/departments/{departmentId}/models`
- 명세: docs/api/gateway.md

### 테이블
`llm_model`, `department_allowed_model`

### 화면
S-09 모델 관리, S-08(부서 허용 모델 확인), S-02(모델 선택)

### 완료 조건
- [ ] 성공: ADMIN이 모델(제공사, 입력·출력 토큰 단가, `fallbackModelId`, 켜짐 여부)을 등록·수정한다
- [ ] 성공: 부서 허용 목록을 PUT으로 통째로 바꾸면 그 부서 회원의 `GET /models` 결과가 바로 바뀐다. 꺼진 모델은 보이지 않는다
- [ ] 실패: 없는 모델 `404 MODEL_NOT_FOUND`
- [ ] 실패: MEMBER가 관리 API를 부르면 403, DEPT_ADMIN이 다른 부서 허용 목록을 보면 부서 범위 규칙대로 거절, DEPT_ADMIN의 PUT은 403

### 테스트 기준
- 허용 목록 PUT 전후의 `GET /models` 비교
- 단가는 정수(costMicros 계산용)로 저장되고 소수 오차가 없다

### 선행 이슈
- {{f02}}
- {{f03}}
EOF

issue f08 "[F-08] 제공사 어댑터(Gemini, Groq, 가짜 모델)" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-08 · 화면 S-02, S-09

### 영역
backend

### 목표
Gemini, Groq, 테스트·부하용 가짜 모델을 같은 포트 뒤에 두고, 실패를 "대체 가능"과 "거절"로 나눠 돌려줍니다.

### API
- 따로 없음. `POST /api/v1/conversations/{id}/messages` 안에서 부릅니다
- `GET·POST /api/v1/admin/models`의 `provider` 값(`GEMINI`, `GROQ`, `FAKE`)
- 명세: docs/api/gateway.md, docs/api/chat.md "처리 순서"

### 테이블
`llm_model`(provider, 외부 모델 이름)

### 화면
S-02(응답), S-09(제공사 선택)

### 완료 조건
- [ ] 성공: 세 어댑터가 응답 텍스트와 입력·출력 토큰 수를 돌려준다
- [ ] 성공: 가짜 모델은 `llm.fake.enabled=true`일 때만 켜지고, 지연과 실패율을 설정으로 고정한다(E2, E3에서 씀)
- [ ] 성공: API 키는 `.env.local`과 GitHub Secrets에서만 읽는다
- [ ] 실패: 타임아웃, 429, 5xx는 "사용 불가"로 분류(F-09가 대체 전환에 씀)
- [ ] 실패: 400, 401, 403은 `PROVIDER_REJECTED`로 분류하고 대체로 넘기지 않는다

### 테스트 기준
- WireMock으로 제공사별 정상, 429, 500, 타임아웃, 401 응답을 흉내 내 분류 결과를 검사
- 테스트에서 실제 Gemini·Groq API를 부르지 않는다

### 선행 이슈
- {{f21}}
EOF

issue f16 "[F-16] 회원 월 한도 예약·정산과 한도 관리 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-16 · 화면 S-08, S-05, S-02

### 영역
backend

### 목표
회원별 월 토큰 한도를 예약 → 정산·해제로 지키고, 관리자가 한도를 조정합니다. 부서는 합계만 보여 주고 막지 않습니다(결정 Q4).

### API
- `GET /api/v1/admin/quotas`, `PUT /api/v1/admin/members/{memberId}/quota`
- 메시지 전송의 `429 QUOTA_EXCEEDED`(F-06에서 연결)
- 명세: docs/api/usage.md "한도가 바뀌는 순서", ADR 0002, ADR 0006

### 테이블
`monthly_quota`(`uk_monthly_quota_member_month`)

### 화면
S-08(사용자별 한도 조정), S-05·S-02(남은 한도)

### 완료 조건
- [ ] 성공: 그달 첫 예약 때 기본 한도(200000 토큰) 행이 짧은 별도 트랜잭션에서 생기고, 동시에 와도 한 행만 생긴다
- [ ] 성공: 예약·정산·해제·한도 조정이 모두 `SELECT ... FOR UPDATE` 뒤 도메인 메서드로 바뀐다
- [ ] 성공: 월 경계는 Asia/Seoul. `2026-12-31T15:00:00Z`는 1월 행에 쌓인다
- [ ] 실패: 예상 토큰 > `limit - used - reserved`이면 `QUOTA_EXCEEDED`
- [ ] 실패: DEPT_ADMIN이 다른 부서 회원 한도를 바꾸면 404, 음수 한도는 400

### 테스트 기준
- 한 회원 동시 예약 50건 테스트에서 초과 예약 0건(E1 After와 같은 시나리오)
- 실제 토큰이 예약보다 커도 정산이 기록된다

### 선행 이슈
- {{f03}}

### 관련 실험
E1. 같은 날 진행하고, Before는 락 없는 첫 구현에서 잰 뒤 락을 넣습니다.
EOF

issue f12 "[F-12] 민감정보 탐지와 마스킹" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-12 · 화면 S-10, S-02

### 영역
backend

### 목표
주민번호, 계좌번호, 카드번호, 전화번호, 이메일을 찾아 `[전화번호]`처럼 가리고 종류별 건수를 셉니다.

### API
- `GET /api/v1/admin/pii-policies`
- 탐지는 메시지 전송(F-06)과 템플릿 등록·수정(F-19) 안에서 씁니다
- 명세: docs/api/guard.md

### 테이블
`pii_policy`

### 화면
S-10 민감정보 정책, S-02 마스킹 배지

### 완료 조건
- [ ] 성공: 다섯 종류를 탐지해 마스킹된 본문과 `PiiType`별 건수를 돌려준다
- [ ] 성공: 꺼진 항목은 탐지하지 않는다
- [ ] 실패(오탐): 날짜(`2026-12-08`)나 일반 숫자를 계좌번호로 잡지 않는다(PR #1에서 찾은 사례)
- [ ] 실패: 원문이 로그나 예외 메시지에 남지 않는다

### 테스트 기준
- 종류별 양성·음성 예시 표를 파라미터화 테스트로 검사
- 한 문장에 여러 종류가 섞여도 건수가 맞다

### 선행 이슈
- {{f02}}
EOF

issue f13 "[F-13] 민감정보 정책별 처리 방식(마스킹·차단) API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-13 · 화면 S-10

### 영역
backend

### 목표
탐지 항목마다 켜기·끄기와 처리 방식(`MASK`, `BLOCK`)을 정합니다.

### API
- `PUT /api/v1/admin/pii-policies/{piiType}`
- 명세: docs/api/guard.md

### 테이블
`pii_policy`

### 화면
S-10 민감정보 정책

### 완료 조건
- [ ] 성공: ADMIN이 항목의 `enabled`, `action`을 바꾸면 다음 검사부터 반영된다
- [ ] 성공: `MASK` 항목은 가린 뒤 계속, `BLOCK` 항목은 검사 결과가 "차단"이 된다
- [ ] 실패: `BLOCK` 항목이 들어 있으면 `400 BLOCKED_BY_POLICY`(메시지 전송에서는 모델 호출과 저장 없음)
- [ ] 실패: 없는 `piiType` 400, ADMIN이 아니면 403

### 테스트 기준
- 같은 입력이 정책 변경 전후로 마스킹 → 차단으로 바뀌는지 검사

### 선행 이슈
- {{f12}}
EOF

issue f06 "[F-06] 메시지 전송 API(SSE 스트리밍)" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-06(F-08, F-12, F-13, F-16, F-21을 함께 탐) · 화면 S-02

### 영역
backend

### 목표
모델을 골라 메시지를 보내고 응답을 SSE로 받습니다. 모델 호출은 트랜잭션 밖에서 합니다(트랜잭션 1 → 호출 → 트랜잭션 2).

### API
- `POST /api/v1/conversations/{conversationId}/messages`(`text/event-stream`)
- `GET /api/v1/conversations/{conversationId}/messages`
- 명세: docs/api/chat.md "처리 순서와 에러가 나는 곳", "SSE 이벤트"

### 테이블
`conversation`, `message`, `llm_model`, `department_allowed_model`, `pii_policy`, `monthly_quota`, `outbox_message`

### 화면
S-02 채팅

### 완료 조건
- [ ] 성공: 트랜잭션 1(대화 주인 → 허용 모델 → 마스킹·차단 → 한도 예약 → 마스킹된 사용자 메시지 저장) 뒤 `200`과 `accepted` 이벤트
- [ ] 성공: 트랜잭션 밖에서 모델을 부르고 `delta` 한 번, 트랜잭션 2(응답 저장 → 정산 → `CompletionRecorded` Outbox) 뒤 `done`(`remainingTokens` 포함)
- [ ] 실패(스트림 전 JSON): `404 CONVERSATION_NOT_FOUND`, `404 MODEL_NOT_FOUND`, `403 MODEL_NOT_ALLOWED`, `400 BLOCKED_BY_POLICY`, `429 QUOTA_EXCEEDED`
- [ ] 실패: `BLOCKED_BY_POLICY`, `QUOTA_EXCEEDED`는 트랜잭션 1 롤백 뒤 짧은 트랜잭션으로 `RequestRejected` Outbox를 남긴다(본문 없이 종류별 건수만)
- [ ] 실패(스트림 후): 모델 실패 시 `event: error`, 예약 해제, `CompletionFailed` Outbox. 사용자 메시지는 남는다
- [ ] 원문 프롬프트는 DB와 로그에 남지 않는다

### 테스트 기준
- 가짜 모델로 이벤트 순서(`accepted` → `delta` → `done`)와 필드 검사
- 모델 호출 중 DB 커넥션을 잡고 있지 않다(E2 After와 같은 조건)
- 모델 실패 뒤 `reserved_tokens`가 원래대로 돌아온다

### 선행 이슈
- {{f05}}
- {{f08}}
- {{f13}}
- {{f16}}
- {{f21}}

### 관련 실험
E2. 같은 날 진행하고, Before는 트랜잭션 하나로 감싼 첫 구현에서 잰 뒤 트랜잭션을 나눕니다.
EOF

issue f09 "[F-09] 대체 모델 전환과 서킷 브레이커" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-09 · 화면 S-02, S-09

### 영역
backend

### 목표
기본 모델이 타임아웃·429·5xx를 내면 대체 모델로 넘어가고, 계속 실패하면 서킷을 열어 기본 모델을 건너뜁니다.

### API
- 메시지 전송 안(`done.fallbackUsed`, `done.modelId`)
- `PATCH /api/v1/admin/models/{modelId}`(`fallbackModelId`)
- 명세: docs/api/gateway.md "대체 사슬", docs/api/chat.md

### 테이블
`llm_model.fallback_model_id`

### 화면
S-02(대체 응답 표시), S-09(대체 순서)

### 완료 조건
- [ ] 성공: 기본 모델이 사용 불가면 대체 모델 응답이 오고 `done.fallbackUsed=true`, `modelId`는 실제로 답한 모델
- [ ] 성공: 실패가 이어지면 서킷이 열려 기본 모델을 부르지 않고 바로 대체로 간다. 시간이 지나면 반열림으로 다시 시도
- [ ] 성공: 전환마다 `relay.gateway.fallback` 카운터가 오른다(관리 포트)
- [ ] 실패: 기본과 대체가 모두 실패하면 `event: error ALL_PROVIDERS_UNAVAILABLE`, 예약 해제
- [ ] 실패: 400·401·403은 `PROVIDER_REJECTED`이고 대체로 넘어가지 않는다
- [ ] 실패: 대체 사슬이 순환하도록 설정하면 400

### 테스트 기준
- 가짜 모델 실패율 100%에서 대체 응답 성공, 서킷 상태 전이(닫힘 → 열림 → 반열림)
- WireMock 지연으로 타임아웃 경로 검사

### 선행 이슈
- {{f06}}
- {{f08}}

### 관련 실험
E3. 같은 날 진행하고, Before는 대체 전환을 넣기 전(기본 모델만)에 잽니다.
EOF

issue f11 "[F-11] 분당 요청 제한(rate limit)" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-11 · 화면 S-02

### 영역
backend

### 목표
메시지 전송 앞단에서 회원별·부서별 분당 요청 수를 Redis로 셉니다(결정 Q6).

### API
- 메시지 전송의 `429 RATE_LIMITED`
- 명세: docs/api/usage.md "분당 요청 제한(F-11)"

### 테이블
없음. Redis `rate:*`(`INCR` + `EXPIRE`)

### 화면
S-02(잠시 뒤 다시 시도 안내)

### 완료 조건
- [ ] 성공: 설정 값 `usage.rate-limit.member-per-minute=20`, `department-per-minute=200` 안에서는 통과
- [ ] 실패: 넘으면 트랜잭션 1에 들어가기 전에 `429 RATE_LIMITED`와 `Retry-After: <다음 분까지 남은 초>`
- [ ] 실패: 거절한 요청은 `RequestRejected(RATE_LIMITED)` Outbox로 감사 로그에 남는다
- [ ] Redis 장애면 검사를 건너뛰어 통과시키고 경고 로그를 남긴다

### 테스트 기준
- 21번째 요청이 429이고 `Retry-After`가 0~60
- Redis 컨테이너를 멈춘 상태에서 요청이 통과한다

### 선행 이슈
- {{f06}}
EOF

issue f15 "[F-15] 사용량 원장과 내 사용량 API(Outbox 워커)" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-15 · 화면 S-05, S-02

### 영역
backend

### 목표
응답 하나마다 토큰 수와 환산 비용을 사용량 원장에 남기고, 직원이 이번 달 사용량을 봅니다. Outbox 폴링 워커와 이벤트별 핸들러 목록(결정 Q11)을 여기서 처음 만듭니다.

### API
- `GET /api/v1/usage/me`
- `CompletionRecorded` → usage 핸들러 → `usage_record`
- 명세: docs/api/usage.md, docs/erd.md "이벤트 payload"

### 테이블
`usage_record`(`uk_usage_record_source`), `outbox_message`(`idx_outbox_unprocessed`), `monthly_quota`(읽기)

### 화면
S-05 내 사용량, S-02 남은 한도

### 완료 조건
- [ ] 성공: 응답 완료마다 `usage_record` 한 행(입력·출력 토큰, `costMicros` = 단가 × 토큰, `fallbackUsed`)
- [ ] 성공: `GET /usage/me`가 이번 달 토큰·비용·한도·남은 한도·일별 추이(KST 날짜)를 돌려준다
- [ ] 실패: 같은 Outbox 메시지를 두 번 처리해도 한 행만 남는다(`source_outbox_id` 유니크)
- [ ] 실패: 핸들러가 실패하면 메시지는 미처리로 남아 다음 폴링에서 다시 처리된다

### 테스트 기준
- 워커를 두 번 돌려도 원장 행 수가 같다
- 비용 계산 경계값(0 토큰, 큰 토큰 수)에서 오버플로가 없다

### 선행 이슈
- {{f06}}
EOF

issue f14 "[F-14] 민감정보 탐지 결과 알림과 정책 테스트 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-14 · 화면 S-02, S-10

### 영역
backend

### 목표
무엇이 몇 건 가려졌는지 사용자에게 알리고, 관리자가 정책을 입력 예시로 시험합니다.

### API
- 메시지 전송 SSE `accepted.detected`, `accepted.maskedCount`, `done.maskedCount`
- `POST /api/v1/admin/pii-policies/test`
- 명세: docs/api/chat.md "SSE 이벤트", docs/api/guard.md

### 테이블
`pii_policy`(읽기). 테스트 입력은 저장하지 않음

### 화면
S-02 마스킹 배지, S-10 테스트 입력창

### 완료 조건
- [ ] 성공: `accepted` 이벤트에 `PiiType`별 건수와 마스킹된 본문이 온다
- [ ] 성공: 테스트 API가 현재 정책으로 마스킹 결과, 종류별 건수, 차단 여부를 돌려준다
- [ ] 실패: 테스트 입력은 DB와 로그에 남지 않는다. ADMIN이 아니면 403

### 테스트 기준
- 같은 입력에 대해 테스트 API 결과와 실제 메시지 전송의 `accepted.detected`가 같다

### 선행 이슈
- {{f06}}
- {{f13}}
EOF

issue f22 "[F-22] 감사 로그 기록과 조회 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-22 · 화면 S-11

### 영역
backend

### 목표
거절된 요청을 포함해 모든 요청을 감사 로그로 남기고 관리자가 조회합니다. 원문 없이 마스킹된 본문과 메타데이터만 둡니다(ADR 0005).

### API
- `GET /api/v1/admin/audit-logs`(키셋, `(occurredAt, id)` 내림차순, 필터), `GET /api/v1/admin/audit-logs/{auditLogId}`
- `CompletionRecorded`, `CompletionFailed`, `RequestRejected` → audit 핸들러 → `audit_log`
- 명세: docs/api/audit.md

### 테이블
`audit_log`(`uk_audit_log_source`, `idx_audit_log_*`), `outbox_message`

### 화면
S-11 감사 로그

### 완료 조건
- [ ] 성공: 세 이벤트가 각각 한 행이 되고 `outcome`이 맞다(성공, 실패, `BLOCKED`, `QUOTA_EXCEEDED`, `RATE_LIMITED`)
- [ ] 성공: 사용자·기간·모델·마스킹 여부·결과 필터와 상세 조회
- [ ] 실패: ADMIN이 아니면 403, 없는 id 404, 잘못된 커서 `400 INVALID_CURSOR`
- [ ] 실패: 같은 Outbox 메시지를 두 번 처리해도 한 행. 원문 프롬프트는 어떤 경로로도 저장되지 않는다

### 테스트 기준
- 성공·모델 실패·차단·한도 초과 요청을 하나씩 보내고 감사 로그 4행 확인
- `masked_prompt`에 원문 민감정보가 없다

### 선행 이슈
- {{f06}}
- {{f15}}
EOF

issue f23 "[F-23] 관리 대시보드 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-23(F-16 부서 합계 포함) · 화면 S-07

### 영역
backend

### 목표
요청 수, 비용, 오류율, 마스킹 건수, 대체 전환 횟수와 부서·모델별 순위를 한 번에 봅니다.

### API
- `GET /api/v1/admin/dashboard`
- 명세: docs/api/audit.md

### 테이블
`audit_log`, `usage_record`(읽기)

### 화면
S-07 관리 대시보드

### 완료 조건
- [ ] 성공: 기간 안의 `requestCount`, `costMicros`, 오류율, 마스킹 건수, `fallbackCount`, `byDepartment`(부서 사용량 합계), 모델별 순위
- [ ] 성공: DEPT_ADMIN은 자기 부서 숫자만, ADMIN은 전체
- [ ] 실패: MEMBER 403, DEPT_ADMIN이 다른 부서 id를 필터로 넘기면 `403 DEPARTMENT_ACCESS_DENIED`, 잘못된 기간 400

### 테스트 기준
- 고정 픽스처(감사 로그·원장 몇 행)에서 각 숫자를 손으로 계산한 값과 비교

### 선행 이슈
- {{f22}}
EOF

issue f19 "[F-19] 템플릿 등록·수정·공개 범위 API" "type:feat,area:backend" "$MVP" <<'EOF'
### 기능 ID
F-19(등록·수정 때 F-12 검사) · 화면 S-03, S-04

### 영역
backend

### 목표
재사용하는 프롬프트를 등록하고 공개 범위(개인·부서·전사)를 정합니다. 퍼지는 범위가 넓을수록 권한을 높입니다(결정 Q10).

### API
- `GET·POST /api/v1/templates`, `GET·PATCH /api/v1/templates/{templateId}`
- 명세: docs/api/template.md

### 테이블
`prompt_template`, `pii_policy`(읽기)

### 화면
S-03 템플릿 목록, S-04 템플릿 편집

### 완료 조건
- [ ] 성공: `PRIVATE`는 누구나, `DEPARTMENT`는 DEPT_ADMIN 이상, `COMPANY`는 ADMIN만 등록
- [ ] 성공: 목록은 내가 볼 수 있는 템플릿만, 공개 범위 필터와 검색, 키셋 페이지
- [ ] 성공: 등록·수정 때 guard 정책을 적용해 `MASK` 항목은 가려서 저장
- [ ] 실패: 권한 밖 공개 범위 `403 TEMPLATE_VISIBILITY_FORBIDDEN`, 작성자가 아닌 수정 거절, `BLOCK` 항목 포함 `400 BLOCKED_BY_POLICY`
- [ ] 실패: 볼 수 없는 템플릿 id는 404

### 테스트 기준
- 역할 × 공개 범위 등록 권한 표 테스트
- 다른 부서의 `DEPARTMENT` 템플릿이 목록에 보이지 않는다

### 선행 이슈
- {{f02}}
- {{f13}}
EOF

# ───────────────────────── MVP 웹 ─────────────────────────

issue s01 "[S-01] 로그인·가입 화면 (F-01, F-03)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-01, F-03 · 화면 S-01

### 영역
web

### 목표
이메일 가입과 로그인, 승인 대기 안내, 토큰 재발급 흐름을 만듭니다. 이후 모든 화면의 인증 기반입니다.

### API
- `GET /auth/departments`, `POST /auth/signup`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /members/me`
- 명세: docs/api/auth.md

### 테이블
없음(백엔드 {{f01}}, {{f03}})

### 화면
S-01 로그인·가입

### 완료 조건
- [ ] 성공: 가입(부서 선택) 후 승인 대기 안내, 로그인 후 채팅 화면으로 이동
- [ ] 성공: 액세스 토큰은 메모리에만 두고, 앱 시작 때 refresh로 세션을 살린다. 401을 받으면 refresh를 한 번만 부른 뒤 재시도
- [ ] 실패: `INVALID_CREDENTIALS`, `MEMBER_NOT_APPROVED`, `MEMBER_REJECTED`, `EMAIL_TAKEN`을 code로 나눠 안내
- [ ] 실패: `REFRESH_TOKEN_INVALID`면 로그인 화면으로 보낸다
- [ ] 로딩·제출 중 상태, 키보드만으로 가입·로그인 가능

### 테스트 기준
- MSW로 각 에러 code 응답에 맞는 안내가 보이는지 검사
- 동시에 401이 여러 번 와도 refresh 요청은 한 번
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{f01}}
- {{f03}}
EOF

issue s02 "[S-02] 채팅 화면 (F-05, F-06, F-09, F-14)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-05, F-06, F-09, F-14, F-16 · 화면 S-02

### 영역
web

### 목표
대화 목록, 모델 선택, 스트리밍 응답, 마스킹 배지, 남은 한도를 한 화면에 둡니다.

### API
- `GET·POST /conversations`, `DELETE /conversations/{id}`, `GET /conversations/{id}/messages`
- `POST /conversations/{id}/messages`(fetch 스트림으로 SSE 읽기), `GET /models`, `GET /usage/me`
- 명세: docs/api/chat.md, docs/api/gateway.md, docs/api/usage.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-02 채팅

### 완료 조건
- [ ] 성공: 대화 생성·목록(무한 스크롤 키셋)·삭제
- [ ] 성공: 모델을 골라 보내면 `accepted`에서 마스킹된 내 메시지와 배지(종류별 건수), `delta`에서 응답, `done`에서 남은 한도가 갱신된다
- [ ] 성공: 대체 모델이 답하면(`fallbackUsed`) 그 사실을 표시
- [ ] 실패(스트림 전): `QUOTA_EXCEEDED`, `RATE_LIMITED`(`Retry-After` 초 표시), `BLOCKED_BY_POLICY`, `MODEL_NOT_ALLOWED`를 code로 나눠 안내하고 입력은 지우지 않는다
- [ ] 실패(스트림 후): `event: error`(`ALL_PROVIDERS_UNAVAILABLE`, `PROVIDER_REJECTED`) 안내와 다시 보내기
- [ ] 빈 대화 목록, 로딩, 전송 중 상태

### 테스트 기준
- SSE 파서 단위 테스트: 청크가 이벤트 중간에서 잘려도 같은 결과
- MSW 스트림으로 성공·스트림 전 에러·스트림 후 에러 세 경로 검사
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f05}}
- {{f06}}
- {{f09}}
- {{f14}}
- {{f15}}
- {{f21}}
EOF

issue s05 "[S-05] 내 사용량 화면 (F-15, F-16)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-15, F-16 · 화면 S-05

### 영역
web

### 목표
이번 달 토큰과 환산 비용, 한도 대비 진행 막대, 일별 추이를 보여 줍니다.

### API
- `GET /usage/me`
- 명세: docs/api/usage.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-05 내 사용량

### 완료 조건
- [ ] 성공: 토큰, 비용(`costMicros` → 달러 표시는 웹), 한도 대비 진행 막대, 일별 추이
- [ ] 실패: 조회 실패 시 다시 시도 버튼, 사용 기록이 없으면 빈 상태 안내

### 테스트 기준
- `costMicros` → 달러 변환 단위 테스트(반올림 경계)
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f15}}
- {{f16}}
EOF

issue s07 "[S-07] 관리 대시보드 화면 (F-23)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-23 · 화면 S-07

### 영역
web

### 목표
요청 수, 비용, 오류율, 마스킹 건수, 부서·모델별 순위를 한눈에 봅니다.

### API
- `GET /admin/dashboard`
- 명세: docs/api/audit.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-07 관리 대시보드

### 완료 조건
- [ ] 성공: 기간을 바꾸면 숫자와 순위가 다시 불러와진다. DEPT_ADMIN은 자기 부서만 보인다
- [ ] 실패: MEMBER는 메뉴가 보이지 않고 주소로 들어와도 403 안내, 조회 실패 시 다시 시도

### 테스트 기준
- MSW로 ADMIN·DEPT_ADMIN 응답 렌더 검사
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f23}}
EOF

issue s08 "[S-08] 사용자·부서 관리 화면 (F-02, F-03, F-16)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-02, F-03, F-16, F-21 · 화면 S-08

### 영역
web

### 목표
가입 승인·거절, 역할 변경(ADMIN만), 사용자별 한도 조정, 부서 허용 모델 확인을 한 화면에서 합니다.

### API
- `GET /admin/members`, `POST /admin/members/{id}/approve`, `POST /admin/members/{id}/reject`, `PATCH /admin/members/{id}/role`, `PATCH /admin/members/{id}/department`
- `GET·POST /admin/departments`, `GET /admin/quotas`, `PUT /admin/members/{id}/quota`, `GET /admin/departments/{id}/models`
- 명세: docs/api/auth.md, docs/api/usage.md, docs/api/gateway.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-08 사용자·부서 관리

### 완료 조건
- [ ] 성공: 승인·거절하면 목록이 바로 갱신된다. 한도를 바꾸면 사용량 열이 갱신된다
- [ ] 성공: 역할 변경과 부서 생성·이동 컨트롤은 ADMIN에게만 보인다
- [ ] 실패: `MEMBER_NOT_PENDING`(다른 관리자가 먼저 처리), 403, 404를 code로 나눠 안내

### 테스트 기준
- 역할별로 보이는 컨트롤 검사(MSW)
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f02}}
- {{f03}}
- {{f16}}
- {{f21}}
EOF

issue s09 "[S-09] 모델 관리 화면 (F-08, F-09, F-21)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-08, F-09, F-21 · 화면 S-09

### 영역
web

### 목표
모델 등록, 토큰 단가, 대체 순서, 부서별 허용 모델을 관리합니다.

### API
- `GET·POST /admin/models`, `PATCH /admin/models/{id}`, `GET·PUT /admin/departments/{id}/models`
- 명세: docs/api/gateway.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-09 모델 관리

### 완료 조건
- [ ] 성공: 모델을 등록·수정하고 대체 모델을 고르면 목록에 대체 사슬이 보인다
- [ ] 성공: 부서별 허용 모델을 체크박스로 바꾸고 저장
- [ ] 실패: 순환 대체 설정 400, `MODEL_NOT_FOUND`, 입력 검증 오류를 필드 옆에 표시

### 테스트 기준
- 폼 검증(단가 음수, 자기 자신을 대체로 지정) 테스트
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f09}}
- {{f21}}
EOF

issue s10 "[S-10] 민감정보 정책 화면 (F-12, F-13, F-14)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-12, F-13, F-14 · 화면 S-10

### 영역
web

### 목표
탐지 항목을 켜고 끄고, 처리 방식(마스킹·차단)을 고르고, 입력 예시로 정책을 시험합니다.

### API
- `GET /admin/pii-policies`, `PUT /admin/pii-policies/{piiType}`, `POST /admin/pii-policies/test`
- 명세: docs/api/guard.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-10 민감정보 정책

### 완료 조건
- [ ] 성공: 항목별 토글과 처리 방식을 바꾸면 저장되고, 테스트 입력창에 마스킹 결과·종류별 건수·차단 여부가 보인다
- [ ] 실패: 저장 실패 시 이전 값으로 되돌리고 안내. 테스트 입력은 브라우저 저장소에 남기지 않는다

### 테스트 기준
- 정책 변경 → 테스트 결과 갱신 흐름(MSW)
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f13}}
- {{f14}}
EOF

issue s11 "[S-11] 감사 로그 화면 (F-22)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-22 · 화면 S-11

### 영역
web

### 목표
사용자·기간·모델·마스킹 여부·결과(거절 포함)로 감사 로그를 거르고 상세를 봅니다.

### API
- `GET /admin/audit-logs`, `GET /admin/audit-logs/{id}`
- 명세: docs/api/audit.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-11 감사 로그

### 완료 조건
- [ ] 성공: 필터를 바꾸면 커서를 버리고 첫 페이지부터 다시 부른다. 다음 페이지는 `nextCursor`로
- [ ] 성공: 상세에서 마스킹된 본문과 메타데이터(모델, 대체 여부, 탐지 건수, 결과)를 본다
- [ ] 실패: `INVALID_CURSOR`면 첫 페이지로, 결과가 없으면 빈 상태 안내

### 테스트 기준
- 필터 변경 시 커서 초기화 검사(MSW)
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f22}}
EOF

issue s03 "[S-03·S-04] 템플릿 목록·편집 화면 (F-19)" "type:feat,area:web" "$MVP" <<'EOF'
### 기능 ID
F-19 · 화면 S-03, S-04

### 영역
web

### 목표
템플릿을 찾고, 만들고, 고치고, "이 템플릿으로 채팅"으로 바로 대화를 시작합니다(변수 채우기 F-20은 확장).

### API
- `GET·POST /templates`, `GET·PATCH /templates/{id}`
- 명세: docs/api/template.md

### 테이블
없음(백엔드 선행 이슈)

### 화면
S-03 템플릿 목록, S-04 템플릿 편집

### 완료 조건
- [ ] 성공: 공개 범위 필터와 검색, 키셋 페이지. "이 템플릿으로 채팅"을 누르면 S-02 입력창에 본문이 들어간다
- [ ] 성공: 공개 범위 선택지는 내 역할로 고를 수 있는 것만 보인다
- [ ] 실패: `TEMPLATE_VISIBILITY_FORBIDDEN`, `BLOCKED_BY_POLICY`(어떤 종류가 걸렸는지) 안내, 입력은 유지

### 테스트 기준
- 역할별 공개 범위 선택지 검사, 저장 실패 시 입력 유지(MSW)
- 타입 검사와 ESLint 통과

### 선행 이슈
- {{s01}}
- {{f19}}
EOF

# ───────────────────────── MVP 배포 ─────────────────────────

issue deploy "[배포] Docker Compose와 GitHub Actions로 EC2 한 대에 배포" "type:chore,area:infra" "$MVP" <<'EOF'
### 영역
infra

### 목표
백엔드, 웹, MySQL, Redis를 EC2 한 대에 Docker Compose로 올리고, GitHub Actions가 빌드부터 배포까지 합니다. 실사용자 3~5명이 https 주소로 씁니다.

### 구성
- 이미지: 백엔드 Docker 이미지, 웹 정적 빌드를 서빙하고 `/api`를 백엔드로 넘기는 리버스 프록시(Caddy 또는 nginx). GHCR에 커밋 SHA 태그로 올림
- `docker-compose.prod.yml`: proxy, backend, mysql 8.4(볼륨), redis 7.4. `restart: unless-stopped`
- 워크플로: `main` 푸시와 수동 실행(`workflow_dispatch`) → 테스트 → 이미지 빌드·푸시 → SSH로 EC2에서 `compose pull && up -d` → 헬스체크
- 시크릿: GitHub Secrets에만 둠(`EC2_HOST`, `EC2_USER`, `EC2_SSH_KEY`, `GEMINI_API_KEY`, `GROQ_API_KEY`, `JWT_SECRET`, `MYSQL_PASSWORD` 등). EC2의 `.env`는 워크플로가 만들고 레포에는 없음
- HTTPS: 리프레시 토큰 쿠키가 `Secure`라서 https가 필요. 도메인과 자동 인증서(Caddy 또는 certbot)
- `/actuator`: 외부에는 `health`만. 관리 포트는 보안 그룹에서 닫음(결정 Q8)

### 사람이 할 일
EC2 인스턴스, 보안 그룹, 도메인 준비와 GitHub Secrets 입력

### 완료 조건
- [ ] 성공: `main`에 병합하면 사람 손 없이 새 이미지가 배포되고, https 주소에서 가입 → 승인 → 로그인 → 채팅(실제 Gemini)이 된다
- [ ] 성공: `/actuator/health` 200, 인스턴스 재부팅 뒤 컨테이너가 다시 뜨고 MySQL 데이터가 남아 있다
- [ ] 실패: 헬스체크가 실패하면 이전 SHA 태그로 되돌리고 워크플로가 실패로 끝난다(D3에서 씀)
- [ ] 실패: 시크릿이 빠지면 배포 전에 워크플로가 멈추고, 로그에 시크릿 값이 나오지 않는다
- [ ] 실패: 외부에서 관리 포트와 MySQL·Redis 포트에 접속할 수 없다

### 테스트 기준
- 성공한 워크플로 실행 기록과 `curl https://<도메인>/actuator/health` 결과를 PR에 붙인다
- 롤백 절차를 한 번 실제로 실행해 걸린 시간을 적는다
- 외부에서 관리 포트 접속 거절 확인

### 선행 이슈
- {{s01}}
- {{s02}}
EOF

# ───────────────────────── MVP 실험 ─────────────────────────

issue e1 "[E1] 한도 동시 예약 실험" "type:test,area:backend" "$MVP" <<'EOF'
### 관련 기능
{{f16}}. 같은 날 진행합니다. Before는 {{f16}}의 락 없는 첫 구현에서 재고, 그 다음에 락을 넣습니다.

### 가설
락 없이 읽고 비교하고 쓰면 동시 요청에서 한도를 넘는 예약이 생기고, 한도 행 비관적 락으로 0건이 됩니다.

### 조건
- 로컬 Docker Compose(MySQL 8.4, Redis 7.4) + 백엔드 1개, 같은 조건 3회 실행 후 중앙값
- 한 회원, 남은 한도로 정확히 N건만 예약할 수 있게 한도를 맞추고 동시에 50건 예약
- 메시지 전송 API가 아직 없으므로 예약 유스케이스를 동시성 테스트(스레드 풀)로 직접 부릅니다. {{f06}} 뒤 k6로 같은 시나리오를 다시 재는 것은 선택

### Before · After
- Before: 락 없이 `SELECT` → 비교 → `UPDATE`
- After: `SELECT ... FOR UPDATE` + `MonthlyQuota.reserve()` 도메인 메서드

### 지표
한도 초과 예약 건수, TPS

### 합격 조건
After에서 초과 예약 0건(3회 모두). TPS는 Before 대비 값을 그대로 기록

### 기록 위치
`docs/experiments/E1.md`(가설, 조건, Before 결과, After 결과, 해석, 결과 파일 경로). 수치는 결과 파일에서만 옮깁니다. 해석은 사람이 씁니다.
EOF

issue e2 "[E2] LLM 지연 격리 실험" "type:test,area:backend" "$MVP" <<'EOF'
### 관련 기능
{{f06}}. 같은 날 진행합니다. Before는 {{f06}}을 트랜잭션 하나로 감싼 첫 구현에서 재고, 그 다음에 트랜잭션을 나눕니다.

### 가설
트랜잭션 안에서 모델을 부르면 모델 지연 동안 DB 커넥션이 묶여 관계없는 API까지 느려지고, 호출을 트랜잭션 밖으로 빼면 다른 API가 정상으로 응답합니다.

### 조건
- 가짜 모델 지연 10초(`llm.fake.enabled=true`), 커넥션 풀 크기 고정(값을 기록)
- k6(`load-test/`)로 메시지 전송 부하를 거는 동안 `GET /api/v1/conversations`를 함께 호출. 3회 실행 후 중앙값
- 지표는 관리 포트의 `hikaricp.connections.pending`, `hikaricp.connections.acquire`에서 읽음

### Before · After
- Before: 트랜잭션 안에서 모델 호출
- After: 트랜잭션 1(예약) → 트랜잭션 밖 호출 → 트랜잭션 2(정산)

### 지표
커넥션 대기 시간, 대화 목록 API p95와 오류율

### 합격 조건
모델 지연 중에도 대화 목록 API 오류율 0%, p95가 지연 없는 기준선과 같은 수준

### 기록 위치
`docs/experiments/E2.md`. 수치는 k6 결과 파일에서만 옮깁니다.
EOF

issue e3 "[E3] 대체 모델 전환 실험" "type:test,area:backend" "$MVP" <<'EOF'
### 관련 기능
{{f09}}. 같은 날 진행합니다. Before는 {{f09}}을 넣기 전(기본 모델만 호출)에 잽니다.

### 가설
기본 모델 실패율이 올라가도 대체 전환과 서킷 브레이커가 있으면 사용자 요청 성공률이 유지됩니다.

### 조건
- 가짜 모델 두 개(기본, 대체). 기본 모델 실패율 50%, 100% 두 조건, 각 3회 실행 후 중앙값
- k6로 메시지 전송 부하, 전환 횟수는 `relay.gateway.fallback` 카운터

### Before · After
- Before: 기본 모델만 호출
- After: 대체 모델 전환 + 서킷 브레이커

### 지표
요청 성공률, 전환까지 걸린 시간 p95

### 합격 조건
기본 모델 전면 장애(실패율 100%)에도 성공률 99% 이상

### 기록 위치
`docs/experiments/E3.md`. 수치는 결과 파일에서만 옮깁니다.
EOF

# ───────────────────────── 확장 기능 ─────────────────────────

issue x-f04 "[F-04] 사내 API 키 발급" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
사람 대신 스크립트가 게이트웨이를 부르도록 회원별 API 키를 발급·폐기합니다. 키는 해시로만 저장하고 발급 때 한 번만 보여 줍니다. 참고: docs/service-overview.md F-04
EOF

issue x-f07 "[F-07] 대화 제목 자동 생성" "type:feat,area:backend" "$EXT" <<'EOF'
첫 응답 뒤 대화 제목을 모델로 만들어 `conversation.title`이 null일 때만 채웁니다. 사용량 원장에 따로 기록합니다. 참고: docs/api/chat.md
EOF

issue x-f10 "[F-10] 같은 요청 응답 캐싱(Redis)" "type:feat,area:backend" "$EXT" <<'EOF'
마스킹된 본문과 모델이 같은 요청의 응답을 Redis에 캐싱합니다. 흐름에서 민감정보 검사(4)와 모델 호출(5) 사이에 들어갑니다. 캐시 적중은 토큰을 쓰지 않은 것으로 원장에 남깁니다. 참고: docs/service-overview.md "핵심 흐름"
EOF

issue x-f16 "[F-16] 부서 월 상한" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
MVP는 회원 월 한도만 막고 부서는 합계만 보여 줍니다(결정 Q4). 부서 상한을 넣으면 잠글 행이 둘이 되므로 E1 설계(락 순서)를 다시 봅니다. 참고: docs/api/usage.md
EOF

issue x-f17 "[F-17] 일별 사용량 집계 배치" "type:feat,area:backend" "$EXT" <<'EOF'
`usage_record`와 `audit_log`를 KST 날짜별로 묶는 집계 테이블과 배치를 만들고, 내 사용량·대시보드 조회를 집계 테이블로 옮깁니다. 참고: docs/api/usage.md, docs/api/audit.md
EOF

issue x-f18 "[F-18] 한도 80% 도달 알림" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
정산 때 사용량이 월 한도의 80%를 처음 넘으면 한 번 알립니다(화면 배너). 같은 달에 중복 알림이 없게 합니다.
EOF

issue x-f20 "[F-20] 템플릿 변수 채워 넣기" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
`{{고객명}}` 같은 변수를 템플릿에서 찾아 입력 폼으로 받고, 채운 본문으로 채팅을 시작합니다(S-03, S-04). 채운 값도 민감정보 검사를 거칩니다.
EOF

issue x-f24 "[F-24] 문의·피드백 접수와 처리 (S-06, S-12)" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
직원이 문의를 쓰고 처리 상태(접수·처리 중·완료)를 보며, 플랫폼 관리자가 상태를 바꾸고 답합니다. 화면 S-06, S-12.
EOF

issue x-f25 "[F-25] 제공사 상태 표시" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
관리 대시보드(S-07)에 제공사별 최근 오류율, 대체 전환 횟수, 서킷 상태를 보여 줍니다. D1 훈련의 탐지 경로입니다.
EOF

issue x-stream "[F-06] 토큰 단위 스트리밍" "type:feat,area:backend,area:web" "$EXT" <<'EOF'
MVP는 응답을 다 받은 뒤 `delta`를 한 번 보냅니다(결정 Q7). 토큰 단위로 흘려보내고, 대체 전환은 첫 토큰을 보내기 전까지만 합니다. E3를 다시 잽니다.
EOF

# ───────────────────────── 확장 실험·훈련 ─────────────────────────

issue e4 "[E4] 감사 로그 깊은 페이지 실험" "type:test,area:backend" "$EXT" <<'EOF'
### 관련 기능
{{f22}}

### Before · After
- Before: offset 페이지네이션
- After: 복합 인덱스 + 키셋(`(occurredAt, id)`)

### 조건
감사 로그 100만 건, 깊은 페이지 조회. 3회 실행 후 중앙값

### 지표
p95, 스캔 행 수(`EXPLAIN`)

### 합격 조건
페이지 깊이와 무관하게 스캔 행 수가 일정

### 기록 위치
`docs/experiments/E4.md`
EOF

issue e5 "[E5] 감사·사용량 기록 방식 실험" "type:test,area:backend" "$EXT" <<'EOF'
### 관련 기능
{{f15}}, {{f22}}

### Before · After
- Before: 요청 처리 중 동기 기록
- After: Outbox + 폴링 워커, 멱등 소비

### 조건
메시지 전송 부하 중 기록. 3회 실행 후 중앙값

### 지표
전송 p99, 유실·중복 건수, 반영 지연(`recordedAt - occurredAt`)

### 합격 조건
유실 0건, 중복 반영 0건

### 기록 위치
`docs/experiments/E5.md`
EOF

issue e6 "[E6] 스킬 효과 실험" "type:test,area:infra" "$EXT" <<'EOF'
### Before · After
- Before: 일반 프롬프트
- After: 스킬, CLAUDE.md, hook 적용

### 조건
같은 기준 작업 세트(예: 기능 3개). 작업 세트 정의를 먼저 고정합니다

### 지표
테스트 1회 통과율, 사람이 고친 줄 수, 작업당 사용량

### 합격 조건
측정값을 그대로 보고(좋고 나쁨을 미리 정하지 않음)

### 기록 위치
`docs/experiments/E6.md`, PR별 "AI 검증" 기록
EOF

issue d1 "[D1] 기본 모델 429 폭주 장애 훈련" "type:test,area:infra" "$EXT" <<'EOF'
### 관련
{{f09}}, {{deploy}}, {{x-f25}}

### 주입
가짜 모델이 429만 응답하도록 설정

### 기대 탐지 · 복구
대체 전환 횟수 급증, 대시보드 제공사 상태 → 대체 모델로 자동 전환, 서킷 열림 확인

### 지표 · 합격 조건
사용자 오류율과 전환 지표를 기록. 사용자 요청은 대체 모델로 성공

### 기록 위치
`docs/incidents/D1.md`(타임라인, 탐지 경로, 원인, 복구, 재발 방지)
EOF

issue d2 "[D2] Outbox 워커 중단 장애 훈련" "type:test,area:infra" "$EXT" <<'EOF'
### 관련
{{f15}}, {{f22}}, {{deploy}}

### 주입
워커 스케줄을 끈 채 메시지 전송

### 기대 탐지 · 복구
미처리 Outbox 건수 증가 → 워커 재기동 후 재처리

### 지표 · 합격 조건
유실 0건, 중복 반영 0건

### 기록 위치
`docs/incidents/D2.md`
EOF

issue d3 "[D3] 한도 결함 배포 장애 훈련" "type:test,area:infra" "$EXT" <<'EOF'
### 관련
{{f16}}, {{deploy}}

### 주입
한도 비교를 뺀 이미지를 배포하고 부하

### 기대 탐지 · 복구
한도 초과 사용 회원 발생 → 이전 이미지로 롤백, 초과분 기록

### 지표 · 합격 조건
롤백 시간, 초과 건수

### 기록 위치
`docs/incidents/D3.md`
EOF

# ───────────────────────── 결과 ─────────────────────────

echo
echo "만듦 ${#created[@]}건"
[[ ${#created[@]} -gt 0 ]] && printf '  %s\n' "${created[@]}"
echo "이미 있어 건너뜀 ${#skipped[@]}건"
[[ ${#skipped[@]} -gt 0 ]] && printf '  %s\n' "${skipped[@]}"
exit 0
