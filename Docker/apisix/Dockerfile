FROM apache/apisix:3.14.1-ubuntu
USER root
RUN apt-get update && apt-get install -y curl
COPY plugins/ /opt/railway/apisix/
