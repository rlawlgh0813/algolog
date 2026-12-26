# Author: Jiho Kim <rlawlgh0813@gmail.com>

# 1단계: JDK 로 실행 가능한 jar 를 만든다
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# 의존성 받기를 소스 복사보다 먼저 해서, 소스만 바뀌면 이 층을 다시 쓴다
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null

COPY src src
RUN ./gradlew --no-daemon bootJar -x test

# 2단계: JRE 만 담아 실행한다 (컴파일러와 Gradle 은 이미지에 남지 않는다)
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN useradd --system --no-create-home algolog
COPY --from=build /workspace/build/libs/*.jar app.jar
USER algolog

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
