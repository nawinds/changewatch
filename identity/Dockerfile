FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew :identity:installDist --no-daemon

FROM eclipse-temurin:25-jre AS runtime
RUN groupadd --system changewatch && useradd --system --gid changewatch changewatch
WORKDIR /app
COPY --from=build --chown=changewatch:changewatch /workspace/identity/build/install/identity/ ./
USER changewatch
EXPOSE 9090
ENTRYPOINT ["/app/bin/identity"]
