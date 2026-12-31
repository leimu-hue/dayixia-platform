# 后端镜像：多阶段构建，编译依赖留在构建层，运行层只带 JRE 与可执行产物。
# 测试在流水线执行，镜像构建跳过测试以缩短构建时间。

FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY . .
RUN mvn -B -DskipTests -DskipITs package

FROM eclipse-temurin:25-jre-alpine

# 非 root 运行：容器被攻破时无法改写镜像内的运行环境
RUN addgroup -S dayixia && adduser -S dayixia -G dayixia
WORKDIR /app

# 数据卷挂载点先建好并归属运行用户：挂载点不存在时由引擎以 root 创建，非 root 进程无法写入
# （统一文件资源、SQLite 数据库文件都落在这里）
RUN mkdir -p /app/data/db /app/data/file-resources /app/logs \
    && chown -R dayixia:dayixia /app/data /app/logs

COPY --from=build --chown=dayixia:dayixia /build/dayixia-server/target/*.jar app.jar

USER dayixia
EXPOSE 8080

# 堆参数与画像由环境变量传入（JAVA_OPTS / SPRING_PROFILES_ACTIVE），不写死在镜像里
# 紧凑对象头作为 JDK 25 默认优化开启，放在 JAVA_OPTS 之前，允许外部通过 -XX:-UseCompactObjectHeaders 关闭
ENTRYPOINT ["sh", "-c", "exec java -XX:+UseCompactObjectHeaders $JAVA_OPTS -jar /app/app.jar"]
