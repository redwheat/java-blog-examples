package lab;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;

public class HttpExperiment {
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<String> rows = new ArrayList<>();
    private String base;
    private OrderService service;

    public static void main(String[] args) throws Exception {
        new HttpExperiment().run(args);
    }

    void run(String[] args) throws Exception {
        try (var ctx = (ServletWebServerApplicationContext) SpringApplication.run(Application.class,
                "--server.address=127.0.0.1","--server.port=0","--logging.level.root=WARN","--spring.main.banner-mode=off")) {
            base = "http://127.0.0.1:" + ctx.getWebServer().getPort() + "/order/";
            service = ctx.getBean(OrderService.class);
            String choice = args.length > 0 ? args[0] : System.getenv().getOrDefault("DEMO_CASE", "all");
            if ("rules".equals(choice)) {
                checkRules();
            } else {
                if (!choice.matches("all|[1-6]")) throw new IllegalArgumentException("请选择 1～6 或 all");
                // 第一对：业务未结束，5 秒标记也未过期
                experiment(choice, 1, "window", 10000, 2000, 429);
                experiment(choice, 2, "save",   10000, 2000, 429);
                // 第二对：业务未结束，但已经超过 5 秒
                experiment(choice, 3, "window", 10000, 6000, 200);
                experiment(choice, 4, "save",   10000, 6000, 429);
                // 第三对：业务已结束，但还没到 5 秒
                experiment(choice, 5, "window", 100, 1000, 429);
                experiment(choice, 6, "save",   100, 1000, 200);
            }
            System.out.println("\n===== 本次实测汇总 =====");
            rows.forEach(System.out::println);
        }
    }

    void experiment(String choice, int id, String path, int work, int delay, int expected) throws Exception {
        if (!choice.equals("all") && !choice.equals(String.valueOf(id))) return;
        String strategy = path.equals("window") ? "固定窗口 5 秒" : "Redisson 执行锁";
        String user = "pair" + (id + 1) / 2;
        pair("实验 " + id + " | " + strategy, path, work, delay, user, user, "202601", expected);
    }

    void checkRules() throws Exception {
        pair("显式关闭","none",500,100,"u","u","202601",200);
        pair("不同用户","save",500,100,"u","v","202601",200);
        pair("不同月份","save",500,100,"u","u","202602",200);
        pair("只看用户","user",500,100,"u","u","202602",429);
        pair("只看月份","param",500,100,"u","v","202601",429);
        pair("只看地址","uri",500,100,"u","v","202602",429);
        pair("匿名默认","save",500,100,null,null,"202602",429);
    }

    HttpRequest request(String path, int work, String user, String month) {
        var builder = HttpRequest.newBuilder(URI.create(base + path + "?month=" + month + "&ms=" + work))
            .timeout(Duration.ofSeconds(25)).POST(HttpRequest.BodyPublishers.noBody());
        if (user != null) builder.header("X-User",user);
        return builder.build();
    }

    void pair(String label, String route, int work, int delay, String u1, String u2,
              String month2, int expected) throws Exception {
        service.reset();
        System.out.println("\n--- " + label + " /order/" + route + " ---");
        System.out.printf("业务耗时 %d ms，计划在第 %d ms 再次提交%n", work, delay);
        var first = client.sendAsync(request(route,work,u1,"202601"),HttpResponse.BodyHandlers.ofString());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while(service.firstStart == 0) {
            if (first.isDone() || System.nanoTime() > deadline) throw new IllegalStateException("首次请求未进入业务");
            Thread.sleep(2);
        }
        long start = service.firstStart;
        long left = start + TimeUnit.MILLISECONDS.toNanos(delay) - System.nanoTime();
        if (left > 0) TimeUnit.NANOSECONDS.sleep(left);
        long at = TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
        int b = client.send(request(route,work,u2,month2),HttpResponse.BodyHandlers.ofString()).statusCode();
        int a = first.get().statusCode();
        String row = String.format("%s | 业务 %d ms | 第 %d ms 重试 | HTTP %d → %d | %s | 执行 %d 次 | 峰值并发 %d",
                label, work, at, a, b, b == 429 ? "拦截" : b == 200 ? "放行" : "异常", service.count.get(), service.peak.get());
        System.out.println(row);
        rows.add(row);
        if (a!=200 || b!=expected || service.count.get()!=(expected==200?2:1)
                || service.peak.get()!=(expected==200 && delay<work?2:1)) throw new AssertionError(row);
    }
}
