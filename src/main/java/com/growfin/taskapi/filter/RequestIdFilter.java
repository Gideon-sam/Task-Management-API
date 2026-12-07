package com.growfin.taskapi.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Gives every request an id, so all log lines and the error response of one
 * request can be matched up.
 * <ul>
 *   <li>If the caller (or a load balancer) already sent an X-Request-Id header, we reuse it.</li>
 *   <li>Otherwise we generate a random UUID.</li>
 * </ul>
 * The id is put into the logging MDC ("Mapped Diagnostic Context", a per-thread
 * map the log pattern can print), and returned in the X-Request-Id response header.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE) // run before everything else so all logs have the id
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    /** Only accept short, simple ids from callers, so nobody can inject junk into our logs. */
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = request.getHeader(HEADER);
        if (requestId == null || !SAFE_ID.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString();
        }

        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // Tomcat reuses threads; without this, the next request on this
            // thread would log with our id.
            MDC.remove(MDC_KEY);
        }
    }
}
