#!/bin/bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# EC2 (Ubuntu 24.04) 를 만들 때 "User data" 칸에 붙여 넣는 스크립트.
# 서버가 처음 켜질 때 root 로 한 번 실행된다. 진행 기록: /var/log/cloud-init-output.log
set -euxo pipefail

# 메모리 2 GB 서버에서 이미지 빌드(Gradle)가 메모리 부족으로 죽지 않도록 스왑 2 GB 를 둔다.
fallocate -l 2G /swapfile
chmod 600 /swapfile
mkswap /swapfile
swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab

apt-get update
apt-get install -y docker.io docker-compose-v2 git curl
usermod -aG docker ubuntu

git clone https://github.com/rlawlgh0813/algolog.git /opt/algolog
/opt/algolog/deploy/up.sh
chown -R ubuntu:ubuntu /opt/algolog
