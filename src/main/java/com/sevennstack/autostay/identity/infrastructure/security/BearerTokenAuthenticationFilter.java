package com.sevennstack.autostay.identity.infrastructure.security;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.identity.domain.exception.AuthenticationFailedException;
import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {
    private final AuthenticationUseCase authentication;

    public BearerTokenAuthenticationFilter(AuthenticationUseCase authentication) {
        this.authentication = authentication;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().equals(request.getContextPath() + "/api/auth/login");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null) {
            try {
                AuthenticatedUser user = authentication.authenticate(extractToken(header));
                var principal = new UsernamePasswordAuthenticationToken(user, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(principal);
                SecurityContextHolder.setContext(context);
            } catch (AuthenticationFailedException exception) {
                SecurityContextHolder.clearContext();
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                response.setContentType("application/json");
                response.getWriter().write("{\"code\":\"unauthorized\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    public static String extractToken(String header) {
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new AuthenticationFailedException();
        }
        String token = header.substring(7);
        if (!token.matches("[A-Za-z0-9_-]{43}")) {
            throw new AuthenticationFailedException();
        }
        return token;
    }
}
