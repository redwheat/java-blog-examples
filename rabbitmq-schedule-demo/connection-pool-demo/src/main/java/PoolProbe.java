import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.*;
import java.util.*;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.*;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;

public class PoolProbe {
    static void get(CloseableHttpClient client, String url) throws Exception {
        try (var r = client.execute(new HttpGet(url))) {
            if (r.getStatusLine().getStatusCode()!=204) throw new IllegalStateException(url);
        }
    }
    static void test(int n, boolean separate) throws Exception {
        var arrived = new CountDownLatch(n);
        var workers = Executors.newFixedThreadPool(8);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.setExecutor(workers);
        server.createContext("/", e -> {
            try {
                if (e.getRequestURI().getPath().equals("/slow")) {
                    arrived.countDown();
                    Thread.sleep(5000);
                }
                e.getResponseHeaders().set("Connection","close"); e.sendResponseHeaders(204,-1);
            } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            finally { e.close(); }
        });
        server.start();
        String url="http://127.0.0.1:"+server.getAddress().getPort();
        var pool=new PoolingHttpClientConnectionManager();
        pool.setMaxTotal(3);
        pool.setDefaultMaxPerRoute(3);
        try(var shared=HttpClients.custom().disableAutomaticRetries().setConnectionManager(pool).build();
            var other=HttpClients.custom().disableAutomaticRetries().build()) {
            get(shared,url+"/fast");
            get(other,url+"/fast");
            var tasks=new ArrayList<Future<Void>>();
            for(int i=0;i<n;i++) tasks.add(workers.submit(()->{get(shared,url+"/slow");return null;}));
            if(!arrived.await(3,TimeUnit.SECONDS)) throw new IllegalStateException();
            int leased=pool.getTotalStats().getLeased();
            long t=System.nanoTime();
            var fast=workers.submit(()->{get(separate?other:shared,url+"/fast");return System.nanoTime();});
            Thread.sleep(200);
            int pending=pool.getTotalStats().getPending();
            System.out.printf("slow=%d separate=%s leased=%d pending=%d fast=%.2f ms%n",
                n,separate,leased,pending,(fast.get(8,TimeUnit.SECONDS)-t)/1e6);
            for(var task:tasks) task.get();
        } finally {server.stop(0);workers.shutdownNow();}
    }
    public static void main(String[] args) throws Exception {
        test(0,false);test(1,false);test(3,false);test(3,true);
    }
}
