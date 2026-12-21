# syntax=docker/dockerfile:1

# ---------- build ----------
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace

COPY pom.xml .
COPY src ./src

# Testes não rodam no build da imagem: são do `mvn verify` (na máquina ou no CI).
# O cache mount guarda o ~/.m2 entre builds (BuildKit, padrão no Docker atual).
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package

# ---------- runtime ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# Usuário sem privilégios
RUN groupadd --system lkd && useradd --system --gid lkd --no-create-home --shell /usr/sbin/nologin lkd

COPY --from=build /workspace/target/app.jar /app/app.jar

USER lkd
EXPOSE 8080

# MaxRAMPercentage: respeita o mem_limit do compose. UseG1GC: com 2 CPUs e 1 GB a JVM escolheria o SerialGC
# (só se considera "servidor" com >= 2 CPUs E >= 1792 MB). Medido no post #4.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC"

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
