# Build from the project root, like the services:
#   docker build -f api-gateway/Dockerfile -t medirandevu/api-gateway .
#
# Small image: a Java runtime holding only the modules this service uses (jlink), on Alpine.

# ---------- 1) build the jar and a trimmed Java runtime ----------
# Alpine JDK, so the runtime jlink makes matches the Alpine image below (musl libc)
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

# Maven wrapper from the root
COPY mvnw ./
COPY .mvn .mvn
RUN chmod +x mvnw

# No common/ step: the gateway does not depend on it

# Dependencies of the service, in their own layer: rebuilt only when pom.xml changes
COPY api-gateway/pom.xml api-gateway/pom.xml
RUN ./mvnw -q -f api-gateway/pom.xml dependency:go-offline

# The code
COPY api-gateway/src api-gateway/src
RUN ./mvnw -q -f api-gateway/pom.xml package -DskipTests

# Unpack the Spring Boot jar into the app's own small jar + lib/ (its dependencies).
# jdeps needs the libraries one by one, and lib/ becomes its own image layer below.
RUN java -Djarmode=tools -jar api-gateway/target/*.jar extract --destination extracted

# jdeps lists the Java modules the code and its libraries use; jlink builds a runtime with
# only those. Added by hand, because jdeps cannot see them:
#   jdk.crypto.ec   - elliptic-curve TLS ciphers (loaded as a security provider)
#   jdk.localedata  - Turkish dates and numbers (--include-locales keeps only en and tr)
RUN jdeps --ignore-missing-deps --multi-release 21 --print-module-deps \
        --class-path "$(find extracted/lib -name '*.jar' | tr '\n' ':')" extracted/*.jar > modules.txt \
 && jlink --add-modules "$(cat modules.txt),jdk.crypto.ec,jdk.localedata" --include-locales=en,tr \
        --strip-debug --no-man-pages --no-header-files --compress=zip-6 --output jre

# ---------- 2) run ----------
FROM alpine:3.22

RUN adduser -S -u 1001 spring

COPY --from=build /app/jre /opt/jre
ENV JAVA_HOME=/opt/jre PATH="/opt/jre/bin:$PATH"

WORKDIR /app
# Libraries first: they change less often than the code, so this layer is usually reused
COPY --from=build /app/extracted/lib lib
COPY --from=build /app/extracted/*.jar app.jar

USER spring
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
