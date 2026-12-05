#!/bin/bash
# Pegar en EC2 > Lanzar instancia > Detalles avanzados > Datos de usuario.
# Instala Docker Engine + Compose desde el repositorio oficial y git, y fija el hostname.
# Cambia SOLO esta linea en cada instancia: ec2-a-catalogo | ec2-b-solicitudes | ec2-c-rabbitmq | ec2-d-kafka
NOMBRE_HOST="ec2-a-catalogo"

set -eux
hostnamectl set-hostname "$NOMBRE_HOST"
apt-get update
apt-get install -y ca-certificates curl git mysql-client python3
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" > /etc/apt/sources.list.d/docker.list
apt-get update
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
usermod -aG docker ubuntu
systemctl enable --now docker
echo "user-data terminado: $(date -u)" > /home/ubuntu/LISTO.txt
