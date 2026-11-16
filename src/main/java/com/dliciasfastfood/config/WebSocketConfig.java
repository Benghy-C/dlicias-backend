package com.dliciasfastfood.config;

import com.dliciasfastfood.services.PedidoRealtimeService;
import com.dliciasfastfood.security.TokenUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final PedidoRealtimeService pedidoRealtimeService;

    private final String[] frontendOrigins;
    private final TokenUtils tokens;

    public WebSocketConfig(PedidoRealtimeService pedidoRealtimeService, TokenUtils tokens,
            @org.springframework.beans.factory.annotation.Value("${app.frontend.allowed-origins}") String[] frontendOrigins) {
        this.pedidoRealtimeService = pedidoRealtimeService;
        this.frontendOrigins = frontendOrigins;
        this.tokens = tokens;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(pedidoRealtimeService, "/ws/pedidos")
                .addInterceptors(new HandshakeInterceptor() {
                    @Override
                    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                            WebSocketHandler handler, Map<String, Object> attributes) {
                        String header = request.getHeaders().getFirst("Sec-WebSocket-Protocol");
                        String[] protocols = header == null ? new String[0] : header.split(",\\s*");
                        var authentication = protocols.length == 2 && protocols[0].equals("dlicias-v1")
                                ? tokens.validarToken(protocols[1]) : null;
                        if (authentication == null || authentication.getAuthorities().isEmpty()) {
                            response.setStatusCode(HttpStatus.UNAUTHORIZED);
                            return false;
                        }
                        attributes.put("orderAuthentication", authentication);
                        return true;
                    }

                    @Override
                    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                            WebSocketHandler handler, Exception exception) {
                        // La autenticación se completa antes de negociar la conexión.
                    }
                })
                .setAllowedOrigins(frontendOrigins);
    }
}
