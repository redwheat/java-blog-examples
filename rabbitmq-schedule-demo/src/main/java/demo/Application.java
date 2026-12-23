package demo;

import org.springframework.amqp.core.Queue;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Application {
    public static void main(String[] args) throws Exception {
        try (var context = SpringApplication.run(Application.class, args)) {
            context.getBean(MatchDemo.class).runExperiment();
        }
    }

    @Bean
    @ConditionalOnExpression("${demo.experiment:1} != 1")
    Queue matchQueue() {
        // 每次运行独占一个队列，关闭连接自动删除，避免上一次的消息干扰实验。
        return new Queue("demo.match.stage2." + java.util.UUID.randomUUID(), false, true, true);
    }
}