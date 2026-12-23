package demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootApplication
@RestController
public class ExportApplication {
    public static void main(String[] args) {
        SpringApplication.run(ExportApplication.class, args);
    }

    final AtomicInteger active = new AtomicInteger();

    static synchronized void log(String message) {
        System.out.printf("%s [%-24s] %s%n", LocalTime.now().truncatedTo(ChronoUnit.MILLIS),
                Thread.currentThread().getName(), message);
    }

    @GetMapping("/export")
    public String export(@RequestParam(name="id", defaultValue="manual") String id)
            throws InterruptedException {
        log("export " + id + " 开始，正在执行 " + active.incrementAndGet());
        try {
            // 占住同步请求线程，不连接数据库，也不生成真实文件。
            Thread.sleep(10_000);
            return "done " + id;
        } finally {
            log("export " + id + " 方法结束，剩余 " + active.decrementAndGet());
        }
    }

    @GetMapping("/ping")
    public String ping() {
        log("进入 ping()，正在执行的导出数 " + active.get());
        return "ok";
    }
}
