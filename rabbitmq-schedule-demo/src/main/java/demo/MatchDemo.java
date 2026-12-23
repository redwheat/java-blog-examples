package demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Component
public class MatchDemo {
    private static final Logger log = LoggerFactory.getLogger(MatchDemo.class);
    private final RabbitTemplate rabbit;
    private final Queue queue;
    private final int experiment, count;
    private final CountDownLatch done;
    private volatile boolean started;
    private volatile Exception failure;
    private int sequence;
    private long first, second, lastSent;
    private final java.util.concurrent.atomic.AtomicLong lastFinished = new java.util.concurrent.atomic.AtomicLong();

    MatchDemo(@Value("${demo.experiment}") int experiment, RabbitTemplate rabbit, ObjectProvider<Queue> queues) {
        if (experiment < 1 || experiment > 4) throw new IllegalArgumentException("请选择实验 1、2、3 或 4");
        this.experiment = experiment;
        this.rabbit = rabbit;
        this.queue = queues.getIfAvailable();
        count = experiment >= 3 ? 10 : 2;
        done = new CountDownLatch(count + 1); // 每张单完成 + 最后一轮调度返回前的统计
    }

    void runExperiment() throws InterruptedException {
        log.info("===== 实验 {} | {} | 共 {} 张 | fixedDelay 2 秒 | 二阶段 5 秒 =====",
                experiment, queue == null ? "直接调用" : experiment == 4 ? "RabbitMQ 3 个消费者" : "RabbitMQ 单消费者", count);
        if (queue != null) log.info("队列 {}", queue.getName());
        started = true;
        for (int i = 0; i < 100; i++) {
            if (failure != null) throw new IllegalStateException("实验中断", failure);
            if (done.await(1, TimeUnit.SECONDS)) {
                log.info("实验 {} | 前两轮间隔 {} ms | 末轮调度结束后还需等待 {} ms | 完成 {} 张",
                        experiment, (second-first)/1000000, Math.max(0, lastFinished.get()-lastSent)/1000000, count);
                return;
            }
        }
        throw new IllegalStateException("等待超时，本组结果无效");
    }

    @Scheduled(fixedDelay = 2000)
    public void firstMatch() {
        if (!started || failure != null || sequence >= count) return;
        int id = ++sequence;
        long now = System.nanoTime();
        if (id == 1) first = now;
        if (id == 2) second = now;
        log.info("单据 {} 一阶段完成", id);
        try {
            if (experiment == 1) {
                secondMatch(String.valueOf(id));
            } else {
                rabbit.convertAndSend(queue.getName(), String.valueOf(id));
            }
            lastSent = System.nanoTime();
            log.info("单据 {} 本轮调度结束", id);
            if (experiment >= 3) {
                Integer ready = rabbit.execute(channel ->
                        channel.queueDeclarePassive(queue.getName()).getMessageCount());
                log.info("队列 Ready = {}（未投递）", ready);
            }
            if (id == count) done.countDown();
        } catch (Exception ex) {
            failure = ex;
        }
    }

    void secondMatch(String id) throws InterruptedException {
        log.info("单据 {} 二阶段开始", id);
        Thread.sleep(5000);
        lastFinished.accumulateAndGet(System.nanoTime(), Math::max);
        log.info("单据 {} 二阶段结束", id);
        done.countDown();
    }
}

@Component
@ConditionalOnExpression("${demo.experiment:1} != 1")
class MatchConsumer {
    private final MatchDemo demo;

    MatchConsumer(MatchDemo demo) { this.demo = demo; }

    @RabbitListener(queues = "#{matchQueue.name}", concurrency = "#{${demo.experiment} == 4 ? 3 : 1}")
    public void consume(String id) throws InterruptedException {
        demo.secondMatch(id);
    }
}