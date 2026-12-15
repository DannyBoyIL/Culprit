# One image: the API, which also serves the built page on the same port. Built for arm64 in CI (the
# server is shared with Tally and Crosscheck).

FROM node:24-alpine AS web
RUN npm install --global pnpm@12.16.1
WORKDIR /web
COPY web/package.json web/pnpm-lock.yaml ./
RUN --mount=type=cache,target=/pnpm-store pnpm install --frozen-lockfile --store-dir /pnpm-store
COPY web/ ./
RUN pnpm build

FROM eclipse-temurin:21-jdk AS jar
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src/main src/main
# The page's examples are copied into the jar from here.
COPY data/scenarios/dev data/scenarios/dev
COPY results results
RUN --mount=type=cache,id=culprit-m2,target=/root/.m2 ./mvnw -B -q -DskipTests package \
    && java -Djarmode=tools -jar target/culprit-*.jar extract --layers --launcher --destination out

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN adduser -S -u 1001 app
# The dependencies first: they rarely change, so a release usually moves only the last layers.
COPY --from=jar /build/out/dependencies/ ./
COPY --from=jar /build/out/spring-boot-loader/ ./
COPY --from=jar /build/out/snapshot-dependencies/ ./
COPY --from=jar /build/out/application/ ./
COPY --from=web /web/dist web/dist
USER app
# The public demo's rules are on in the image, so a server started without settings is closed, not
# open. Native forwarded headers: the visitor's address is the one the proxy saw.
ENV CULPRIT_DEMO_ENABLED=true \
    SERVER_FORWARD_HEADERS_STRATEGY=native \
    MANAGEMENT_ENDPOINT_HEALTH_SHOW_COMPONENTS=never \
    JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -Xmx160m -Xss512k -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=32m -XX:TieredStopAtLevel=1 -XX:MaxDirectMemorySize=32m -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health
CMD ["java", "org.springframework.boot.loader.launch.JarLauncher"]
