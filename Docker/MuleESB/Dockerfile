# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-17 AS mule-build
WORKDIR /workspace
COPY Docker/MuleESB/tickets-adapter ./
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -DskipTests package \
    && test -s target/tickets-adapter-1.0.0-mule-application.jar

FROM eclipse-temurin:17-jre-jammy

ARG MULE_VERSION=4.9.0
ARG MULE_KERNEL_MD5=c008f5035f11a395dc2f811c99faef18

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && curl --fail --location --retry 5 \
       "https://repository.mulesoft.org/nexus/service/local/repositories/releases/content/org/mule/distributions/mule-standalone/${MULE_VERSION}/mule-standalone-${MULE_VERSION}.tar.gz" \
       -o /tmp/mule-kernel.tar.gz \
    && echo "${MULE_KERNEL_MD5}  /tmp/mule-kernel.tar.gz" | md5sum -c - \
    && tar -xzf /tmp/mule-kernel.tar.gz -C /opt \
    && mv "/opt/mule-standalone-${MULE_VERSION}" /opt/mule \
    && rm /tmp/mule-kernel.tar.gz

COPY --from=mule-build /workspace/target/tickets-adapter-1.0.0-mule-application.jar /opt/mule/apps/tickets-adapter.jar
COPY Docker/MuleESB/entrypoint.sh /usr/local/bin/mule-entrypoint
RUN chmod +x /usr/local/bin/mule-entrypoint

ENV MULE_HOME=/opt/mule
EXPOSE 8081
ENTRYPOINT ["/usr/local/bin/mule-entrypoint"]
