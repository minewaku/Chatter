package com.minewaku.chatter.identityaccess.infrastructure.security;

import com.minewaku.chatter.identityaccess.infrastructure.integration.redis.RedisKeyProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Stateless resource-server protection, adapted from the message service: tokens are validated by the framework
 * (see {@link JwtDecoderConfiguration}); there is no custom authentication filter.
 * CORS is off: the api-gateway is the only CORS check, and origins are judged there.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    private static final String HEALTH_ENDPOINTS = "/actuator/health/**";

    /**
     * {@code entryPoint} and {@code accessDeniedHandler} are optional: the presentation module supplies beans that
     * write the standard error body; without them the framework defaults apply.
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityProperties properties,
            ObjectProvider<AuthenticationEntryPoint> entryPoint,
            ObjectProvider<AccessDeniedHandler> accessDeniedHandler,
            ObjectProvider<StringRedisTemplate> redis,
            ObjectProvider<RedisKeyProperties> redisKeys,
            @Qualifier("sessionStoreBreaker") ObjectProvider<CircuitBreaker> sessionStoreBreaker)
            throws Exception {
        String[] publicEndpoints = properties.publicEndpoints().toArray(String[]::new);
        BearerTokenResolver bearerTokenResolver =
                new PublicEndpointBearerTokenResolver(ignoredBearerEndpoints(properties));

        http.cors(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.OPTIONS, "/**")
                        .permitAll()
                        .requestMatchers(HEALTH_ENDPOINTS)
                        .permitAll()
                        .requestMatchers(publicEndpoints)
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(oauth2 -> {
                    oauth2.jwt(Customizer.withDefaults()).bearerTokenResolver(bearerTokenResolver);
                    entryPoint.ifAvailable(oauth2::authenticationEntryPoint);
                    accessDeniedHandler.ifAvailable(oauth2::accessDeniedHandler);
                });

        StringRedisTemplate redisTemplate = redis.getIfAvailable();
        RedisKeyProperties keys = redisKeys.getIfAvailable();
        if (redisTemplate != null && keys != null) {
            AuthenticationEntryPoint rejection = entryPoint.getIfAvailable(BearerTokenAuthenticationEntryPoint::new);
            http.addFilterAfter(
                    new RevokedAccessTokenFilter(redisTemplate, keys, rejection, sessionStoreBreaker.getIfAvailable()),
                    BearerTokenAuthenticationFilter.class);
        }

        return http.build();
    }

    /** Public endpoints, health checks, and preflight requests never have their bearer token validated. */
    private static List<RequestMatcher> ignoredBearerEndpoints(SecurityProperties properties) {
        PathPatternRequestMatcher.Builder matchers = PathPatternRequestMatcher.withDefaults();
        List<RequestMatcher> ignored = new ArrayList<>();
        ignored.add(matchers.matcher(HttpMethod.OPTIONS, "/**"));
        ignored.add(matchers.matcher(HEALTH_ENDPOINTS));
        properties.publicEndpoints().forEach(pattern -> ignored.add(matchers.matcher(pattern)));
        return ignored;
    }
}
