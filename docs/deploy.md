# Deploy

AWS EC2 서버 한 대에 Docker Compose 로 앱과 MySQL 을 올리는 절차입니다.

![AWS EC2 배포 순서](images/deploy-flow.svg)

## 구성

| 항목 | 값 | 이유 |
| --- | --- | --- |
| 리전 | 서울 (ap-northeast-2) | 사용자와 가까운 곳 |
| 서버 | EC2 t3.small (vCPU 2 · 메모리 2 GB) | 대기 상태에서 앱 540 MiB + MySQL 447 MiB 를 써서 1 GB 서버로는 모자람 |
| 운영체제 | Ubuntu Server 24.04 LTS | Docker 와 Compose 를 apt 저장소에서 바로 설치 |
| 디스크 | gp3 20 GiB | 이미지 빌드 층과 스왑 2 GB 를 담기에 기본 8 GiB 는 모자람 |
| 열린 포트 | 22 (내 IP 만) · 8080 (모두) | DB 포트 3306 은 서버 안에서만 열림 |
| 주소 | Elastic IP | 서버를 껐다 켜도 같은 주소 |

요금은 t3.small 시간당 $0.026, 공인 IPv4 주소 시간당 $0.005 로 한 달 약 $23 이고 디스크는 별도입니다(2026-12 확인).

## 콘솔에서 한 번 하는 일

1. 계정을 만들고 리전을 서울로 바꿉니다.
2. Billing and Cost Management → Budgets → Create budget → Zero spend budget 으로 청구가 생기면 메일이 오게 합니다.
3. EC2 → Launch instance 에서 아래 값으로 서버를 만듭니다.

   | 칸 | 값 |
   | --- | --- |
   | AMI | Ubuntu Server 24.04 LTS (64-bit x86) |
   | Instance type | t3.small |
   | Key pair | 새로 만들기. 받은 `.pem` 파일은 `~/.ssh/` 에 두고 저장소에 넣지 않음 |
   | Network settings | SSH 는 My IP, 규칙 추가로 Custom TCP 8080 을 Anywhere |
   | Configure storage | 20 GiB gp3 |
   | Advanced details → User data | [deploy/ec2-user-data.sh](../deploy/ec2-user-data.sh) 내용 전체 |

4. EC2 → Elastic IPs 에서 주소를 하나 받아 이 서버에 연결합니다.

## 서버가 스스로 하는 일

서버가 처음 켜질 때 User data 스크립트가 root 로 한 번 실행됩니다.

1. 스왑 2 GB 를 만듭니다. 메모리 2 GB 에서 Gradle 빌드가 메모리 부족으로 죽지 않게 하려는 것입니다.
2. Docker, Compose, git 을 설치합니다.
3. 저장소를 `/opt/algolog` 에 받습니다.
4. [deploy/up.sh](../deploy/up.sh) 가 `.env` 를 만들고(권한 600) 이미지를 빌드해 MySQL, 앱 순서로 올립니다.

비밀값(`JWT_SECRET`, MySQL 비밀번호)은 서버에서 `openssl rand` 로 만듭니다. 저장소와 이미지에는 들어가지 않습니다.

진행 기록은 서버의 `/var/log/cloud-init-output.log` 에 남습니다.

## 확인

```bash
curl http://<고정 주소>:8080/actuator/health
BASE_URL=http://<고정 주소>:8080 ./scripts/smoke-test.sh
```

## 새 코드 올리기

```bash
ssh -i ~/.ssh/<키 파일>.pem ubuntu@<고정 주소>
cd /opt/algolog && git pull && deploy/up.sh
```

`.env` 가 이미 있으면 다시 만들지 않으므로 DB 비밀번호와 로그인 토큰 서명 키가 유지됩니다.

## 끄기와 지우기

- Stop: 서버만 멈춥니다. 디스크와 고정 주소 요금은 계속 붙습니다.
- Terminate 후 Elastic IP release: 모두 지웁니다. DB 내용도 사라집니다.

## 시험한 것

| 확인 | 결과 |
| --- | --- |
| 새로 받은 저장소에서 `deploy/up.sh` (노트북, 빌드 캐시 있음) | 54초에 두 컨테이너 상태 검사 통과 |
| 스모크 테스트 8단계 | 통과 |
| `deploy/up.sh` 다시 실행 | 2초, `.env` 그대로 |
| DB 포트 3306 | 같은 컴퓨터에서는 열림, 다른 주소로는 닫힘 |
| Ubuntu 24.04 패키지 | docker.io 29.1.3 · docker-compose-v2 2.40.3 |

EC2 에서의 첫 부팅 시간과 메모리는 배포한 뒤 채웁니다.
