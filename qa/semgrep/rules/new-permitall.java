package qa;

class Security {
    void configure(Auth auth) {
        // ruleid: autostay.new-permitall
        auth.requestMatchers(HttpMethod.GET, "/api/reports/public").permitAll();
        // ruleid: autostay.new-permitall
        auth.requestMatchers("/actuator/**").permitAll();
        // ok: autostay.new-permitall
        auth.requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll();
        // ok: autostay.new-permitall
        auth.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll();
        // ok: autostay.new-permitall
        auth.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll();
    }
}
