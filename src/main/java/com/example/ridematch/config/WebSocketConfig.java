package com.example.ridematch.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket configuration.
 *
 * Connection flow:
 *  1. Client opens WebSocket at ws://localhost:8080/ws (or SockJS fallback)
 *  2. Client subscribes to /topic/ride/match/{riderId} to receive match results.
 *  3. Client sends ride requests to /app/ride/request
 *  4. Client sends location updates to /app/driver/location
 *
 * Message routing:
 *  /app/**  → @MessageMapping methods in @Controller classes (application logic)
 *  /topic/** → Simple in-process broker (fan-out to subscribers)
 *
 * Production note: replace the simple broker with a full broker relay
 * (e.g. RabbitMQ/ActiveMQ STOMP plugin) for multi-instance deployment.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")  // restrict in production
                .withSockJS();                   // SockJS fallback for non-WS browsers
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Prefix for messages handled by @MessageMapping controllers
        registry.setApplicationDestinationPrefixes("/app");

        // Simple broker for /topic/** (broadcasts) and /queue/** (point-to-point)
        registry.enableSimpleBroker("/topic", "/queue");
    }
}
