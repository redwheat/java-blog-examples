package lab;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.*;

@SpringBootApplication
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, "--server.address=127.0.0.1","--server.port=18081");
        System.out.println("http://127.0.0.1:18081/order/save?month=202601  (POST)");
    }

    @Bean(destroyMethod="shutdown")
    RedissonClient redis() {
        String port = System.getenv().getOrDefault("DEMO_PORT", "16379");
        Config c = new Config();
        c.setCodec(StringCodec.INSTANCE);
        c.useSingleServer().setAddress("redis://127.0.0.1:" + port)
            .setPassword(System.getenv("DEMO_PASSWORD")).setConnectionMinimumIdleSize(1).setConnectionPoolSize(6);
        return Redisson.create(c);
    }

    @Bean
    WebMvcConfigurer mvc(RedissonClient redis) {
        return new WebMvcConfigurer() {
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(new RepeatSubmitInterceptor(redis)).addPathPatterns("/order/**");
            }
        };
    }
}
