# 第一阶段：用 Maven 镜像编译，产物是 jar
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# 先只拷 pom 和 settings，依赖能命中缓存：改代码不会重新下载依赖
COPY pom.xml settings.xml ./
RUN mvn -s settings.xml dependency:go-offline -B
COPY src ./src
RUN mvn -s settings.xml clean package -DskipTests

# 第二阶段：只要 JRE，镜像小一半以上
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENV TZ=Asia/Shanghai
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]