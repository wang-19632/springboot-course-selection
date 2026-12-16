package com.example.booking.aspect;


import com.example.booking.annotation.OpLog;
import com.example.booking.entity.OperationLog;
import com.example.booking.service.OperationLogService;
import com.example.booking.util.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 切面类
 */

@Aspect
@Component
@Slf4j
public class OpLogAspect {

    private static final int DETAIL_MAX = 500;  // detail 字段的最大长度，防止日志表被大参数撑爆
    @Autowired
    private OperationLogService operationLogService;
    @Autowired
    private ObjectMapper objectMapper;      // Jackson，用来把入参序列化成 JSON

    /**
     * 环绕通知，记录动作、参数、结果、耗时
     *
     * @param pjp
     * @param opLog
     * @return
     */
    @Around("@annotation(opLog)")           //环绕通知，作用范围为加了这个注解的
    public Object around(ProceedingJoinPoint pjp, OpLog opLog) throws Throwable {
        //1.记录开始时间
        long start = System.currentTimeMillis();
        boolean success = true;
        try {
            // 2. 放行，调用真正的业务方法，返回值原样透传
            return pjp.proceed();
        } catch (Throwable e) {
            // 3. 标记失败
            success = false;
            log.error("程序出错", e);
            throw e;              // 吞掉 = @Transactional 判不到异常，不回滚
        } finally {
//            4. 成功失败都记日志，耗时 = 当前时间 - start
            saveQuietly(pjp, opLog, success, (int) (System.currentTimeMillis() - start));
        }


    }

    /**
     * 组装日志记录
     *
     * @param pjp
     * @param opLog
     * @param success
     * @param costMs
     */
    private void saveQuietly(ProceedingJoinPoint pjp, OpLog opLog, boolean success, int costMs) {
        OperationLog record = new OperationLog();
        record.setUserId(currentUserId());              //从请求上下文取登录用户
        record.setUsername(currentUsername());          //登录名：从同一个 token 里取，不再多查一次库
        record.setAction(opLog.value());                // 注解里写的动作名，如"用户下单"，@OpLog("用户下单")
        record.setMethod(pjp.getSignature().getDeclaringType().getSimpleName()
                + "-" + pjp.getSignature().getName());      //类名+方法名
        record.setDetail(buildDetail(pjp.getArgs()));
        record.setSuccess(success ? 1 : 0);
        record.setCostMs(costMs);
        record.setTraceId(MDC.get("traceId"));      //与 logging 框架里的 traceId 关联，便于和日志文件对账
        operationLogService.record(record);
    }


    /**
     * 从请求上下文取登录用户
     *
     * @return
     */
    private Long currentUserId() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return null;
        }
        //SCOPE_REQUEST : 当前这一次 HTTP 请求
        //SCOPE_GLOBAL_SESSION : 全局 Session
        Object value = attrs.getAttribute("userId", RequestAttributes.SCOPE_REQUEST);
        return value instanceof Long id ? id : null;  // 强约束：只认 Long，存的是 String/Integer 就返回 null
    }

    /**
     * 从请求头的 token 里取登录名。
     * 拦截器已经验过签，这里解析失败只可能是日志线程没有请求上下文，返回 null 即可，
     * 不能再查一次 user 表——审计日志不值得为每个写操作多一次 SQL。
     */
    private String currentUsername() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return null;
        }
        String authorization = servletAttrs.getRequest().getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return JwtUtil.getUsername(authorization.substring(7));
    }

    /**
     * 参数转字符串，过滤password、截断500字符
     *
     * @param args
     * @return
     */
    private String buildDetail(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        String raw;
        try {
            raw = objectMapper.writeValueAsString(args);
        } catch (Exception e) {
            return "参数序列化失败";
        }
        //密码字段必须脱敏，长度必须截断，否则日志表会被撑爆
        raw = raw.replaceAll("(?i)\"(password)\"\\s*:\\s*\"[^\"]*\"", "\"password\" :\"***\"");  //忽略大小写，吧password变为***
        return raw.length() > DETAIL_MAX ? raw.substring(0, DETAIL_MAX) : raw;
    }


}
