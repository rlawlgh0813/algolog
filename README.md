# AlgoLog

[![CI](https://github.com/rlawlgh0813/algolog/actions/workflows/ci.yml/badge.svg)](https://github.com/rlawlgh0813/algolog/actions/workflows/ci.yml)

알고리즘 문제 풀이를 문제 · 풀이 기록 · 반례로 나눠 저장하는 Spring Boot API 서버입니다.

기능을 만든 뒤 풀이 10만 건을 넣고 부하를 걸어 느린 곳을 찾았고, 색인 · 캐시(Redis) · 이벤트 처리(Kafka) · 지표 수집(Prometheus, Grafana)을 하나씩 붙이면서 붙이기 전과 뒤를 쟀습니다. 아래 숫자는 모두 직접 잰 값입니다.

| 항목 | 내용 |
| --- | --- |
| API | 15개, 통합 시험 53개 (GitHub Actions) |
| 실행 | Docker Compose 한 줄 ([Run With Docker](#run-with-docker)) |
| 측정 환경 | 노트북의 Docker Compose. 앱과 MySQL 을 각각 CPU 코어 하나 · 메모리 1 GB 에 묶음 |
| 배포 | Azure VM 용 스크립트와 절차까지 준비 ([Deploy](docs/deploy.md)). 서버 크기(코어 하나 · 메모리 2 GiB)로 묶은 상자에서 첫 부팅 5분 49초 · 6분 8초. 서버에는 아직 올리지 않음 |

## Results

| 단계 | 문제 | 한 일 | 전 → 후 |
| --- | --- | --- | --- |
| [배포 준비](docs/deploy.md) | 같은 이메일로 동시에 가입하면 500 | DB 유일 제약 위반을 409 로 응답, Docker 이미지 · Compose · Flyway | 동시 가입 10건 중 500 9건 → 409 9건 |
| [부하 시험 · 색인](docs/performance.md#결과) | 풀이 10만 건에서 공개 목록이 30초를 넘김 | N+1 제거(SQL 22개 → 2개), 정렬용 · 개수용 색인 | p95 33.9초 → 999 ms, 실패 37.5% → 0% |
| [캐시](docs/performance.md#총-건수-캐시-redis) | 목록 요청마다 공개 풀이 7만 건을 셈 | 총 건수만 Redis 에 10초 보관 | 처리량 51.7 → 495건/초, p95 617 → 73 ms |
| [이벤트 처리](docs/performance.md#문제-통계-분리-kafka) | 통계 줄이 잠기면 풀이 등록도 기다림 | 통계 반영을 Kafka 로 분리 (아웃박스, 같은 이벤트는 한 번만) | 통계 줄이 8초 잠긴 동안 등록 6.97초 → 7 ms. 메시지 129,569건을 다시 보내도 통계 그대로 |
| [관측 · 장애 대응](docs/incident-report.md) | 깊은 쪽 요청이 몰리면 모든 API 가 느려짐 | 지표와 경보로 원인 쿼리를 찾아, 번호만 먼저 읽게 고침 | 같은 장애에서 실패 505~625건 → 0건, p95 8.8~9.4초 → 631~648 ms |

<details>
<summary>단계별 그림</summary>

부하 시험 · 색인

![부하 시험 전후](docs/images/loadtest-before-after.svg)

![목록 조회 쿼리 전후](docs/images/list-query-before-after.svg)

캐시

![총 건수 캐시 흐름](docs/images/count-cache-flow.svg)

![총 건수 캐시 전후](docs/images/count-cache-before-after.svg)

이벤트 처리

![문제 통계 흐름](docs/images/stats-flow.svg)

![문제 통계 분리 전후](docs/images/stats-before-after.svg)

관측 · 장애 대응

![관측 구조](docs/images/observability-flow.svg)

![장애 시간표](docs/images/incident-timeline.svg)

![지표로 좁힌 순서](docs/images/incident-diagnosis.svg)

</details>

## Demo

![장애 실험 중의 Grafana 대시보드, 고치기 전과 고친 뒤](docs/images/incident-demo.gif)

평소 요청(1초에 40건) 중에 깊은 쪽 요청 20개가 60초 동안 끼어드는 같은 실험을, 고치기 전 코드와 고친 뒤 코드로 한 번씩 돌리며 Grafana 화면을 그대로 받았습니다. 한 편 4분 40초를 8초로 줄였습니다.

| 이 녹화에서 잰 값 | 고치기 전 | 고친 뒤 |
| --- | --- | --- |
| 장애 60초 동안 평소 요청 성공률 | 75.6% | 100% |
| 장애 60초 동안 평소 요청 p95 | 9.2초 | 682 ms |
| 켜진 경보 | DB 연결 대기, 응답 느림 | DB 연결 대기 |

화면의 p95 가 24초로 보이는 것은 10초를 넘긴 응답이 "10초~30초" 구간 하나에 들어가기 때문입니다. 요청을 보낸 쪽은 10초에 포기했습니다. 세 번씩 잰 값과 원인을 찾은 과정은 [Incident Report](docs/incident-report.md) 에 있습니다.

## Architecture

![AlgoLog 구조](docs/images/architecture-plan.svg)

파란 선은 요청, 초록 선은 이벤트, 회색 점선은 지표 수집입니다.

3D 로 돌려 보는 구조도: [docs/architecture/index.html](docs/architecture/index.html) (내려받아 브라우저로 엽니다. 단계 슬라이더, 요소별 잰 숫자, 요청 따라가기)

## Domain

풀이 기록을 게시글 본문 하나에 섞지 않고, 문제 정보 · 풀이 기록 · 반례를 따로 저장합니다. 그래야 어떤 반례에서 틀렸는지, 다시 풀어야 하는 문제인지를 조건으로 다시 찾을 수 있습니다.

| Domain | Role |
| --- | --- |
| `User` | 회원과 인증 정보 |
| `Problem` | 플랫폼, 문제 번호, 제목, 난이도 |
| `SolutionRecord` | 한 사용자가 한 문제에 남긴 풀이 기록 (해결 상태, 복습 필요 여부, 공개 여부) |
| `CounterExample` | 풀이에서 실패한 입력, 오답 원인, 수정 메모 |
| `ProblemStats` | 문제별 풀이 수 (전체 · 해결 · 다시 풀기 · 미해결 · 복습 필요) |

<details>
<summary>ERD</summary>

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

이벤트 처리에 쓰는 `outbox_events`, `processed_events` 는 [ERD](docs/erd.md) 문서에 있습니다.

</details>

## API

| 영역 | 메서드 · 주소 | 로그인 | 설명 |
| --- | --- | --- | --- |
| Auth | `POST /api/auth/signup` | | 회원가입 |
| | `POST /api/auth/login` | | 로그인, JWT 발급 |
| Problem | `POST /api/problems` | 필요 | 문제 등록 (플랫폼과 번호가 같으면 409) |
| | `GET /api/problems` | | 목록, 플랫폼 · 난이도 · 키워드 검색 |
| | `GET /api/problems/{problemId}` | | 단건 조회 |
| | `GET /api/problems/{problemId}/stats` | | 문제별 풀이 통계 |
| SolutionRecord | `POST /api/solution-records` | 필요 | 풀이 기록 작성 |
| | `GET /api/me/solution-records` | 필요 | 내 풀이 목록, 조건 검색 |
| | `GET /api/solution-records/{id}` | 비공개는 작성자 | 상세 조회 |
| | `PATCH /api/solution-records/{id}` | 작성자 | 수정 |
| | `DELETE /api/solution-records/{id}` | 작성자 | 삭제 (반례도 함께) |
| CounterExample | `POST /api/solution-records/{id}/counter-examples` | 작성자 | 반례 작성 |
| | `GET /api/solution-records/{id}/counter-examples` | 비공개는 작성자 | 반례 목록 |
| Public | `GET /api/public/solution-records` | | 공개 풀이 목록, 조건 검색 |
| | `GET /api/problems/{problemId}/public-solution-records` | | 문제별 공개 풀이 |

요청 · 응답 형식은 [API Spec](docs/api-spec.md) 과 Swagger UI(`/swagger-ui/index.html`)에 있습니다. 실패 응답은 모두 같은 형식(`ErrorCode`, `GlobalExceptionHandler`)입니다.

## Technical Decisions

| 정한 것 | 이유 | 치른 값 |
| --- | --- | --- |
| 문제와 풀이 기록을 나누고, 반례를 따로 저장 | 한 문제에 여러 사용자의 풀이가 달리고, 한 풀이에 반례가 여러 개 달린다 | 조회할 때 표를 합쳐 읽는다 |
| 캐시에는 공개 목록의 총 건수만 | 목록 쿼리는 0.2 ms 라 둘 이유가 없고, 새 풀이는 등록 즉시 보여야 한다 | 총 건수가 실제보다 최대 10초 늦다 |
| 캐시 값은 쓸 때 지우지 않고 10초 뒤 저절로 | 검색 조건 조합마다 키가 달라 쓸 때마다 모두 찾아 지우기 어렵다 | 위와 같다 |
| 이벤트를 풀이와 같은 트랜잭션으로 DB 에 적고 릴레이가 Kafka 로 보냄 | 풀이만 저장되고 이벤트가 빠지는 일이 없다. Kafka 가 멈춰도 등록은 된다 | 등록 처리량 6~12% 감소 (676 → 636건/초), 통계는 0.1~0.2초 늦다 |
| 받는 쪽에서 이벤트 번호를 적어 두고 한 번만 반영 | 보내는 쪽과 받는 쪽 모두 같은 메시지를 두 번 다룰 수 있다 | 처리한 번호가 지워지지 않고 쌓인다 |
| 지표는 서비스 포트가 아닌 관리 포트에서만 | 서비스 포트에 두면 누구나 읽는다. 요청 스레드가 모두 찬 동안에도 수집이 끊기지 않았다 | 서버의 대시보드는 SSH 터널로 본다 |
| 깊은 쪽 조회는 둘째 쪽부터만 번호를 먼저 찾음 | 첫 쪽은 건너뛸 줄이 없어서, 나누면 처리량이 13% 줄었다 | 목록을 읽는 길이 둘이다 |

값과 측정 방법은 [Performance](docs/performance.md), [Observability](docs/observability.md) 에 있습니다.

## Limits

- 서버에 올려 운영한 기록은 아직 없습니다. 측정은 모두 노트북 한 대에서 했습니다.
- 앱이 한 대라는 전제입니다. 이벤트 릴레이를 여러 대에서 돌리는 경우는 다루지 않았습니다.
- 깊은 쪽 요청이 몰리는 동안에는 고친 뒤에도 다른 요청의 p95 가 13 ms 에서 640 ms 로 늡니다. 마지막으로 본 기록을 기준으로 넘기는 방식과 요청 수 제한은 넣지 않았습니다.
- CPU 가 꽉 찬 동안에는 통계 반영이 밀립니다 (30초에 7천~9천 건).
- 경보 규칙은 있지만 알림을 보내는 곳은 없습니다.

## Tech Stack

| Category | Stack |
| --- | --- |
| Language | `Java 17` |
| Framework | `Spring Boot`, `Spring Web MVC` |
| Persistence | `Spring Data JPA`, `MySQL`, `H2`, `Flyway` |
| Cache | `Redis`, `Spring Cache` |
| Messaging | `Kafka`, `Spring Kafka` |
| Security | `Spring Security`, `JWT` |
| Observability | `Micrometer`, `Prometheus`, `Grafana` |
| Test | `JUnit`, `MockMvc`, `k6` |
| Build · Run | `Gradle`, `Docker Compose`, `GitHub Actions` |

## Documents

| 문서 | 내용 |
| --- | --- |
| [Performance](docs/performance.md) | 부하 시험 조건과 결과, 색인 · 캐시 · 이벤트 처리 · 깊은 쪽 조회의 전후 |
| [Incident Report](docs/incident-report.md) | 일부러 낸 장애 한 건의 시간표, 원인, 조치, 조치 뒤 확인 |
| [Observability](docs/observability.md) | 모으는 지표, 경보 규칙, 대시보드 |
| [Troubleshooting](docs/troubleshooting.md) | 구현하고 재면서 만난 문제와 고친 방법 |
| [Deploy](docs/deploy.md) | Azure VM 에 올리는 절차 |
| [API Spec](docs/api-spec.md) · [ERD](docs/erd.md) · [Project Spec](docs/project-spec.md) | 요청 · 응답 형식, 표 구조, 요구 사항 |
| [Development Log](docs/development-log.md) | 작업 순서와 커밋 |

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

## Run Locally

Requirements:

- Java 17
- Git

Default profile is `local`, which uses in-memory H2. Redis 와 Kafka 없이 실행됩니다.

```bash
./gradlew bootRun
```

Run tests:

```bash
./gradlew test
```

Run API smoke test after starting the server:

```bash
./scripts/smoke-test.sh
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

Stop MySQL, Redis and Kafka:

```bash
docker compose down
```

Remove the local data volumes:

```bash
docker compose down -v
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
