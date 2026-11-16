package com.dliciasfastfood.services;

import com.dliciasfastfood.events.PedidoEvento;
import com.dliciasfastfood.entities.Pedido;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.SubProtocolCapable;
import org.springframework.security.core.Authentication;
import java.util.List;
import java.util.Locale;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PedidoRealtimeService extends TextWebSocketHandler implements SubProtocolCapable {

    private final Map<String, PedidoSubscription> subscriptions = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public List<String> getSubProtocols() {
        return List.of("dlicias-v1");
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        subscriptions.put(session.getId(), PedidoSubscription.from(session));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        subscriptions.remove(session.getId());
    }

    public void publicar(String tipo, Pedido pedido) {
        if (pedido == null || pedido.getId() == null) {
            return;
        }

        Integer estadoId = pedido.getEstado() != null ? pedido.getEstado().getId() : null;
        Integer clienteId = pedido.getCliente() != null ? pedido.getCliente().getId() : null;
        boolean pedidoLocal = clienteId != null && clienteId == 1;
        PedidoEvento evento = new PedidoEvento(tipo, pedido.getId(), estadoId, clienteId, pedidoLocal);
        evento.setCodigo(pedido.getCodigo());
        publicar(evento);
    }

    public void publicar(PedidoEvento evento) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enviar(evento);
                }
            });
            return;
        }

        enviar(evento);
    }

    private void enviar(PedidoEvento evento) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(evento);
        } catch (JacksonException e) {
            return;
        }

        subscriptions.values().forEach(subscription -> {
            if (subscription.matches(evento)) {
                enviar(subscription.session(), payload);
            }
        });
    }

    private void enviar(WebSocketSession session, String payload) {
        if (!session.isOpen()) {
            subscriptions.remove(session.getId());
            return;
        }

        try {
            session.sendMessage(new TextMessage(payload));
        } catch (IOException e) {
            subscriptions.remove(session.getId());
        }
    }

    private record PedidoSubscription(WebSocketSession session, String role, Integer clienteId) {

        static PedidoSubscription from(WebSocketSession session) {
            Authentication authentication = (Authentication) session.getAttributes().get("orderAuthentication");
            String role = authentication.getAuthorities().iterator().next().getAuthority().toLowerCase(Locale.ROOT);
            Integer clienteId = "cliente".equals(role) ? (Integer) authentication.getDetails() : null;
            return new PedidoSubscription(session, role, clienteId);
        }

        boolean matches(PedidoEvento evento) {
            return switch (role) {
                case "chef", "cajero" -> true;
                case "mesero" -> Boolean.TRUE.equals(evento.getPedidoLocal());
                case "delivery" -> !Boolean.TRUE.equals(evento.getPedidoLocal());
                case "cliente" -> clienteId != null && clienteId.equals(evento.getClienteId());
                case "administrador" -> true;
                default -> false;
            };
        }
    }
}
