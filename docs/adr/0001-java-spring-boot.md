# 0001. 백엔드는 Java 21과 Spring Boot 4.1로 만든다

- 상태: 결정됨(2026-12-06, [서비스 개요](../service-overview.md) "범위와 기술 방향")
- 관련: PR #3(개요 문서에 남은 Kotlin 스택을 바로잡음)

## 배경

relay-desk는 카카오뱅크 사내 서비스 백엔드 엔지니어 인턴 공고를 겨냥한 1인 포트폴리오입니다. 12월 16일까지 9일 안에 MVP를 만들고, 면접에서 설계 판단과 AI 결과물 검증 과정을 설명해야 합니다. 동시성 제어(한도 예약), 트랜잭션 경계(모델 호출을 트랜잭션 밖으로), 서킷 브레이커, Outbox를 직접 다루는 프로젝트입니다.

## 선택지

1. **Java 21 + Spring Boot 4.1.** 공고 직무의 주력 스택과 같습니다. JPA 비관적 락, `TransactionTemplate`, Spring Security JWT 리소스 서버, Testcontainers 같은 필요한 도구가 모두 표준으로 있습니다. sealed interface와 record, switch 패턴 매칭으로 `CompletionResult` 같은 결과 타입을 표현할 수 있습니다.
2. **Kotlin + Spring Boot.** 문법은 더 짧지만, 면접에서 설명할 대상이 언어가 아니라 설계라서 얻는 것이 적습니다. 처음 개요 문서에 남았던 Kotlin 흔적은 PR #3에서 지웠습니다.
3. **Node.js(NestJS) 등 다른 런타임.** SSE와 I/O는 가볍지만 공고 스택과 멀고, JPA 수준의 락·트랜잭션 도구를 따로 골라야 합니다.

## 결정

Java 21, Spring Boot 4.1, Spring Security, JPA(Hibernate), MySQL 8.4, Redis 7.4를 씁니다. 코드 구조와 규칙은 `backend-architecture` 스킬을 따릅니다.

## 결과

- 좋은 점: 공고와 같은 스택이라 면접에서 바로 이어집니다. 스킬의 코드 템플릿이 Java 21 문법 검사를 이미 통과했습니다.
- 감수하는 점: Spring Boot 4는 Jackson 3(`JsonMapper`) 등 3.x와 다른 API가 있어 예제와 블로그 글을 그대로 쓰기 어렵습니다. 스킬 예시는 아직 Spring과 함께 컴파일하지 않았으므로, `backend/`를 처음 만드는 PR에서 컴파일하고 고칩니다.
