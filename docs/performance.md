# Performance

풀이 기록 10만 건을 넣고 목록 조회 API 에 부하를 걸어 잰 기록이다. 숫자는 모두 직접 잰 값이고, 결과 원본은 `loadtest/results/` 에 있다.

## 조건

| 항목 | 값 |
| --- | --- |
| 데이터 | 사용자 1,001명 · 문제 2,000개 · 풀이 100,000건 (공개 70,205건, 한 사용자에게 5,000건) |
| 테이블 크기 | `solution_records` 본문 353 MB (InnoDB 버퍼 풀 기본값 128 MB 보다 큼) |
| 서버 | Docker Compose, 앱과 MySQL 8.4 에 각각 CPU 1개 · 메모리 1 GB |
| 부하 | k6, 동시 사용자 20명, 장면마다 30초, 장면은 차례로 실행 |
| 기준 커밋 | 고치기 전 `637b4eb` |

## 결과

![부하 시험 전후](images/loadtest-before-after.svg)

| 장면 | p95 전 | p95 후 | 처리량 전 | 처리량 후 | 실패율 전 → 후 |
| --- | --- | --- | --- | --- | --- |
| 공개 풀이 최신순 | 33.9초 | 999 ms | 0.5건/초 | 28.1건/초 | 37.5% → 0% |
| 공개 풀이 조건 검색 | 30.1초 | 898 ms | 0.3건/초 | 32.3건/초 | 90% → 0% |
| 문제별 공개 풀이 | 755 ms | 397 ms | 32.1건/초 | 86.4건/초 | 0% → 0% |
| 내 풀이 목록 | 2.7초 | 396 ms | 10.1건/초 | 90.3건/초 | 0% → 0% |
| 공개 풀이 3,000번째 쪽 | 30.1초 | 20.7초 | 0.3건/초 | 0.3건/초 | 100% → 0% |

동시 접속 없이 한 건씩 보냈을 때는 공개 풀이 최신순이 1.2~1.4초에서 0.01~0.03초로 줄었다.

## 고친 것

![목록 요청 한 건의 SQL](images/list-query-before-after.svg)

### 1. 기록마다 문제를 따로 읽던 것 (N+1)

목록 응답에 문제 정보가 들어가는데 `SolutionRecord.problem` 이 지연 로딩이라, 20건을 응답하면서 문제 조회 SQL 을 20번 더 보냈다. 요청 한 건의 SQL 이 22개였다.

`@EntityGraph(attributePaths = "problem")` 으로 목록 쿼리가 문제를 함께 읽게 했다. SQL 은 2개(목록 1, 개수 1)가 됐다. `SolutionRecordListQueryTest` 가 SQL 개수를 확인한다.

### 2. 정렬 때문에 공개 7만 줄을 모두 읽던 것

`visibility` 한 칸짜리 색인만 있어서, 최신순 20건을 뽑으려고 공개 풀이 7만 줄을 전부 읽어 정렬했다(실행 계획 `Using filesort`).

`(visibility, created_at)`, `(author_id, created_at)` 처럼 조건 칸 뒤에 정렬 칸을 붙인 색인을 만들었다. 색인을 뒤에서부터 20줄만 읽는다(`Backward index scan`, 0.2 ms).

### 3. 값이 없는 조건이 색인만 읽기를 막던 것

개수 쿼리는 `(visibility, created_at)` 색인만 읽으면 끝날 수 있는데, 실제로는 본문 7만 줄을 읽고 있었다. 원인은 선택 조건을 쓰는 방식이었다.

```sql
-- 값이 없어도 solving_status 칸을 읽는 쿼리로 잡힌다
where sr.visibility = 'PUBLIC' and (null is null or sr.solving_status = null)
```

같은 데이터에서 문장 모양만 바꿔 잰 결과다.

| 개수 쿼리 모양 | 읽는 방식 | 시간 |
| --- | --- | --- |
| 풀이 쪽 값 없는 조건 포함 (고치기 전) | 색인 → 본문 7만 줄 | 644 ms |
| 조인을 빼도 풀이 쪽 값 없는 조건이 있으면 | 색인 → 본문 7만 줄 | 578 ms |
| 풀이 쪽 값 없는 조건만 뺌 | 색인만 | 44 ms |
| 값 없는 조건을 모두 뺌 | 색인만 | 28 ms |
| 조인까지 뺌 | 색인만 | 20 ms |

JPQL 고정 문장을 `Specification` 으로 바꿔 값이 있는 조건만 SQL 에 넣었다(`SolutionRecordSpecs`). 개수 쿼리는 644 ms 에서 15~18 ms 가 됐다.

조건이 붙은 개수 쿼리는 거르는 칸을 담은 색인 두 개로 해결했다.

| 조건 | 전 | 후 | 쓰는 색인 |
| --- | --- | --- | --- |
| 해결 상태 | 502 ms | 16 ms | `(visibility, solving_status, review_needed, problem_id)` |
| 플랫폼 + 해결 상태 | 1,572 ms | 31 ms | `(problem_id, visibility, created_at, solving_status, review_needed)` |

## 치른 값

색인이 한 칸짜리 3개에서 여러 칸짜리 4개가 되면서, 10만 건을 한 번에 넣는 시간이 16.6초에서 24.1초로 늘었다. 색인 네 개의 크기는 3.5~8.5 MB, 합쳐 24 MB 다(본문 353 MB).

## 남은 것

| 문제 | 잰 값 | 다음 조치 |
| --- | --- | --- |
| 공개 목록의 개수 쿼리 | 부하 중 MySQL CPU 100%, 앱 20~40%. 요청마다 공개 7만 건을 센다 | 총 건수를 Redis 에 캐시 |
| 문제별 · 내 목록 | 부하 중 앱 CPU 100%, MySQL 55~69% | 응답 캐시, 응답에 필요한 칸만 조회 |
| 깊은 쪽 (3,000번째) | 한 건 0.9초, 20명 동시 20.7초. 앞의 6만 줄을 읽고 버린다 | 번호 대신 마지막 기록 기준으로 넘기는 방식 |

## 다시 재는 방법

```bash
cp .env.example .env   # JWT_SECRET 을 32바이트 이상으로 채운다
docker compose -f docker-compose.yml -f loadtest/docker-compose.limits.yml --profile app up -d --build
loadtest/seed.sh
loadtest/run.sh after
python3 loadtest/chart.py loadtest/results/1-before.json loadtest/results/after.json docs/images/loadtest-before-after.svg
```

요청 한 건이 보내는 SQL 은 `loadtest/sql-per-request.sh '/api/public/solution-records?page=0&size=20'` 로 볼 수 있다.
