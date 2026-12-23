package lab;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/order")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }

    // 不加注解，走默认锁策略
    @PostMapping("/save")
    public String save(@RequestParam(name="ms", defaultValue="1000") int ms) throws InterruptedException {
        return service.save(Math.max(0, Math.min(ms, 15000)));
    }

    @RepeatSubmit(mode=RepeatSubmit.Mode.WINDOW)
    @PostMapping("/window")
    public String window(@RequestParam(name="ms", defaultValue="1000") int ms) throws InterruptedException {
        return save(ms);
    }

    @RepeatSubmit(type=LimitType.NONE)
    @PostMapping("/none")
    public String none() throws InterruptedException { return save(500); }

    @RepeatSubmit(type=LimitType.URI_USER)
    @PostMapping("/user")
    public String user() throws InterruptedException { return save(500); }

    @RepeatSubmit(type=LimitType.URI_PARAM)
    @PostMapping("/param")
    public String param() throws InterruptedException { return save(500); }

    @RepeatSubmit(type=LimitType.URI)
    @PostMapping("/uri")
    public String uri() throws InterruptedException { return save(500); }
}
