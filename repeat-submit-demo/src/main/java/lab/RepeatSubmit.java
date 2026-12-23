package lab;
import java.lang.annotation.*;
import java.util.concurrent.TimeUnit;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RepeatSubmit {
    enum Mode { LOCK, WINDOW }
    Mode mode() default Mode.LOCK;
    LimitType type() default LimitType.URI_USER_PARAM;
    // 本 Demo 仅固定窗口使用时间参数。
    int value() default 5;
    TimeUnit unit() default TimeUnit.SECONDS;
}
