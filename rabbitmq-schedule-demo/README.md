# Spring Boot 接入 RabbitMQ，消费消息会阻塞原来的定时任务吗？

一个 Spring Boot 3.4.1 应用同时运行定时任务和消费者。调度方法返回后再等 2 秒触发下一轮，二阶段用 Thread.sleep 模拟 5 秒的同步等待。实验观察线程和排队时间，不模拟数据库或 HTTP 连接池。

## 快速运行

使用 JDK 17 和 Maven 3.9，进入 rabbitmq-schedule-demo 目录执行。第一组无需 RabbitMQ。

```sh
mvn package
java -jar target/rabbitmq-schedule-demo-1.0.jar --demo.experiment=1
```

第 2 至 4 组需要本机 RabbitMQ，默认连接 127.0.0.1 的 5673 端口。已有服务可用 SPRING_RABBITMQ_PORT、SPRING_RABBITMQ_USERNAME 和 SPRING_RABBITMQ_PASSWORD 环境变量覆盖。也可以用 Docker 临时启动一个本地实例，等日志提示启动完成再运行实验。

```sh
docker run -d --rm --name match-demo-mq -p 127.0.0.1:5673:5672 -p 127.0.0.1:15673:15672 rabbitmq:4-management
docker logs match-demo-mq
```

```sh
java -jar target/rabbitmq-schedule-demo-1.0.jar --demo.experiment=2
java -jar target/rabbitmq-schedule-demo-1.0.jar --demo.experiment=3
java -jar target/rabbitmq-schedule-demo-1.0.jar --demo.experiment=4
```

## 对照日志

| 编号 | 设置 | 预期现象 |
|---|---|---|
| 1 | 2 张，直接调用 | 同一个调度线程执行，前两轮相隔约 7 秒 |
| 2 | 2 张，1 个消费者 | 前两轮相隔约 2 秒，第一张未完成时第二张已经发出 |
| 3 | 10 张，1 个消费者 | 最后一次发送时通常还有 6 条未投递，全部完成还要约 32 秒 |
| 4 | 10 张，3 个消费者 | 观察三个消费线程，最后一轮后约 5 秒处理完 |

每个消费者预取 1 条。Ready 只统计尚未投递的消息，已经交给消费者的消息可能还在处理中。最后一行按程序记录的时间统计前两次一阶段完成的间隔，以及从末次发送返回到最后一张处理完成的时间。实际耗时随环境变化。

在第三组运行期间打开 [管理页](http://127.0.0.1:15673)，本机临时实例使用默认 guest 账号和同名密码。在 Queues and Streams 查看 demo.match.stage2. 开头的独占队列。程序退出后连接关闭，临时队列自动删除。

使用上面的 Docker 命令启动的实例，实验结束后执行 `docker stop match-demo-mq` 清理。

## 连接池对照实验

文章最后的[HTTP 连接池竞争实验](connection-pool-demo/)可以独立运行，无需 RabbitMQ。
