package lab;
import org.springframework.stereotype.Service;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class OrderService {
    final AtomicInteger active = new AtomicInteger(), count = new AtomicInteger(), peak = new AtomicInteger();
    volatile long firstStart;
    void reset() {
        if (active.get()!=0) throw new IllegalStateException("still running");
        count.set(0);
        peak.set(0);
        firstStart = 0;
    }
    public String save(int ms) throws InterruptedException {
        int id = count.incrementAndGet();
        int n = active.incrementAndGet();
        peak.accumulateAndGet(n, Math::max);
        if (id == 1) firstStart = System.nanoTime();
        System.out.printf("业务 #%d 进入，并发=%d，线程=%s%n",id,n,Thread.currentThread().getName());
        try {
            Thread.sleep(ms);
            return "saved " + id;
        } finally {
            System.out.printf("业务 #%d 完成，剩余=%d%n",id,active.decrementAndGet());
        }
    }
}
