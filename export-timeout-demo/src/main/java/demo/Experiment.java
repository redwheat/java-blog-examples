package demo;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.boot.web.embedded.tomcat.TomcatWebServer;
import static demo.ExportApplication.log;

public class Experiment {
    private static String base;
    private static final List<String> summary = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        for (int threads : new int[]{2, 3}) {
            try (var ctx = (ServletWebServerApplicationContext) SpringApplication.run(
                    ExportApplication.class, "--server.port=0", "--server.address=127.0.0.1",
                    "--server.tomcat.threads.max=" + threads)) {
                var server = (TomcatWebServer) ctx.getWebServer();
                base = "http://127.0.0.1:" + server.getPort();
                log(base + " Tomcat maxThreads=" +
                        server.getTomcat().getConnector().getProperty("maxThreads"));
                get("/ping", 15000); // 预热
                if (threads == 2) {
                    measure("2 线程 / 基线");
                    runGroup("2 线程 / 只导出一次", false);
                }
                runGroup(threads + " 线程 / 超时后立即重试", true);
            }
        }
        System.out.println("\n=== /ping 客户端耗时 ===");
        summary.forEach(System.out::println);
    }

    private static void runGroup(String label, boolean retry) throws Exception {
        log("----- " + label + " -----");
        long start = System.nanoTime();
        var client = new Thread(() -> {
            try {
                if (timedOut("A") && retry) timedOut("B");
            } catch (Exception ex) {
                log("实验异常，此组结果无效 " + ex);
            }
        }, "export-client");
        client.start();
        waitUntil(start, 4000);
        measure(label);
        client.join();
        waitUntil(start, retry ? 14000 : 11000); // 等待后台方法退出
    }

    private static void waitUntil(long start, long ms) throws InterruptedException {
        Thread.sleep(Math.max(0, ms - (System.nanoTime() - start) / 1_000_000));
    }

    private static boolean timedOut(String id) throws Exception {
        log("客户端发起导出 " + id);
        try {
            get("/export?id=" + id, 3000);
            log("导出 " + id + " 未超时，请检查实验条件");
            return false;
        } catch (SocketTimeoutException ex) {
            log("客户端等待 " + id + " 超时，关闭连接");
            return true;
        }
    }

    private static void measure(String label) throws Exception {
        log("客户端发出 /ping");
        long start = System.nanoTime();
        String answer = get("/ping", 15000);
        long ms = (System.nanoTime() - start) / 1_000_000;
        String line = label + "  " + answer + "  " + ms + " ms";
        log(line);
        summary.add(line);
    }

    private static String get(String path, int timeout) throws Exception {
        var conn = (HttpURLConnection) new URL(base + path).openConnection(Proxy.NO_PROXY);
        conn.setRequestProperty("Connection", "close");
        conn.setReadTimeout(timeout);
        conn.setConnectTimeout(2000);
        try (var stream = conn.getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            conn.disconnect();
        }
    }
}
