package com.minewaku.chatter.apigateway.route;

import com.minewaku.chatter.apigateway.filter.RequestThrottlingFilter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AuthenticationRoute {

    @Bean
    RouteLocator authenticationRouteLocator(RouteLocatorBuilder builder, RequestThrottlingFilter requestThrottlingFilter) {

        return builder.routes()
                // IDENTITY-ACCESS
                .route("auth",
                        r -> r.path("/api/v*/auth/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://IDENTITY-ACCESS"))
                .route("user",
                        r -> r.path("/api/v*/users/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://IDENTITY-ACCESS"))
                .route("session",
                        r -> r.path("/api/v*/sessions/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://IDENTITY-ACCESS"))

                // PROFILE
                .route("profile",
                        r -> r.path("/api/v*/profiles/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://PROFILE"))

                // MESSSAGE
                .route("message websocket", r -> r.path("/api/v*/ws/guilds/**").uri("lb:ws://MESSAGE"))
                .route("message websocket", r -> r.path("/api/v*/ws/channels/**").uri("lb:ws://MESSAGE"))
                .route("attachment webhook", r -> r.path("/api/v*/webhooks/cloudinary/attachments/**").uri("lb://MESSAGE"))
                .route("guild icon webhook", r -> r.path("/api/v*/webhooks/cloudinary/guild-icons/**").uri("lb://MESSAGE"))
                .route("guild", r -> r.path("/api/v*/guilds/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://MESSAGE"))
                .route("invite", r -> r.path("/api/v*/invites/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://MESSAGE"))
                .route("channel", r -> r.path("/api/v*/channels/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://MESSAGE"))
                .route("attachment", r -> r.path("/api/v*/attachments/**").filters(f -> f.filter(requestThrottlingFilter.apply(new RequestThrottlingFilter.Config()))).uri("lb://MESSAGE"))
                .build();
    }
}
