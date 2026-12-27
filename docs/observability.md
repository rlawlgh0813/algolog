# Observability

앱이 재는 지표를 Prometheus 가 모으고 Grafana 가 그린다. 무엇을 보는지, 평소 값이 얼마인지, 어느 선을 넘으면 경보가 켜지는지를 적는다. 이 지표로 장애 하나를 찾은 기록은 [Incident Report](incident-report.md) 에 있다.

![지표가 모이는 경로](images/observability-flow.svg)

## 보는 것

평소 값은 요청을 1초에 40건 흘리면서 잰 것이다(앱과 MySQL 에 각각 CPU 1개).

| 보는 것 | 지표 | 평소 값 |
| --- | --- | --- |
| 주소별 요청 수 | `http_server_requests_seconds_count` | 넣은 그대로 1초에 40건 |
| 주소별 응답 시간 p95 | `http_server_requests_seconds_bucket` | 13~18 ms (보낸 쪽에서 잰 값) |
| 5xx 응답 비율 | 위 지표의 `status` | 0 |
| DB 연결: 쓰는 중 / 최대 | `hikaricp_connections_active` · `_max` | 0~3 / 10 |
| DB 연결을 기다리는 요청 | `hikaricp_connections_pending` | 0 |
| 연결 한 번을 쥔 시간 | `hikaricp_connections_usage_seconds` | 평균 5.7 ms |
| 연결을 얻으려 기다린 시간 | `hikaricp_connections_acquire_seconds` | 0 |
| 아직 Kafka 로 못 보낸 이벤트 | `algolog_outbox_pending` (직접 더한 지표) | 0~2건 |
| 소비자가 아직 안 읽은 메시지 | `kafka_consumer_fetch_manager_records_lag` | 0 |
| 앱 CPU · 힙 | `process_cpu_usage` · `jvm_memory_used_bytes` | CPU 25% |

## 경보

| 경보 | 조건 | 기준을 이렇게 잡은 이유 | 실험에서 |
| --- | --- | --- | --- |
| 앱 응답 없음 | 지표를 15초 동안 읽지 못함 | 수집이 5초마다라 세 번 연속 실패 | 앱을 멈추고 22초 뒤 켜짐 |
| 응답 느림 | 전체 p95 가 1초를 넘어 30초 지속 | 평소 p95 의 50배가 넘는 값. 잠깐 튀는 것은 거른다 | 장애 45~50초 뒤 켜짐 |
| 서버 오류 | 5xx 가 전체의 1% 를 넘어 30초 지속 | 평소 0 | 장애 중에도 켜지지 않음 |
| DB 연결 대기 | 기다리는 요청이 1개 이상으로 15초 지속 | 평소 0. 한 개라도 계속 줄을 서면 풀이 모자란 것 | 장애 25초 뒤 켜짐 |
| 통계 밀림 | 못 보낸 이벤트나 안 읽은 메시지가 1,000건을 넘어 30초 지속 | 평소 0~2건. 등록이 몰리면 6,555~9,176건까지 밀렸다가 부하가 끝나고 10초 안에 따라잡았다. 1,000건 넘게 30초 이상이면 따라잡지 못하는 것으로 본다 | 장애 중 최대 78건이라 켜지지 않음. 켜지는 것은 아직 확인하지 않음 |

규칙은 [monitoring/alerts.yml](../monitoring/alerts.yml) 에 있다. 켜진 경보는 Prometheus 의 Alerts 화면과 대시보드의 경보 칸에 보인다. 알림을 보내는 곳은 두지 않았다.

앱이 막 뜬 직후 10~15초는 평소 요청도 느리다(DB 연결 10개가 모두 쓰이고 p95 3.8초). 이때 부하가 걸려 있으면 응답 느림 경보가 켜질 수 있다.

## 대시보드

![대시보드](images/grafana-incident-before.png)

장애 실험 한 번(4분 30초)을 본 화면이다. 위 숫자 다섯 개는 지금 값이다. 첫 화면에 주소별 응답 시간, DB 연결 수, 경보, 주소별 요청 수가 보이고, 그 아래에 연결을 쥔 · 기다린 시간, 5xx, 통계 밀림, 앱 CPU 와 힙이 있다. 경보 칸은 규칙 다섯 개를 한 줄씩 두고 켜져 있던 시간만 빨갛게 칠한다. 대시보드는 [monitoring/grafana/dashboards/algolog.json](../monitoring/grafana/dashboards/algolog.json) 파일에서 읽어 온다.

## 띄우기

```bash
docker compose --profile app --profile obs up -d --build
```

| 화면 | 주소 |
| --- | --- |
| Grafana (로그인 없이 보기만) | http://localhost:3000 |
| Prometheus | http://localhost:9090 |

두 포트 모두 그 컴퓨터 안에서만 열린다. 서버에 올렸을 때는 SSH 터널로 본다.

```bash
ssh -i ~/.ssh/algolog-key.pem -L 3000:localhost:3000 -L 9090:localhost:9090 azureuser@<고정 주소>
```

## 정한 것

| 정한 것 | 값 | 이유 |
| --- | --- | --- |
| 지표를 내보내는 곳 | 관리 포트 8081 (`/actuator/prometheus`) | 서비스 포트에 두면 누구나 읽는다. 관리 포트는 서버 밖으로 열지 않는다 |
| 서비스 포트에 남긴 것 | 상태 확인 `/healthz` 하나 | 배포 스크립트와 컨테이너 상태 검사가 쓴다. 8080 의 `/actuator/*` 는 404 |
| 수집 간격 | 5초 | 실험이 60초 단위다. 기본값 15초로는 장애 구간에 점이 네 개뿐이다 |
| 보관 | 7일 또는 512 MB | 서버 디스크가 30 GiB |
| 응답 시간을 재는 방식 | 구간별 건수 (25 ms ~ 30초, 경계 10개) | 앱이 계산한 백분위수는 주소 여러 개를 합칠 수 없다. 구간별 건수는 Prometheus 가 합쳐서 계산한다 |
| 못 보낸 이벤트 수 | 5초마다 세어 두고 지표는 그 값을 읽음 | 지표를 읽을 때마다 DB 에 물으면, DB 연결이 바닥났을 때 지표 수집까지 멈춘다 |
| 알림 전송 | 없음 | 받을 곳이 아직 없다. 규칙이 맞는지부터 실험으로 확인했다 |
| 대시보드 | 파일로 관리 | 화면에서 고친 것은 남지 않고, 바뀐 이력이 저장소에 남는다 |

## 확인한 것

| 확인 | 결과 |
| --- | --- |
| 서비스 포트의 `/healthz` | 200 `{"status":"UP"}` |
| 서비스 포트의 `/actuator/health` · `/actuator/prometheus` | 404 |
| 컨테이너 밖에서 관리 포트 8081 | 닫힘 (컨테이너 안에서는 지표 724줄) |
| 요청 스레드 200개가 모두 찬 장애 중의 지표 수집 | 세 번 모두 한 번도 실패하지 않음 |
| Redis 를 멈춤 | `/healthz` 200, 목록 조회 200 |

## 메모리

대시보드를 연 상태에서 잰 값이다.

| 컨테이너 | 메모리 |
| --- | --- |
| 앱 | 363~503 MiB |
| MySQL | 566~594 MiB |
| Kafka | 360~381 MiB |
| Redis | 8~15 MiB |
| Prometheus | 77~101 MiB |
| Grafana | 378~412 MiB |

Grafana 를 256 MiB 로 묶었을 때는 한도까지 차 있다가 대시보드를 그리는 중에 다시 시작됐다. 측정용 제한을 512 MiB 로 올렸다. 여섯 개를 합치면 1.7~2.0 GiB 라 메모리 2 GiB 서버에는 Grafana 까지 올릴 수 없다([Deploy](deploy.md#관측-도구)).

## 한계

- 경보가 켜져도 알려 주지 않는다. 화면을 보고 있어야 안다.
- 지표만 있다. 요청 하나를 따라가는 추적과 로그 모으기는 없다.
- MySQL, Redis, Kafka 가 스스로 내는 지표는 모으지 않는다. 장애 때 MySQL CPU 는 `docker stats` 로 봤다.
- 10초를 넘긴 응답은 "10초~30초" 구간 하나에 들어간다. 그래서 장애 중 대시보드의 p95 가 24~26초로 보였다. 보낸 쪽은 10초에 포기했다.
- Azure 서버에서는 아직 띄워 보지 않았다.
