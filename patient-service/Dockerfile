FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

COPY mvnw ./
COPY .mvn .mvn
RUN chmod +x mvnw

COPY common common
RUN ./mvnw -q -f common/pom.xml install -DskipTests

COPY patient-service/pom.xml patient-service/pom.xml
RUN ./mvnw -q -f patient-service/pom.xml dependency:go-offline

COPY patient-service/src patient-service/src
RUN ./mvnw -q -f patient-service/pom.xml package -DskipTests

RUN java -Djarmode=tools -jar patient-service/target/*.jar extract --destination extracted

RUN jdeps --ignore-missing-deps --multi-release 21 --print-module-deps \
        --class-path "$(find extracted/lib -name '*.jar' | tr '\n' ':')" extracted/*.jar > modules.txt \
 && jlink --add-modules "$(cat modules.txt),jdk.crypto.ec,jdk.localedata" --include-locales=en,tr \
        --strip-debug --no-man-pages --no-header-files --compress=zip-6 --output jre

FROM alpine:3.22

RUN adduser -S -u 1001 spring

COPY --from=build /app/jre /opt/jre
ENV JAVA_HOME=/opt/jre PATH="/opt/jre/bin:$PATH"

WORKDIR /app

COPY --from=build /app/extracted/lib lib
COPY --from=build /app/extracted/*.jar app.jar

USER spring
EXPOSE 8082
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
