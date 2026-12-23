package lab;

import jakarta.servlet.http.*;
import org.redisson.api.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class RepeatSubmitInterceptor implements HandlerInterceptor {
    private final RedissonClient redis;
    private static final String HELD = "lab.heldLock";
    private static final Pattern ID = Pattern.compile("[a-zA-Z0-9_-]{1,40}");
    public RepeatSubmitInterceptor(RedissonClient redis) { this.redis = redis; }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod method)) return true;
        RepeatSubmit rule = method.getMethodAnnotation(RepeatSubmit.class);
        String user = req.getHeader("X-User");
        String month = req.getParameter("month");
        if ((user != null && !ID.matcher(user).matches()) || month == null ||
                !month.matches("[0-9]{4}(0[1-9]|1[0-2])")) {
            res.sendError(400, "invalid user or month");
            return false;
        }
        LimitType type = rule == null ? (user == null ? LimitType.URI : LimitType.URI_USER_PARAM) : rule.type();
        if (type == LimitType.NONE) return true;
        if (user == null && (type == LimitType.URI_USER || type == LimitType.URI_USER_PARAM)) {
            res.sendError(400, "X-User required");
            return false;
        }

        // X-User 仅模拟身份。唯一业务参数为 month，耗时与追踪标签不参与去重。
        String key = "lab:" + req.getRequestURI() + switch(type) {
            case URI -> "";
            case URI_PARAM -> ":" + month;
            case URI_USER -> ":" + user;
            case URI_USER_PARAM -> ":" + user + ":" + month;
            default -> throw new IllegalStateException();
        };
        boolean accepted;
        if (rule != null && rule.mode() == RepeatSubmit.Mode.WINDOW) {
            RBucket<String> marker = redis.getBucket(key);
            accepted = marker.setIfAbsent("1", java.time.Duration.ofMillis(rule.unit().toMillis(rule.value())));
        } else {
            RLock lock = redis.getLock(key);
            accepted = lock.tryLock(0, -1, TimeUnit.MILLISECONDS);
            if (accepted) req.setAttribute(HELD, lock);
        }
        System.out.printf("%s %s %s%n", type, key, accepted ? "PASS" : "BLOCK");
        if (!accepted) {
            res.setStatus(429);
            res.getWriter().write("duplicate");
        }
        return accepted;
    }

    // 仅用于同步 MVC。在发起加锁的请求线程结束处理时释放。
    @Override
    public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object handler, Exception ex) {
        if (req.getAttribute(HELD) instanceof RLock lock) lock.unlock();
    }
}
