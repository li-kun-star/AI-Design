package com.aidesign.workspace;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WorkspaceWebSocketConfig implements WebSocketConfigurer {

    private final WorkspaceWebSocketHandler workspaceWebSocketHandler;

    public WorkspaceWebSocketConfig(WorkspaceWebSocketHandler workspaceWebSocketHandler) {
        this.workspaceWebSocketHandler = workspaceWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(workspaceWebSocketHandler, "/ws/sessions/{sessionId}")
                .setAllowedOriginPatterns("*");
    }
}
