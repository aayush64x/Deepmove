# Deepmove backend: Spring Boot jar + Stockfish, for linux/arm64 (Apple Silicon) and linux/amd64 (Intel, AMD).

# 1. Build the jar with the Maven wrapper. Tests need PostgreSQL, so they are skipped here.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline
COPY src src
RUN ./mvnw -q package -DskipTests && cp target/*.jar /app.jar

# 2. Download the official Stockfish release for this computer's CPU (Docker sets TARGETARCH).
FROM debian:bookworm-slim AS stockfish
ARG TARGETARCH
ARG STOCKFISH_VERSION=sf_19
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl \
    && rm -rf /var/lib/apt/lists/*
RUN case "$TARGETARCH" in \
      arm64) NAME=stockfish-linux-arm64-universal; SHA256=fe26cfd1d9db4c8af3d21e24d9ff34cacb31c1f940085a7583da11796f2bac01 ;; \
      amd64) NAME=stockfish-linux-x86-64-universal; SHA256=9defc0d4e55d49c65a6d042f3e571a39fcea499ade6dbe741b53b8c65e03611f ;; \
      *) echo "No Stockfish download for $TARGETARCH" && exit 1 ;; \
    esac \
    && curl -fsSL -o /sf.tar.gz \
      "https://github.com/official-stockfish/Stockfish/releases/download/$STOCKFISH_VERSION/$NAME.tar.gz" \
    && echo "$SHA256  /sf.tar.gz" | sha256sum -c - \
    && tar xzf /sf.tar.gz -C / \
    && install -m 755 "/stockfish/$NAME" /usr/local/bin/stockfish

# 3. Run it on a plain Java 21 runtime, as a non-root user.
FROM eclipse-temurin:21-jre
COPY --from=stockfish /usr/local/bin/stockfish /usr/local/bin/stockfish
COPY --from=build /app.jar /app/app.jar
RUN useradd --system --no-create-home deepmove
USER deepmove
ENV DEEPMOVE_ENGINE_PATH=/usr/local/bin/stockfish
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
