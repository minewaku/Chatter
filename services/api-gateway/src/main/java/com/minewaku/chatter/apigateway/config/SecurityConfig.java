package com.minewaku.chatter.apigateway.config;

import com.minewaku.chatter.apigateway.config.properties.VaultJwtProperties;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    /** The only CORS check in the system: the services behind the gateway have CORS turned off. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(Arrays.stream(allowedOrigins).map(String::trim).toList());
        config.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(Arrays.asList("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * The gateway does not authenticate requests: every service validates the access token itself and decides which of its
     * endpoints are public, so there is no second allow-list to keep in step. The gateway's own actuator endpoints are not
     * reachable over HTTP.
     */
    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http, CorsConfigurationSource cors) {
        http.cors(corsSpec -> corsSpec.configurationSource(cors)).csrf(csrf -> csrf.disable())
                .authorizeExchange(ex -> ex.pathMatchers("/actuator/**").denyAll().anyExchange().permitAll());

        return http.build();
    }

    /** Used by the rate limiter to tell users apart; it never rejects a request. */
    @Bean
    public ReactiveJwtDecoder jwtDecoder(VaultJwtProperties jwtProperties) {
        try {
            String pem = jwtProperties.getPublicKey();
            String cleanPem = pem.replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");

            byte[] decoded = Base64.getDecoder().decode(cleanPem);
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
            RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(keySpec);

            return NimbusReactiveJwtDecoder.withPublicKey(publicKey).build();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load RSA public key for JwtDecoder", e);
        }
    }
}
