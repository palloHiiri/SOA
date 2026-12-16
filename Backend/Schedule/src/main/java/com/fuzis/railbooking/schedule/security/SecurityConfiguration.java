package com.fuzis.railbooking.schedule.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
      .cors(org.springframework.security.config.Customizer.withDefaults())
      .csrf(csrf -> csrf.disable())
      .authorizeHttpRequests(auth ->
        auth
          .requestMatchers(
            "/actuator/health",
            "/actuator/health/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/v3/api-docs.yaml"
          )
          .permitAll()
          .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR)
          .permitAll()
          .requestMatchers(HttpMethod.GET, "/api/v1/schedule/**")
          .hasAuthority("ROLE_rb:ticketsSrv:baseUse")
          .anyRequest()
          .hasAuthority("ROLE_rb:scheduleSrv:admin")
      )
      .oauth2ResourceServer(oauth ->
        oauth.jwt(jwt ->
          jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())
        )
      );
    return http.build();
  }

  @Bean
  JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(this::realmAuthorities);
    return converter;
  }

  private Collection<GrantedAuthority> realmAuthorities(Jwt jwt) {
    Map<String, Object> realmAccess = jwt.getClaim("realm_access");
    if (
      realmAccess == null ||
      !(realmAccess.get("roles") instanceof List<?> roles)
    ) {
      return List.of();
    }
    return roles
      .stream()
      .filter(String.class::isInstance)
      .map(String.class::cast)
      .map(
        role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role)
      )
      .toList();
  }
}
