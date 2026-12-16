package com.fuzis.railbooking.orders.security;

import jakarta.servlet.DispatcherType;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.core.annotation.Order;

@Configuration
public class SecurityConfiguration {
    @Bean @Order(1) SecurityFilterChain internalSecurityFilterChain(HttpSecurity http,
            @Value("${ORDERS_CONDUCTOR_API_KEY:}") String conductorApiKey) throws Exception {
        RequestMatcher internalOrders = request -> request.getServletPath().startsWith("/internal/api/v1/orders/");
        http.securityMatcher(internalOrders)
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .addFilterBefore(new ConductorApiKeyFilter(conductorApiKey), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    @Bean @Order(2) SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.cors(org.springframework.security.config.Customizer.withDefaults())
            .csrf(csrf -> csrf.disable()).authorizeHttpRequests(auth -> auth
            // Let Spring render the original 4xx/5xx response on the container ERROR dispatch.
            // Otherwise /error falls through to the JWT-protected chain and masks a 404 as 401.
            .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
            // A few embedded/external servlet-container setups route the error controller
            // through /error without retaining the ERROR dispatcher type. Permit that
            // rendering endpoint explicitly so it cannot replace the original 404 with 401.
            .requestMatchers("/error", "/error/**").permitAll()
            .requestMatchers("/actuator/health", "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs.yaml").permitAll()
            .anyRequest().hasAuthority("ROLE_rb:ordersSrv:baseUse"))
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }
    @Bean JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter(); converter.setJwtGrantedAuthoritiesConverter(this::realmAuthorities); return converter;
    }
    private Collection<GrantedAuthority> realmAuthorities(Jwt jwt) {
        Map<String, Object> access = jwt.getClaim("realm_access");
        if (access == null || !(access.get("roles") instanceof List<?> roles)) return List.of();
        return roles.stream().filter(String.class::isInstance).map(String.class::cast)
            .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role)).toList();
    }
}
