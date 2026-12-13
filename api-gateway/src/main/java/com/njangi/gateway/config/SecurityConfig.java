package com.njangi.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${njangi.jwt.secret}")
    private String jwtSecret;

    @Value("${njangi.cors.allow-origins:http://localhost:4200,http://localhost:8100,http://localhost:4000,http://127.0.0.1:4000}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                // Seuls les blasons de groupe et les vitrines publiques sont consultables sans JWT ;
                // les preuves de reçus Cash (/api/v1/paiements/preuves/**) exigent désormais un JWT valide (F-23e).
                .requestMatchers(HttpMethod.GET, "/api/v1/groupes/*/blason", "/api/v1/groupes/vitrine/**").permitAll()
                .requestMatchers(
                    "/api/v1/auth/inscrire",
                    "/api/v1/auth/login",
                    "/api/v1/auth/connexion",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/deconnexion",
                    "/api/v1/auth/logout",
                    "/api/v1/auth/otp/**",
                    "/api/v1/auth/mot-de-passe/**",
                    "/api/v1/auth/social/login",
                    "/api/v1/auth/social/connexion",
                    "/api/v1/auth/social/config",
                    "/api/v1/auth/sso/config",
                    "/api/v1/auth/valider",
                    "/api/v1/auth/valider-token",
                    "/api/v1/paiements/webhooks/**",
                    "/api/v1/notifications/whatsapp/webhook",
                    "/actuator/health",
                    "/actuator/info"
                ).permitAll()
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
            .build();
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        SecretKey key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
