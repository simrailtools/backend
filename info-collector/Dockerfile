# syntax=docker/dockerfile:1

ARG VERSION="0.0.0-dev"
ARG REVISION="local"
ARG CREATED="1970-01-01T00:00:00Z"

FROM --platform=$BUILDPLATFORM azul-zulu:27-jdk-debian AS builder
ARG VERSION

WORKDIR /build
COPY . .
RUN ./gradlew :info-collector:buildForDocker \
      -Papp.version="${VERSION}" \
      --no-daemon --console=plain \
 && java -Djarmode=tools -jar info-collector/build/libs/docker/info-collector.jar \
      extract --layers --destination /build/extracted

FROM azul-zulu:27-jre-headless-debian
LABEL org.opencontainers.image.licenses="MIT" \
      org.opencontainers.image.title="sit-info-collector" \
      org.opencontainers.image.description="SimRail Tools Info Collector" \
      org.opencontainers.image.source="https://github.com/simrailtools/backend"

USER root
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates ca-certificates-java \
 && update-ca-certificates \
 && groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --create-home --home-dir /home/app --shell /usr/sbin/nologin app \
 && rm -rf /var/lib/apt/lists/*

WORKDIR /home/app
COPY --from=builder --chmod=a=rX /build/extracted/dependencies/ ./
COPY --from=builder --chmod=a=rX /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chmod=a=rX /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chmod=a=rX /build/extracted/application/ ./

USER 10001:10001
ENTRYPOINT ["java", \
 "-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts", \
 "-Duser.timezone=UTC", \
 "-Dspring.profiles.active=common,prd", \
 "-Xms512M", \
 "-Xmx1G", \
 "-XX:+ExitOnOutOfMemoryError", \
 "-XX:+UseCompactObjectHeaders", \
 "--enable-preview", \
 "--enable-native-access=ALL-UNNAMED", \
 "--sun-misc-unsafe-memory-access=allow", \
 "-jar", "info-collector.jar"]

ARG VERSION
ARG REVISION
ARG CREATED
LABEL org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.created="${CREATED}" \
      org.opencontainers.image.revision="${REVISION}"
