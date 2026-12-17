package com.example.product_service.config;

import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class MaintenanceFilter extends OncePerRequestFilter {
    private final boolean enabled;
    public MaintenanceFilter(@Value("${app.maintenance:false}") boolean enabled) { this.enabled = enabled; }
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (req.getMethod().equals("GET") && req.getRequestURI().equals("/api/maintenance")) {
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"maintenance\":" + enabled + "}"); return;
        }
        if (enabled && !java.util.Set.of("GET", "HEAD", "OPTIONS").contains(req.getMethod())) {
            res.setStatus(503); res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"message\":\"Đang bảo trì chuyển kho, vui lòng thử lại sau\"}"); return;
        }
        chain.doFilter(req, res);
    }
}
