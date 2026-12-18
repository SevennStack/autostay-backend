package com.sevennstack.autostay.identity.infrastructure.security;

import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import jakarta.servlet.DispatcherType;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            AuthenticationUseCase authentication, CorsConfigurationSource corsConfigurationSource,
            Environment environment) throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigurationSource))
                // Tokens are accepted only in Authorization, never ambient cookies.
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    // The initial REQUEST is authenticated normally. Async completion must not restart
                    // authentication after SSE has already sent its session-ended event and closed.
                    auth.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll();
                    if (environment.acceptsProfiles(Profiles.of("local"))) {
                        auth.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll();
                    }
                    // The WebSocket handshake carries no bearer header; the channel authenticates its first message.
                    auth.requestMatchers(HttpMethod.GET, "/ws/housekeeping", "/ws/kitchen").permitAll()
                            .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                            .requestMatchers("/api/admin/**").hasRole("ADMINISTRATOR")
                            .requestMatchers(HttpMethod.GET, "/api/catalog/products")
                                .hasAnyRole("ADMINISTRATOR", "RECEPTIONIST", "KITCHEN")
                            .requestMatchers(HttpMethod.GET, "/api/orders").hasAnyRole("RECEPTIONIST", "KITCHEN")
                            .requestMatchers(HttpMethod.POST, "/api/orders").hasRole("RECEPTIONIST")
                            .requestMatchers("/api/orders/**", "/api/stays/*/orders").hasRole("RECEPTIONIST")
                            .requestMatchers(HttpMethod.POST, "/api/stays/*/check-out").hasRole("RECEPTIONIST")
                            .requestMatchers("/api/kitchen/**").hasRole("KITCHEN")
                            .requestMatchers(HttpMethod.GET, "/api/cleaning-tasks/mine", "/api/fault-reports/mine", "/api/housekeeping/rooms")
                                .hasRole("HOUSEKEEPER")
                            .requestMatchers(HttpMethod.POST, "/api/cleaning-tasks/*/start", "/api/cleaning-tasks/*/complete", "/api/fault-reports")
                                .hasRole("HOUSEKEEPER")
                            .requestMatchers(HttpMethod.GET, "/api/cleaning-tasks", "/api/fault-reports", "/api/housekeepers")
                                .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/audit-log", "/api/reports/**")
                                .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/cleaning-tasks/*/assignee", "/api/fault-reports/*/status")
                                .hasRole("MANAGER")
                            .requestMatchers(HttpMethod.GET, "/api/rooms/events").hasAnyRole("MANAGER", "RECEPTIONIST")
                            .requestMatchers(HttpMethod.GET, "/api/payment-methods")
                                .hasAnyRole("ADMINISTRATOR", "MANAGER", "RECEPTIONIST")
                            .requestMatchers(HttpMethod.GET, "/api/rooms", "/api/branches", "/api/room-types")
                                .hasAnyRole("ADMINISTRATOR", "MANAGER", "RECEPTIONIST")
                            .anyRequest().authenticated();
                })
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            response.setContentType("application/json");
                            response.getWriter().write("{\"code\":\"unauthorized\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"code\":\"forbidden\"}");
                        }))
                // Not a servlet bean: register this filter only in the security chain.
                .addFilterBefore(new BearerTokenAuthenticationFilter(authentication),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.security.allowed-origins}") String origins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::trim)
                .filter(origin -> !origin.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
