# Redis 防重复提交，固定窗口和执行锁有什么区别？

使用 JDK 17、Maven 3.9 和独立的本地测试 Redis。示例会写入 lab: 前缀的键。可以临时启动一个 Redis 实例。

```sh
docker run -d --rm --name repeat-demo-redis -p 127.0.0.1:16379:6379 redis:7-alpine
```

在本目录运行以下命令。已有本地测试实例时，可通过环境变量 DEMO_PORT 和 DEMO_PASSWORD 设置端口和密码，默认连接 127.0.0.1 的 16379 端口。

```sh
mvn package
java -jar target/repeat-submit-demo-1.0.jar all
```

把 all 换成 1 到 6 可单独跑一组，换成 rules 可检查用户和参数等条件。重复运行同一组前请等待 5 秒，避免上轮标记仍有效。

[HttpExperiment](src/main/java/lab/HttpExperiment.java) 自动启动本地服务，每组发送两次请求。从首次进入业务开始计时，检查状态码、执行次数和峰值并发。

| 业务耗时 | 再次提交 | 固定窗口 5 秒 | Redisson 执行锁 |
|---|---|---|---|
| 10 秒 | 第 2 秒 | ① 429 | ② 429 |
| 10 秒 | 第 6 秒 | ③ 200，两次并行 | ④ 429 |
| 100 毫秒 | 第 1 秒 | ⑤ 429 | ⑥ 200，先后执行 |

[拦截器](src/main/java/lab/RepeatSubmitInterceptor.java) 用 X-User 模拟身份，按同步 MVC 请求演示。窗口按时间过期，执行锁在请求处理结束时释放。实验不验证长时间锁续期，也不保证业务幂等。

若使用上面的 Docker 命令，结束后执行 `docker stop repeat-demo-redis`。
