#!/bin/bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 서버(Ubuntu 24.04)를 만들 때 "Custom data" 칸에 붙여 넣는 스크립트. (AWS 에서는 "User data" 칸)
# 서버가 처음 켜질 때 cloud-init 이 root 로 한 번 실행한다. 진행 기록: /var/log/cloud-init-output.log
set -euxo pipefail

# 메모리 2 GB 서버에서 이미지 빌드(Gradle)가 메모리 부족으로 죽지 않도록 스왑 2 GB 를 둔다.
fallocate -l 2G /swapfile
chmod 600 /swapfile
mkswap /swapfile
swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab

apt-get update
apt-get install -y docker.io docker-compose-v2 git curl

git clone https://github.com/rlawlgh0813/algolog.git /opt/algolog
/opt/algolog/deploy/up.sh

# 로그인 계정이 sudo 없이 docker 와 저장소를 쓰게 한다.
# 첫 일반 사용자(uid 1000)가 로그인 계정이다: Azure 는 서버를 만들 때 적은 이름, AWS 는 ubuntu.
if login_user=$(id -nu 1000 2>/dev/null); then
  usermod -aG docker "$login_user"
  chown -R "$login_user": /opt/algolog
fi
