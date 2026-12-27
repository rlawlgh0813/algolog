# Development Log

AlgoLog 구현 과정을 이슈 단위로 기록합니다. GitHub Issue를 함께 사용할 수 있으면 같은 번호로 연결합니다.

## #1 Spring Boot 프로젝트 초기 세팅

### 브랜치

- `feature/#1-spring-boot-setup`

### 목적

문서 중심으로 정리되어 있던 AlgoLog 레포를 실제 Spring Boot 백엔드 프로젝트로 전환합니다.

### 작업 내용

- Spring Boot Gradle 프로젝트 생성
- Gradle Wrapper 추가
- 기본 애플리케이션 클래스 생성
- 테스트 기본 클래스 생성
- H2 기반 로컬 개발 DB 설정
- JPA 기본 설정 추가
- README 진행 상태와 로컬 실행 방법 갱신

### 포함 의존성

- Spring Web
- Spring Data JPA
- Spring Security
- Bean Validation
- Lombok
- H2 Database
- MySQL Driver

### 검증

```powershell
.\gradlew.bat test
```

결과: 성공

### 메모

현재 로컬 환경에 GitHub CLI(`gh`)가 설치되어 있지 않아 GitHub Issue 자동 생성은 보류했습니다. 이후 `#1` 이슈를 GitHub에서 생성하면 이 브랜치와 커밋을 연결할 수 있습니다.

## #3 도메인 엔티티 구현

### 브랜치

- `feature/#3-domain-entities`

### 목적

문서에 정리한 AlgoLog 핵심 도메인을 JPA 엔티티로 구현합니다.

### 작업 내용

- `BaseTimeEntity` 추가
- `User` 엔티티 추가
- `Problem` 엔티티 추가
- `SolutionRecord` 엔티티 추가
- `CounterExample` 엔티티 추가
- `SolvingStatus`, `Visibility` enum 추가
- JPA Auditing 활성화

### 설계 메모

- `User` 테이블은 예약어 충돌을 피하기 위해 `users`로 지정했습니다.
- `Problem`은 `platform + problemNumber` 조합에 유니크 제약을 둡니다.
- 초기 구현에서는 양방향 연관관계를 열지 않고, `SolutionRecord`, `CounterExample`에서 필요한 `ManyToOne`만 둡니다.
- `createdAt`, `updatedAt`은 `BaseTimeEntity`와 JPA Auditing으로 공통 처리합니다.

### 트러블슈팅

PowerShell `Set-Content -Encoding UTF8`로 Java 파일을 생성하면서 BOM 문자가 붙어 `illegal character: '\ufeff'` 컴파일 오류가 발생했습니다. Java 파일을 UTF-8 BOM 없이 다시 저장해 해결했습니다.

### 검증

```powershell
.\gradlew.bat test
```

결과: 성공

## #5 전역 예외 처리 구조 구현

### 브랜치

- `feature/#5-global-exception`

### 목적

기능별 API 구현 전에 예외 응답 형식을 통일하여 인증, Problem, SolutionRecord 기능에서 같은 방식으로 실패 응답을 내려줄 수 있게 합니다.

### 작업 내용

- `ErrorCode` enum 추가
- `BusinessException` 추가
- `ErrorResponse` 추가
- `GlobalExceptionHandler` 추가
- Bean Validation 실패 응답 처리

### 설계 메모

- `ErrorCode`는 HTTP 상태와 기본 메시지를 함께 가집니다.
- Service 계층에서는 `BusinessException`을 던지고, ControllerAdvice가 HTTP 응답으로 변환합니다.
- Validation 실패는 필드별 오류를 `fieldErrors`에 담아 반환합니다.
- Spring Security Filter 단계에서 발생하는 인증/인가 예외는 이후 인증 구현 단계에서 별도 entry point/access denied handler로 보강합니다.

### 검증

```powershell
.\gradlew.bat test
```

결과: 성공

## #7 회원가입 API 구현

### 브랜치

- `feature/#7-auth-signup`

### 목적

사용자가 이메일, 비밀번호, 닉네임으로 가입할 수 있는 API를 구현합니다.

### 작업 내용

- `UserRepository` 추가
- `SignupRequest`, `SignupResponse` DTO 추가
- `AuthService` 추가
- `AuthController` 추가
- `SecurityConfig` 추가
- BCrypt 기반 `PasswordEncoder` 설정
- 이메일 중복 검증 추가
- 회원가입 성공/중복 이메일 API 테스트 추가

### 설계 메모

- 비밀번호는 평문으로 저장하지 않고 BCrypt로 암호화합니다.
- Entity를 API 응답으로 직접 반환하지 않고 응답 DTO를 사용합니다.
- 이메일 중복은 Service 계층에서 먼저 검증하고, 이후 DB 유니크 제약과 함께 보호합니다.
- JWT 구현 전까지는 Security 설정에서 요청을 임시로 허용하고, 로그인/JWT 단계에서 인증 필요한 API를 잠글 예정입니다.

### 트러블슈팅

Spring Boot 4에서는 기존 Boot 3 예제와 달리 `AutoConfigureMockMvc` 패키지가 `org.springframework.boot.webmvc.test.autoconfigure`로 이동했고, Jackson도 3.x 계열의 `tools.jackson.databind.ObjectMapper`를 사용합니다. 테스트 컴파일 실패 후 Gradle 의존성과 jar 내부 패키지를 확인해 수정했습니다.

### 검증

```powershell
.\gradlew.bat test
```

결과: 성공

## #9 로그인 API와 JWT 발급 구현

### 브랜치

- `feature/#9-auth-login-jwt`

### 목적

회원가입한 사용자가 이메일과 비밀번호로 로그인하고, 이후 인증 API에서 사용할 JWT Access Token을 발급받을 수 있게 합니다.

### 작업 내용

- `LoginRequest`, `LoginResponse` DTO 추가
- 로그인 API 추가
- 이메일 기반 사용자 조회와 BCrypt 비밀번호 검증 추가
- HMAC-SHA256 기반 JWT Access Token 발급 컴포넌트 추가
- JWT 설정값 추가
  - `JWT_SECRET`
  - `JWT_ACCESS_TOKEN_EXPIRATION_MILLIS`
- Security 설정에 로그인 엔드포인트 허용과 stateless 세션 정책 추가
- 로그인 성공/실패 API 테스트 추가

### 설계 메모

- 로그인 실패는 계정 존재 여부를 노출하지 않도록 `INVALID_LOGIN`으로 통일했습니다.
- JWT secret과 만료 시간은 환경변수로 덮어쓸 수 있게 하고, 로컬 개발 기본값만 `application.yml`에 두었습니다.
- 이번 단계에서는 토큰 발급까지만 구현하고, 요청마다 토큰을 검증하는 인증 필터와 권한 실패 응답은 이후 인증/인가 이슈에서 보강합니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## #10 Problem CRUD and search API

### 브랜치

- `feature/#10-problem-api`

### 목적

문제 메타데이터를 등록, 조회, 검색할 수 있는 API를 구현합니다.

### 작업 내용

- `ProblemRepository` 추가
- `ProblemCreateRequest`, `ProblemResponse` DTO 추가
- 공통 페이지 응답 DTO 추가
- 문제 등록 API 추가
- 문제 단건 조회 API 추가
- 플랫폼, 난이도, 키워드 기반 문제 목록 검색 API 추가
- `platform + problemNumber` 중복 검증 추가
- 문제 API 통합 테스트 추가

### 설계 메모

- 문제는 특정 사용자의 소유가 아니라 서비스 전체에서 공유하는 메타데이터로 처리합니다.
- 키워드는 문제 번호와 제목에 대해 부분 검색합니다.
- 문서상 문제 등록은 인증이 필요하지만, 현재 단계에서는 JWT 검증 필터가 아직 없으므로 엔드포인트 인증 강제는 이후 인증/인가 이슈에서 보강합니다.
- 이후 `#11`에서 JWT 검증 필터가 추가되면서 문제 등록 API도 인증 필요 정책을 따르게 되었습니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## #11 SolutionRecord CRUD API

### 브랜치

- `feature/#11-solution-record-api`

### 목적

AlgoLog의 핵심 도메인인 풀이 기록을 작성, 조회, 수정, 삭제할 수 있게 합니다.

### 작업 내용

- JWT 토큰 검증과 userId 추출 기능 추가
- JWT 인증 필터 추가
- Security 인증/인가 실패 JSON 응답 추가
- `SolutionRecordRepository` 추가
- 풀이 기록 작성 API 추가
- 내 풀이 기록 목록 조회 API 추가
- 풀이 기록 상세 조회 API 추가
- 풀이 기록 수정 API 추가
- 풀이 기록 삭제 API 추가
- SolutionRecord 요청/응답 DTO 추가
- Problem API 등록 테스트에 인증 흐름 반영
- SolutionRecord API 통합 테스트 추가

### 설계 메모

- 풀이 기록 작성자는 요청 바디로 받지 않고 JWT의 subject userId로 결정합니다.
- 수정/삭제와 현재 상세 조회는 작성자만 가능하도록 기본 접근 제한을 걸었습니다.
- 공개 풀이의 비로그인 상세 조회, 비공개 조회 차단 같은 공개/비공개 정책은 `#13`에서 별도로 정리합니다.
- 반례 목록은 아직 `#12` 범위이므로 상세 응답에서는 빈 배열로 반환합니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## #13 Visibility and ownership authorization

### 브랜치

- `feature/#13-visibility-authorization`

### 목적

공개/비공개 풀이 기록과 작성자 기반 수정/삭제 권한을 일관되게 처리합니다.

### 작업 내용

- 공개 풀이 기록 상세 조회를 비로그인 사용자에게 허용
- 공개 풀이 기록 상세 조회를 다른 로그인 사용자에게 허용
- 비공개 풀이 기록 상세 조회를 작성자에게만 허용
- 수정/삭제 작성자 전용 정책 유지
- 공개/비공개/작성자 케이스 통합 테스트 추가

### 설계 메모

- 상세 조회 엔드포인트는 Security 레벨에서는 열어두고, Service 계층에서 `visibility`와 현재 사용자 ID를 기준으로 접근 가능 여부를 판단합니다.
- 비공개 풀이 기록을 비로그인 또는 다른 사용자가 조회하면 `ACCESS_DENIED`를 반환합니다.
- 반례 조회 권한은 `#12` CounterExample API 구현 때 SolutionRecord 조회 권한과 같은 기준으로 연결합니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## #12 CounterExample API

### 브랜치

- `feature/#12-counter-example-api`

### 목적

풀이 과정에서 실패했던 입력과 오답 원인을 별도 반례로 기록할 수 있게 합니다.

### 작업 내용

- `CounterExampleRepository` 추가
- `CounterExampleCreateRequest`, `CounterExampleResponse` DTO 추가
- 반례 작성 API 추가
- 특정 풀이 기록의 반례 목록 조회 API 추가
- 반례 작성자 권한 검증 추가
- 공개/비공개 풀이 기록의 반례 조회 권한 적용
- 풀이 기록 삭제 시 연결된 반례 삭제 처리
- CounterExample API 통합 테스트 추가

### 설계 메모

- 반례 작성은 풀이 기록 작성자만 가능합니다.
- 반례 조회 권한은 연결된 SolutionRecord의 공개/비공개 조회 권한을 그대로 따릅니다.
- 현재 SolutionRecord와 CounterExample은 단방향 연관관계이므로, 풀이 기록 삭제 시 Service 계층에서 반례를 먼저 삭제합니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## #14 Public solution exploration and filters

### 브랜치

- `feature/#14-public-solution-exploration`

### 목적

사용자가 공개 풀이와 자신의 학습 기록을 조건별로 탐색할 수 있게 합니다.

### 작업 내용

- 공개 풀이 목록 조회 API 추가
- 특정 문제의 공개 풀이 목록 조회 API 추가
- 플랫폼, 난이도, 해결 상태, 복습 필요 여부 필터 추가
- 공개 풀이 목록 페이징 응답 적용
- 특정 문제가 없을 때 `PROBLEM_NOT_FOUND` 응답 처리
- 공개 풀이 탐색 통합 테스트 추가

### 설계 메모

- 공개 탐색 API는 인증 없이 접근할 수 있습니다.
- 목록 조회는 `visibility = PUBLIC`인 풀이 기록만 반환합니다.
- 특정 문제의 공개 풀이 조회는 먼저 Problem 존재 여부를 확인한 뒤 공개 풀이만 조회합니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## #15 README, API spec, and development log 정리

### 브랜치

- `docs/#15-refresh-mvp-docs`

### 목적

MVP 구현 결과를 문서와 포트폴리오 설명에 맞게 정리합니다.

### 작업 내용

- README 구현 현황과 실행 방법 갱신
- API 명세를 구현된 DTO와 응답 형식에 맞게 조정
- 공개 풀이 탐색 응답 예시 추가
- development log 이슈 순서 정리
- troubleshooting 문서에 구현 중 실제 설계 판단 기록 추가

### 설계 메모

- API 상세 구현은 이미 테스트로 검증되어 있으므로 이번 작업은 코드 변경 없이 문서 정합성에 집중합니다.
- README는 새 사용자가 로컬 실행, 테스트, H2 접속, 기본 API 호출을 바로 따라 할 수 있는 정도로 보강합니다.

### 검증

```bash
./gradlew test
```

결과: 성공

## 배포 준비부터 관측까지 (2026-12)

MVP 뒤의 작업은 이슈와 브랜치를 따로 두지 않고 main 에 단계별로 커밋했습니다. 단계마다 붙이기 전과 뒤를 재고, 값과 방법을 문서에 남겼습니다.

| 단계 | 한 일 | 커밋 | 기록 |
| --- | --- | --- | --- |
| 배포 준비 | 동시 가입 409, 잘못된 요청 4xx, Docker 이미지, Compose, 상태 확인 주소, 서버 첫 기동 스크립트 | `b6cfb20` `8cb0858` `a20ae65` `e56e91d` | [Deploy](deploy.md) |
| 부하 시험 · 색인 | 풀이 10만 건 넣기, k6 장면, N+1 제거, 색인, 동적 쿼리 | `4ff978e` `90d4859` `c04b03e` | [Performance](performance.md#결과) |
| 캐시 | 공개 목록 총 건수를 Redis 에 10초 보관, 측정 방법 고침(코어 고정, 번갈아 재기) | `1b1b086` `7fa8c12` `41dea34` | [Performance](performance.md#총-건수-캐시-redis) |
| 이벤트 처리 | 문제 통계 API, 아웃박스 → 릴레이 → Kafka → 소비자, 같은 이벤트는 한 번만 | `d23c48e` `176019f` `e5aae14` | [Performance](performance.md#문제-통계-분리-kafka) |
| 관측 · 장애 대응 | 관리 포트 지표, Prometheus 경보 규칙, Grafana 대시보드, 장애 실험, 깊은 쪽 조회 수정 | `a01368a` `62bd7ac` `850947c` `d254c98` | [Observability](observability.md), [Incident Report](incident-report.md) |
| 정리 | README 를 결과 중심으로 다시 씀, 장애 실험 시연 화면 | | [README](../README.md) |

### 검증

```bash
./gradlew test
```

결과: 통합 시험 53개 성공 (GitHub Actions)
