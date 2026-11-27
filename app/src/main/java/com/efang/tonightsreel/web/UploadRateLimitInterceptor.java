package com.efang.tonightsreel.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.OptionalLong;

/*
    Runs after routing, on the handler Spring actually chose, so path tricks like
    /api/members;x=1 or /api/%6Dembers can't skip it the way a URL string check could
 */
@Component
public class UploadRateLimitInterceptor implements HandlerInterceptor {

    private final UploadRateLimiter limiter;

    public UploadRateLimitInterceptor(UploadRateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!(handler instanceof HandlerMethod method) || !method.hasMethodAnnotation(RateLimitedUpload.class)) {
            return true;
        }
        // getRemoteAddr is the real client once the host's proxy header is trusted (see application-prod.yaml)
        OptionalLong wait = limiter.acquire(request.getRemoteAddr());
        if (wait.isEmpty()) return true;

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(wait.getAsLong()));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.getWriter().write("""
                {"type":"about:blank","title":"Too Many Requests","status":429,\
                "detail":"Too many uploads from this address, try again later"}""");
        return false;
    }
}
