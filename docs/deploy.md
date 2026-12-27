# Deploy

Azure 가상 머신 한 대에 Docker Compose 로 앱, MySQL, Redis, Kafka 를 올리는 절차입니다.

![Azure VM 배포 순서](images/deploy-flow.svg)

## 구성

| 항목 | 값 | 이유 |
| --- | --- | --- |
| 계정 | Azure for Students | 카드 등록 없이 학교 메일로 가입. 크레딧 $100 · 12개월이고 다 쓰면 요금 대신 구독이 멈춤 |
| 리전 | Korea Central | 사용자와 가까운 곳. 학생 구독에서 고를 수 없으면 목록에 있는 가까운 리전 |
| 서버 | Standard_B1ms (vCPU 1 · 메모리 2 GiB) | 대기 상태에서 앱 530 MiB + MySQL 482 MiB + Kafka 393 MiB + Redis 17 MiB = 1.39 GiB 를 써서 1 GiB 서버로는 모자람 (노트북에서 잰 값) |
| 운영체제 | Ubuntu Server 24.04 LTS | Docker 와 Compose 를 apt 저장소에서 바로 설치 |
| 디스크 | Standard SSD 30 GiB (이미지 기본 크기) | 기본으로 골라지는 Premium SSD 보다 한 달 $2.9 쌈 |
| 열린 포트 | 22 (내 IP 만) · 8080 (모두) | MySQL 3306, Redis 6379, Kafka 9092 는 서버 안에서만 열림 |
| 주소 | 고정 공인 IP | 서버를 껐다 켜도 같은 주소 |

## 크레딧이 가는 기간

Azure 공개 가격표(Korea Central, 2026-12-26)로 계산한 값입니다. 한 달은 730시간으로 잡았습니다.

| 서버 크기 | 메모리 | 서버 | 고정 주소 | 디스크 | 한 달 합 | $100 으로 |
| --- | --- | --- | --- | --- | --- | --- |
| B1ms | 2 GiB | $19.0 | $3.65 | $2.40 | 약 $25 | 약 4.0개월 |
| B2s | 4 GiB | $38.0 | $3.65 | $2.40 | 약 $44 | 약 2.3개월 |

B1ms 로 시작합니다. Kafka 까지 올린 대기 상태가 1.39 GiB 라 남는 메모리는 0.6 GiB 쯤이고, 스왑 2 GB 를 둡니다. 관측 도구는 Prometheus 만 올립니다([관측 도구](#관측-도구)). Grafana 까지 올리려면 포털의 Size 에서 B2s 로 바꿉니다.

## CPU 한도

B1ms 는 평소에 vCPU 의 20% 까지만 씁니다. 덜 쓴 만큼 여유분이 쌓이고(1시간에 12분어치, 최대 288분어치), 20% 를 넘는 구간은 쌓인 여유분으로 씁니다. 새 서버는 30분어치를 갖고 시작합니다. Azure 문서는 이 여유분을 CPU credits 라고 부릅니다.

| 확인 | 노트북에서 잰 값 (코어 하나 · 메모리 2 GiB 상자, 2회) | B1ms 의 한도 |
| --- | --- | --- |
| 첫 부팅에 쓴 CPU | 4분 8초 · 4분 18초 | 처음 주는 30분어치 |
| 대기 중 CPU | 12~13% | 평소 20% |

노트북 코어와 Azure vCPU 는 속도가 달라 어림값입니다. 서버에서는 포털의 Metrics → CPU Credits Remaining 으로 남은 여유분을 봅니다. 이 서버는 API 가 응답하는 것을 보여 주는 용도이고, 부하 시험은 노트북에서 합니다([Performance](performance.md)).

## 포털에서 한 번 하는 일

1. [Azure for Students](https://azure.microsoft.com/free/students) 에서 Start free 를 누르고 Microsoft 계정으로 로그인한 뒤 학교 메일로 학생 인증을 합니다. 카드 입력 칸이 나오면 학생용 가입이 아니므로 멈춥니다.
2. 크레딧 알림을 겁니다. 포털 검색창에 Budgets 를 쳐서 Cost Management 의 Budgets 로 들어가 Add 를 누르고, 금액 `30`(한 달 예상 $25 보다 조금 위), 알림 조건 Actual `90`%, 받을 메일을 적습니다. 알림 메일만 보내고 서버를 멈추지는 않습니다.
3. [Azure 포털](https://portal.azure.com) → Virtual machines → Create → Virtual machine 에서 아래 값으로 서버를 만듭니다.

   | 탭 | 칸 | 값 |
   | --- | --- | --- |
   | Basics | Subscription | Azure for Students |
   | Basics | Resource group | Create new → `algolog-rg` |
   | Basics | Virtual machine name | `algolog` |
   | Basics | Region | Korea Central |
   | Basics | Image | Ubuntu Server 24.04 LTS - x64 Gen2 |
   | Basics | Size | Standard_B1ms |
   | Basics | Authentication type | SSH public key |
   | Basics | Username | `azureuser` |
   | Basics | SSH public key source | Generate new key pair, Key pair name 은 `algolog-key` |
   | Basics | Public inbound ports | Allow selected ports → SSH (22) |
   | Disks | OS disk type | Standard SSD |
   | Advanced | Custom data | [deploy/first-boot.sh](../deploy/first-boot.sh) 내용 전체 |

   Review + create → Create 를 누르면 나오는 창에서 Download private key and create resource 를 누릅니다. 받은 `algolog-key.pem` 은 `~/.ssh/` 로 옮기고 `chmod 400` 을 겁니다. 저장소에 넣지 않습니다.

4. 만든 서버의 Networking 에서 인바운드 규칙을 고칩니다.

   | 규칙 | Source | Destination port ranges | Protocol | Action |
   | --- | --- | --- | --- | --- |
   | SSH (이미 있음) | 내 IP 로 바꿈 | 22 | TCP | Allow |
   | 새로 추가 (`allow-8080`) | Any | 8080 | TCP | Allow |

5. 서버 Overview 의 Public IP address 를 적어 둡니다.

Region 에서 Korea Central 을 고를 수 없거나 `RequestDisallowedByAzure` 오류가 나면 학생 구독에 걸린 리전 제한입니다. 포털의 Policy → Assignments → Allowed resource deployment regions 에 적힌 리전 가운데 가까운 곳을 고릅니다.

## 서버가 스스로 하는 일

서버가 처음 켜질 때 cloud-init 이 Custom data 스크립트를 root 로 한 번 실행합니다.

1. 스왑 2 GB 를 만듭니다. 메모리 2 GiB 에서 Gradle 빌드가 메모리 부족으로 죽지 않게 하려는 것입니다.
2. Docker, Compose, git 을 설치합니다.
3. 저장소를 `/opt/algolog` 에 받습니다.
4. [deploy/up.sh](../deploy/up.sh) 가 `.env` 를 만들고(권한 600) 이미지를 빌드해 MySQL, Redis, Kafka, 앱을 올립니다. 이미지 받기가 끊겨 실패하면 30초 뒤 다시 올리고, 세 번까지 합니다.
5. 로그인 계정이 sudo 없이 docker 와 저장소를 쓰게 합니다. 4번이 세 번 모두 실패해도 여기까지는 해서, 들어가서 `deploy/up.sh` 를 다시 돌릴 수 있습니다.

비밀값(`JWT_SECRET`, MySQL 비밀번호)은 서버에서 `openssl rand` 로 만듭니다. 저장소와 이미지에는 들어가지 않습니다. Custom data 에도 비밀값을 넣지 않습니다.

진행 기록은 서버의 `/var/log/cloud-init-output.log` 에 남습니다.

## 확인

```bash
curl http://<고정 주소>:8080/healthz
BASE_URL=http://<고정 주소>:8080 ./scripts/smoke-test.sh
```

## 새 코드 올리기

```bash
ssh -i ~/.ssh/algolog-key.pem azureuser@<고정 주소>
cd /opt/algolog && git pull && deploy/up.sh
```

`.env` 가 이미 있으면 다시 만들지 않으므로 DB 비밀번호와 로그인 토큰 서명 키가 유지됩니다.

## 관측 도구

`deploy/up.sh` 는 관측 도구를 켜지 않습니다. 노트북에서 잰 메모리가 Prometheus 77~101 MiB, Grafana 378~412 MiB 라서, 2 GiB 서버에는 Prometheus 만 올립니다.

```bash
cd /opt/algolog && docker compose --profile obs up -d prometheus
```

Prometheus 는 서버 안에서만 열립니다. 노트북에서 SSH 터널을 열고 http://localhost:9090/alerts 로 경보를, http://localhost:9090/graph 로 지표를 봅니다.

```bash
ssh -i ~/.ssh/algolog-key.pem -L 9090:localhost:9090 azureuser@<고정 주소>
```

서버를 B2s (4 GiB) 로 바꾼 뒤에는 `docker compose --profile obs up -d` 로 Grafana 까지 켜고, 터널에 `-L 3000:localhost:3000` 을 더해 http://localhost:3000 으로 대시보드를 봅니다. 지표와 경보의 뜻은 [Observability](observability.md) 에 있습니다.

## 크레딧 확인, 끄기, 지우기

- 남은 크레딧: 포털에서 Education 을 검색해 Overview 를 봅니다.
- Stop: 포털에서 멈추면 서버 요금이 멈춥니다. 디스크와 고정 주소 요금은 계속 붙습니다.
- 지우기: Resource group `algolog-rg` 를 지우면 서버, 디스크, 주소가 함께 사라집니다. DB 내용도 사라집니다.

## 시험한 것

| 확인 | 결과 |
| --- | --- |
| 새로 받은 저장소에서 `deploy/up.sh` (노트북, 빌드 캐시 있음) | 24초에 컨테이너 넷(앱 · MySQL · Redis · Kafka) 상태 검사 통과 |
| 스모크 테스트 9단계 (문제 통계가 Kafka 를 거쳐 반영되는 것까지) | 통과 |
| 새 DB 로 올린 직후 대기 메모리 | 앱 552 MiB · MySQL 457 MiB · Kafka 332 MiB · Redis 6 MiB (합 1.32 GiB) |
| `deploy/up.sh` 다시 실행 | 2초, `.env` 그대로 |
| DB 포트 3306 | 같은 컴퓨터에서는 열림, 다른 주소로는 닫힘 |
| Ubuntu 24.04 패키지 | docker.io 29.1.3 · docker-compose-v2 2.40.3 |
| 로그인 계정 찾기 (Ubuntu 24.04 컨테이너) | uid 1000 계정이 docker 그룹에 들어가고 저장소 주인이 됨. 계정이 없으면 건너뜀 |
| 관측 도구까지 올린 메모리 (노트북) | 앱 363~503 · MySQL 566~594 · Kafka 360~381 · Redis 8~15 · Prometheus 77~101 · Grafana 378~412 MiB (합 1.7~2.0 GiB) |
| 서비스 포트 8080 의 지표 주소 | `/actuator/prometheus` 404. 지표는 서버 밖으로 열지 않는 관리 포트 8081 에서만 나감 |
| 서버 크기로 묶은 상자(코어 하나 · 메모리 2 GiB)에서 main 을 새로 받아 `deploy/up.sh` ([deploy/dry-run.sh](../deploy/dry-run.sh), 2회) | 5분 49초 · 6분 8초에 상태 검사 통과, 스모크 9단계 통과 |
| 같은 상자의 메모리 | 프로그램이 쥔 메모리 1.2~1.3 GiB. 한도에 1만 번 넘게 닿아 파일 캐시를 비웠고, 메모리 부족으로 죽은 프로세스는 0 |
| 같은 상자에 Prometheus 를 더함 | 올린 직후 34 MiB, 앱 지표 수집 확인(`up` = 1), 대기 중 CPU 12% |
| 같은 상자의 첫 시도 | 34초 만에 Redis 이미지 받기가 응답 시간 초과로 끊겨 `deploy/up.sh` 실패 → `deploy/first-boot.sh` 가 세 번까지 다시 올리게 함 |
| 다시 올리는 부분만 떼어 가짜 `up.sh` 로 실행 | 두 번 실패 뒤 성공하면 세 번째에 끝나고 종료 값 0, 세 번 모두 실패하면 계정 단계까지 한 뒤 종료 값 1 |

상자는 Docker 안의 Docker 이고, 안쪽 컨테이너가 쓰는 메모리와 CPU 가 바깥 상자의 한도에 합쳐 잡힙니다. 실제 서버와 다른 점이 셋 있습니다. apt 설치와 스왑 만들기는 돌리지 않았습니다. 상자는 스왑을 못 써서 서버(스왑 2 GB)보다 빡빡한 조건이었습니다. CPU 는 노트북 코어 하나라 Azure vCPU 와 속도가 다릅니다.

Azure 에서의 첫 부팅 시간과 메모리는 배포한 뒤 채웁니다. 포털 화면의 칸 이름도 그때 실제 화면과 맞춰 봅니다.
