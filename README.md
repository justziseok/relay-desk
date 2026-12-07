# relay-desk

직원이 외부 LLM을 안전하게, 정해진 예산 안에서 쓰도록 권한·사용량 한도·민감정보·감사 로그를 중간에서 관리하는 사내 AI 게이트웨이입니다.

## 스택

| 영역 | 사용 |
| --- | --- |
| backend | Java 21, Spring Boot 4.1, Spring Security(oauth2-resource-server), Spring Data JPA, MySQL 8.4, Redis 7.4, Gradle |
| backend 테스트 | JUnit 5, AssertJ, Mockito, Testcontainers, WireMock, ArchUnit |
| web | Vite, React, TypeScript, React Router, TanStack Query, Tailwind CSS, shadcn/ui |
| web 테스트 | Vitest, React Testing Library, MSW |
| CI | GitHub Actions(경로별 검사, `ci-ok` 필수 체크), Claude Code PR 리뷰 |

## 로컬 실행

필요한 것: JDK 21, Node.js 24, Docker.

1. 환경 변수 파일을 만들고 비밀번호를 채웁니다. `.env.local`은 커밋하지 않습니다.

   ```bash
   cp backend/.env.example backend/.env.local
   ```

2. MySQL과 Redis를 띄웁니다.

   ```bash
   docker compose -f backend/compose.yaml --env-file backend/.env.local up -d
   ```

3. 백엔드를 띄웁니다(기본 포트 8080). 설정값은 모두 환경 변수로 받습니다.

   ```bash
   cd backend
   set -a && . ./.env.local && set +a
   ./gradlew bootRun
   ```

4. 웹을 띄웁니다. `/api` 요청은 Vite 프록시가 백엔드로 넘깁니다. 대상은 `API_PROXY_TARGET`으로 바꿀 수 있습니다(기본 `http://localhost:8080`).

   ```bash
   cd web
   npm ci
   npm run dev
   ```

검사:

```bash
cd backend && ./gradlew test          # Testcontainers가 MySQL을 띄우므로 Docker가 필요합니다
cd web && npm run typecheck && npm run lint && npm test
```

## 아키텍처

```mermaid
flowchart LR
    browser[브라우저] --> web["web<br/>Vite + React"]
    web -- "/api (같은 출처)" --> backend["backend<br/>Spring Boot"]
    backend --> mysql[(MySQL)]
    backend --> redis[(Redis)]
    backend --> gemini[Gemini API]
    backend --> groq[Groq API]
```

## 문서

- [서비스 개요](docs/service-overview.md): 기능 ID(F-xx)와 화면 ID(S-xx)
- [검증 계획](docs/verification-plan.md): 실험과 장애 훈련
- [ADR](docs/adr/): 설계 결정
- [API](docs/api/README.md)
