package com.safeway.tech.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@Profile("!test")
public class SecurityConfig {

    @Value("${jwt.public.key:}")
    private String publicKeyLocation;

    @Value("${auth.v2.service-token.client-id:safeway-core}")
    private String serviceClientId;

    @Value("${spring.h2.console.enabled:false}")
    private boolean h2ConsoleEnabled;

    @Value("${safeway.docs.public:false}")
    private boolean publicDocsEnabled;

    @Value("${safeway.cors.allowed-origins:"
            + "http://localhost:5173,http://localhost:4173,http://localhost:3000,"
            + "http://localhost:8081,http://localhost:8082,http://localhost:8083,http://localhost:19006,"
            + "http://127.0.0.1:8081,http://127.0.0.1:8082,http://127.0.0.1:19006}")
    private List<String> allowedOrigins;

    private InputStream loadInputStream(String location) throws IOException {
        if (location.startsWith("classpath:")) {
            String path = location.substring("classpath:".length());
            return new ClassPathResource(path).getInputStream();
        }
        return new FileInputStream(location);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> {
                    if (h2ConsoleEnabled) {
                        auth.requestMatchers("/h2-console/**").permitAll();
                    } else {
                        auth.requestMatchers("/h2-console/**").denyAll();
                    }

                    if (publicDocsEnabled) {
                        auth.requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll();
                    } else {
                        auth.requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/v3/api-docs.yaml").authenticated();
                    }

                    auth.requestMatchers(
                            "/auth/v2/login",
                            "/auth/v2/refresh",
                            "/auth/v2/logout",
                            "/auth/v2/register",
                            "/auth/v2/forgot-password",
                            "/auth/v2/reset-password",
                            "/auth/v2/token/service",
                            "/auth/login",
                            "/auth/refresh",
                            "/auth/logout",
                            "/auth/register",
                            "/auth/forgot-password",
                            "/auth/reset-password",
                            "/auth/token/service"
                    ).permitAll()
                            .requestMatchers("/guardian-invitations/public/**").permitAll()
                            .requestMatchers("/guardian-portal/**").hasRole("GUARDIAN")
                            .requestMatchers("/students/ativos").hasAnyRole("DRIVER", "SERVICE")
                            .requestMatchers(
                                    "/transports/**",
                                    "/schools/**",
                                    "/students/**",
                                    "/guardians/**",
                                    "/guardian-invitations/**",
                                    "/routes/**",
                                    "/attendances/**"
                            ).hasRole("DRIVER")
                            .requestMatchers("/users/feign/**").hasAnyRole("DRIVER", "GUARDIAN", "ADMIN", "SERVICE")
                            .requestMatchers("/users/me/**").hasAnyRole("DRIVER", "GUARDIAN", "ADMIN")
                            .anyRequest().authenticated();
                })
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin))
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        return http.build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(this::extractAuthorities);
        return converter;
    }

    Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        if ("service".equals(jwt.getClaimAsString("tokenType"))) {
            if (serviceClientId.equals(jwt.getSubject())) {
                authorities.add(new SimpleGrantedAuthority("ROLE_SERVICE"));
            }
            return authorities;
        }

        String role = jwt.getClaimAsString("role");
        if (role != null && !role.isBlank()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.trim().toUpperCase()));
        }
        return authorities;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        return request -> {
            var cors = new CorsConfiguration();
            cors.setAllowedOrigins(allowedOrigins);
            cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
            cors.setAllowedHeaders(List.of("*"));
            cors.setExposedHeaders(List.of("Authorization"));
            cors.setAllowCredentials(true);
            cors.setMaxAge(3600L);
            return cors;
        };
    }

    @Bean
    public JwtDecoder jwtDecoder() throws IOException {
        if (publicKeyLocation == null || publicKeyLocation.isBlank()) {
            throw new IllegalStateException("jwt.public.key deve ser configurada para validar tokens JWT");
        }

        try (InputStream publicKeyStream = loadInputStream(publicKeyLocation)) {
            RSAPublicKey publicKey = RsaKeyConverters.x509().convert(publicKeyStream);
            return NimbusJwtDecoder.withPublicKey(publicKey).build();
        }
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

