package com.fuzis.railbooking.orders.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

public class ConductorApiKeyFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(ConductorApiKeyFilter.class);
    private final byte[] expected;
    public ConductorApiKeyFilter(String key) { expected = key.getBytes(StandardCharsets.UTF_8); }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) { return false; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        boolean internal = request.getServletPath().startsWith("/internal/api/v1/orders/");
        if (!internal) {
            chain.doFilter(request, response);
            return;
        }
        byte[] supplied = String.valueOf(request.getHeader("X-Conductor-Internal-Key")).getBytes(StandardCharsets.UTF_8);
        if (expected.length == 0 || !MessageDigest.isEqual(expected, supplied)) { response.sendError(401); return; }
        log.info("Orders internal API key accepted: servletPath={}", request.getServletPath());
        chain.doFilter(request, response);
    }
}
