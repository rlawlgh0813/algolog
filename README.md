# AlgoLog

알고리즘 문제 풀이 과정을 구조화해서 기록하는 backend project입니다.

블로그나 노션에 풀이를 자유롭게 적는 방식은 편하지만, 문제 정보, 오답 원인, 반례, 복습 필요 여부를 일관된 기준으로 다시 찾기 어렵습니다. AlgoLog는 풀이 기록을 `Problem`, `SolutionRecord`, `CounterExample`로 분리해 저장하고, 사용자가 자신의 문제 풀이 과정을 복습 가능한 데이터로 관리할 수 있게 만드는 것을 목표로 합니다.

> Status: MVP implemented
>
> Current stage: 부하 시험, 캐시, 이벤트 처리, 관측까지 구현. Azure VM 배포 준비 중

## Why I Built This

알고리즘 문제를 풀다 보면 정답 코드보다 중요한 정보가 따로 남습니다.

- 어떤 반례에서 틀렸는지
- 왜 그 접근이 실패했는지
- 어떤 조건을 놓쳤는지
- 다시 풀어야 하는 문제인지
- 같은 문제를 다른 방식으로 풀 수 있는지

AlgoLog는 이런 정보를 단순한 게시글 본문에 섞어두지 않고, 도메인으로 분리해 관리하는 학습 기록 서비스를 지향합니다.

## Core Idea

| Domain | Role |
| --- | --- |
| `User` | 서비스를 사용하는 회원과 인증 정보 |
| `Problem` | 플랫폼, 문제 번호, 제목, 난이도 같은 문제 메타데이터 |
| `SolutionRecord` | 특정 사용자가 특정 문제에 대해 작성한 풀이 기록 |
| `CounterExample` | 풀이 과정에서 실패한 입력, 오답 원인, 수정 메모 |

핵심은 `Post`가 아니라 `SolutionRecord`를 중심 도메인으로 둔 것입니다. 문제 자체의 정보와 사용자의 풀이 기록을 분리하고, 반례를 별도 엔티티로 관리해 하나의 풀이 기록에 여러 실패 케이스를 연결할 수 있게 설계했습니다.

## Features

### MVP Scope

- 회원가입 / 로그인
- JWT 기반 인증
- 문제 등록, 조회, 검색
- 풀이 기록 작성, 조회, 수정, 삭제
- 반례 작성, 조회
- 내 풀이 기록 필터 조회
- 공개 풀이 목록 조회
- 특정 문제의 공개 풀이 조회
- 비공개 풀이 접근 제한
- 작성자 기반 수정 / 삭제 권한 처리

### Implemented

- Spring Boot Gradle 프로젝트 세팅
- H2 기반 local database 설정
- JPA Auditing 기반 `createdAt`, `updatedAt` 공통 처리
- 핵심 도메인 엔티티 구현
  - `User`
  - `Problem`
  - `SolutionRecord`
  - `CounterExample`
- Enum 설계
  - `SolvingStatus`
  - `Visibility`
- DB 제약 조건과 인덱스 설정
  - user email unique
  - problem platform + problem number unique
  - solution record author/problem/visibility index
  - counter example solution record index
- 전역 예외 처리 구조 구현
  - `ErrorCode`
  - `BusinessException`
  - `ErrorResponse`
  - `GlobalExceptionHandler`
  - Bean Validation 실패 응답 처리
- 인증 API 구현
  - 회원가입
  - 로그인
  - BCrypt 비밀번호 검증
  - JWT Access Token 발급
  - JWT 인증 필터
  - Security 인증 / 인가 실패 응답
- Problem API 구현
  - 문제 등록
  - 문제 단건 조회
  - 문제 목록 검색
  - 플랫폼, 난이도, 키워드 필터
  - 중복 문제 등록 방지
- SolutionRecord API 구현
  - 풀이 기록 작성
  - 내 풀이 기록 목록 조회
  - 풀이 기록 상세 조회
  - 풀이 기록 수정
  - 풀이 기록 삭제
  - 작성자 기준 기본 접근 제한
  - 공개 풀이 비로그인 / 타 사용자 조회 허용
  - 비공개 풀이 작성자 전용 조회
- CounterExample API 구현
  - 반례 작성
  - 특정 풀이 기록의 반례 목록 조회
  - 풀이 기록 작성자 기반 반례 작성 권한 처리
  - 풀이 기록 공개 / 비공개 기준 반례 조회 권한 처리
- 공개 풀이 탐색 API 구현
  - 공개 풀이 목록 조회
  - 특정 문제의 공개 풀이 조회
  - 플랫폼, 난이도, 해결 상태, 복습 필요 여부 필터
- Swagger / OpenAPI 문서화
  - Swagger UI 제공
  - JWT Bearer 인증 입력 지원
  - Auth, Problem, SolutionRecord, CounterExample, Public API 그룹 제공

- 운영 준비
  - MySQL 프로필과 Flyway migration
  - Docker 이미지(멀티 스테이지)와 Docker Compose 실행
  - 상태 확인 주소 `/healthz`
  - 동시 요청에서의 중복 가입 · 중복 문제 등록을 `409` 로 응답
  - 잘못된 요청(깨진 JSON, 없는 주소, 지원하지 않는 메서드)을 `4xx` 공통 오류 형식으로 응답

- 부하 시험과 조회 성능
  - 풀이 10만 건, 동시 사용자 20명(k6)으로 목록 API 측정
  - N+1 제거(SQL 22개 → 2개), 정렬용 · 개수용 색인, 값이 있는 조건만 넣는 동적 쿼리
  - 공개 풀이 최신순 p95 33.9초 → 999 ms, 실패율 37.5% → 0% ([Performance](docs/performance.md))

- 조회 캐시
  - 공개 목록의 총 건수만 Redis 에 10초 동안 보관 (목록 내용은 요청마다 DB 에서 읽음)
  - 공개 풀이 최신순 처리량 51.7 → 495건/초, p95 617 → 73 ms (캐시 켬 · 끔을 번갈아 세 번 잰 중앙값)
  - Redis 가 멈춰도 DB 에서 세어 응답

- 문제 통계와 이벤트 처리
  - 문제별 풀이 통계 API (`GET /api/problems/{problemId}/stats`): 전체 · 해결 · 다시 풀기 · 미해결 · 복습 필요
  - 풀이가 바뀌면 같은 트랜잭션으로 이벤트를 DB 에 적고, 릴레이가 Kafka 로 보내고, 소비자가 통계에 더함
  - 같은 메시지가 다시 와도 한 번만 반영: 토픽의 메시지 129,569건을 모두 다시 보내도 통계 그대로
  - Kafka 를 멈춰도 풀이 등록은 201, 다시 켜면 7.0초 뒤 통계 반영. 통계 줄이 8초 잠겼을 때 등록 6.97초 → 7 ms
  - 코어 하나에서 등록 처리량은 6~12% 줄어듦 (676 → 636건/초, [Performance](docs/performance.md#문제-통계-분리-kafka))

- 관측과 장애 대응
  - 응답 시간, 5xx, DB 연결 수와 대기 수, 밀린 이벤트 수를 Prometheus 로 모으고 Grafana 대시보드와 경보 규칙 5개로 봄 ([Observability](docs/observability.md))
  - 지표는 서버 밖으로 열지 않는 관리 포트에서만 내보냄
  - 일부러 낸 장애: 공개 목록 깊은 쪽 요청이 몰려 평소 요청의 24~29% 가 실패. DB 연결 대기 경보가 25초 뒤 켜졌고, 지표와 MySQL 실행 목록으로 원인 쿼리를 찾음 ([Incident Report](docs/incident-report.md))
  - 깊은 쪽은 번호만 먼저 찾도록 고쳐 쿼리 한 건 0.93초 → 0.02초. 같은 장애에서 실패 505~625건 → 0건, p95 8.8~9.4초 → 631~648 ms

### Next

- Azure VM 배포 (스크립트와 절차는 준비됨: [Deploy](docs/deploy.md))
- 깊은 쪽을 마지막 기록 기준으로 넘기기, 요청 수 제한

## Architecture

![AlgoLog 구조](docs/images/architecture-plan.svg)

3D 로 돌려 보는 구조도: [docs/architecture/index.html](docs/architecture/index.html) (내려받아 브라우저로 엽니다. 단계 슬라이더, 요소별 잰 숫자, 요청 따라가기)

### ERD

```mermaid
erDiagram
    USERS ||--o{ SOLUTION_RECORDS : writes
    PROBLEMS ||--o{ SOLUTION_RECORDS : has
    SOLUTION_RECORDS ||--o{ COUNTER_EXAMPLES : contains
    PROBLEMS ||--o| PROBLEM_STATS : summarizes

    USERS {
        bigint id PK
        varchar email UK
        varchar password
        varchar nickname
        datetime created_at
        datetime updated_at
    }

    PROBLEMS {
        bigint id PK
        varchar platform
        varchar problem_number
        varchar title
        varchar difficulty
        datetime created_at
        datetime updated_at
    }

    SOLUTION_RECORDS {
        bigint id PK
        bigint author_id FK
        bigint problem_id FK
        varchar title
        text solution_memo
        text mistake_note
        varchar solving_status
        boolean review_needed
        varchar visibility
        datetime created_at
        datetime updated_at
    }

    PROBLEM_STATS {
        bigint problem_id PK
        bigint total_count
        bigint solved_count
        bigint need_retry_count
        bigint not_solved_count
        bigint review_needed_count
    }

    COUNTER_EXAMPLES {
        bigint id PK
        bigint solution_record_id FK
        text input_example
        text expected_behavior
        text wrong_reason
        text fix_memo
        datetime created_at
        datetime updated_at
    }
```

## Technical Decisions

### Problem and SolutionRecord are separated

같은 문제에 대해 여러 사용자가 풀이 기록을 작성할 수 있으므로, 문제 메타데이터는 `Problem`에 저장하고 사용자의 풀이 기록은 `SolutionRecord`로 분리했습니다.

### CounterExample is an entity

반례는 단순 문자열 필드보다 별도 엔티티가 적합하다고 판단했습니다. 하나의 풀이 기록에 여러 반례가 연결될 수 있고, 실패 입력, 기대 동작, 오답 원인, 수정 메모를 따로 관리할 수 있기 때문입니다.

### Relationships are kept one-way first

초기 구현에서는 양방향 연관관계를 최소화했습니다. 순환 참조와 불필요한 객체 그래프 로딩을 피하고, API 응답은 Entity가 아니라 DTO로 분리할 계획입니다.

### Error responses are centralized

기능별 API 구현 전에 `ErrorCode`, `BusinessException`, `GlobalExceptionHandler`를 먼저 구성했습니다. 이후 인증, 문제, 풀이 기록 API에서 같은 형식의 실패 응답을 반환하도록 하기 위함입니다.

## Tech Stack

| Category | Stack |
| --- | --- |
| Language | `Java 17` |
| Framework | `Spring Boot`, `Spring Web MVC` |
| Persistence | `Spring Data JPA`, `H2`, `MySQL` |
| Cache | `Redis`, `Spring Cache` |
| Messaging | `Kafka`, `Spring Kafka` |
| Security | `Spring Security`, `JWT` |
| Validation | `Bean Validation` |
| Build | `Gradle` |
| Tools | `Lombok`, `Git`, `GitHub` |

## Documents

- [Project Spec](docs/project-spec.md)
- [API Spec](docs/api-spec.md)
- [ERD](docs/erd.md)
- [Development Log](docs/development-log.md)
- [Troubleshooting](docs/troubleshooting.md)
- [Performance](docs/performance.md)
- [Observability](docs/observability.md)
- [Incident Report](docs/incident-report.md)
- [Deploy](docs/deploy.md)

## Run Locally

Requirements:

- Java 17
- Git

Default profile is `local`, which uses in-memory H2.

```bash
./gradlew bootRun
```

Windows PowerShell:

```powershell
.\gradlew.bat bootRun
```

Run tests:

```bash
./gradlew test
```

Run API smoke test after starting the server:

```bash
./scripts/smoke-test.sh
```

Use another server URL:

```bash
BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
```

H2 Console:

- URL: `http://localhost:8080/h2-console`
- JDBC URL: `jdbc:h2:mem:algolog`
- User Name: `sa`
- Password: empty

## Run With MySQL

Use the `mysql` profile when you want to run AlgoLog against MySQL.

Start MySQL, Redis and Kafka:

```bash
docker compose up -d mysql redis kafka
```

Redis 는 공개 목록의 총 건수 캐시에만 씁니다. Redis 가 없어도 애플리케이션은 동작하고, 총 건수를 매번 DB 에서 셉니다.

Kafka 는 풀이 기록이 바뀐 뒤 문제 통계를 따로 반영하는 데 씁니다. Kafka 가 멈춰도 풀이 등록은 되고, 보내지 못한 이벤트는 DB 에 남았다가 Kafka 가 돌아오면 반영됩니다. Kafka 없이 실행하려면 `STATS_MODE=sync` 를 줍니다 (풀이 저장과 같은 트랜잭션에서 통계를 더함).

Run the application with the MySQL profile:

```bash
SPRING_PROFILES_ACTIVE=mysql \
MYSQL_URL='jdbc:mysql://localhost:3306/algolog?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Seoul&characterEncoding=UTF-8' \
MYSQL_USERNAME=algolog \
MYSQL_PASSWORD=algolog \
JWT_SECRET='change-this-to-a-long-random-secret' \
./gradlew bootRun
```

Run the smoke test against the MySQL-backed application:

```bash
BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
```

Stop MySQL:

```bash
docker compose down
```

Remove the local MySQL data volume:

```bash
docker compose down -v
```

## Run With Docker

애플리케이션, MySQL, Redis, Kafka 를 컨테이너로 함께 실행합니다. Java 설치 없이 Docker 만 있으면 됩니다.

```bash
cp .env.example .env   # JWT_SECRET 에 32바이트 이상 임의 값을 넣습니다
docker compose --profile app up -d --build
curl http://localhost:8080/healthz
BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
```

`JWT_SECRET` 이 비어 있거나 32바이트보다 짧으면 애플리케이션이 기동 단계에서 멈춥니다.

![Docker 이미지 빌드와 Compose 실행 구성](docs/images/docker-run.svg)

Prometheus 와 Grafana 까지 함께 실행하려면 `obs` 프로필을 더합니다. 대시보드는 http://localhost:3000 (로그인 없이 보기), Prometheus 는 http://localhost:9090 입니다.

```bash
docker compose --profile app --profile obs up -d --build
```

Stop:

```bash
docker compose --profile app --profile obs down
```

MySQL profile environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `MYSQL_URL` | `jdbc:mysql://localhost:3306/algolog?...` | MySQL JDBC URL |
| `MYSQL_USERNAME` | `algolog` | MySQL user |
| `MYSQL_PASSWORD` | `algolog` | MySQL password |
| `JWT_SECRET` | required | JWT signing secret |
| `REDIS_HOST` | `localhost` | Redis host for the count cache |
| `CACHE_TTL` | `10s` | How long a cached total count is kept |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka address for problem statistics events |
| `STATS_MODE` | `kafka` | `kafka`: update problem statistics through Kafka, `sync`: update them inside the record transaction |
| `MANAGEMENT_PORT` | `8081` | Port for `/actuator/prometheus`. Not published outside the container |
| `JWT_ACCESS_TOKEN_EXPIRATION_MILLIS` | `3600000` | Access token lifetime |
| `JPA_DDL_AUTO` | `validate` | Hibernate schema validation mode |

Database schema is managed by Flyway migrations:

- Local H2: `src/main/resources/db/migration/h2`
- MySQL: `src/main/resources/db/migration/mysql`

OpenAPI:

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Grouped docs: `auth`, `problem`, `solution-record`, `counter-example`, `public`

## API Quick Start

1. 회원가입

```bash
curl -X POST http://localhost:8080/api/auth/signup \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"password1234","nickname":"algo_user"}'
```

2. 로그인 후 `accessToken` 확인

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"password1234"}'
```

3. 인증이 필요한 API는 `Authorization` 헤더 사용

```bash
curl -X POST http://localhost:8080/api/problems \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer {accessToken}" \
  -d '{"platform":"BOJ","problemNumber":"1000","title":"A+B","difficulty":"Bronze V"}'
```
