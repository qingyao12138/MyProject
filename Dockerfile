# 后端镜像：多阶段构建，目标机只用装 Docker，不需要 JDK / Maven
#
# 构建上下文是 Demo 根目录，.dockerignore 已排除 target、node_modules、模型与数据目录，
# 所以构建上下文只有几 MB。
#
# 用法（一般不用手敲，docker-compose.yml 里已经写好）：
#   docker build -t student-rag-backend .

# ---------- 第一阶段：编译 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Maven 走国内镜像，否则首次构建从 Maven Central 拉 300MB 依赖会很慢
RUN mkdir -p /root/.m2 && cat > /root/.m2/settings.xml <<'EOF'
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0">
  <mirrors>
    <mirror>
      <id>aliyun</id>
      <mirrorOf>central</mirrorOf>
      <url>https://maven.aliyun.com/repository/public</url>
    </mirror>
  </mirrors>
</settings>
EOF

# pom.xml 里的 jacoco prepare-agent 绑定在 initialize 阶段，即使跳过测试也会执行，
# 而它的 destFile 用了 ${env.TEMP}（Windows 专有变量）。Linux 下补一个，避免写到字面量路径。
ENV TEMP=/tmp

# 先只拷 POM 拉依赖，源码改动不会让这一层缓存失效
COPY pom.xml ./
RUN mvn -B -q -DskipTests dependency:go-offline || true

COPY src ./src
RUN mvn -B -q -DskipTests package

# ---------- 第二阶段：运行 ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# 容器内按东八区出日志时间戳
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    JAVA_OPTS="-Xms512m -Xmx2g -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"

COPY --from=build /build/target/Demo-0.0.1-SNAPSHOT.jar app.jar

# 日志目录挂出来，宿主机 logs/ 下能直接看，不用 docker logs 翻
VOLUME ["/app/logs"]

EXPOSE 8080

# exec 让 java 成为 1 号进程，docker stop 的 SIGTERM 才能传到 JVM（优雅停机）
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
