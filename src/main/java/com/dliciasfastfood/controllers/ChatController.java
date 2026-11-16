package com.dliciasfastfood.controllers;

import com.dliciasfastfood.services.ChatService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private static final int LARGO_MAXIMO = 500;
    private static final int MENSAJES_DE_CONTEXTO = 8;

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/enviar")
    public Map<String, String> chatear(@RequestBody Map<String, Object> payload) {
        Object valor = payload.get("mensaje");
        String mensaje = valor instanceof String texto ? texto.trim() : "";
        if (mensaje.isEmpty()) {
            return Collections.singletonMap("respuesta", "Escríbeme tu consulta y con gusto te ayudo 🍗");
        }
        if (mensaje.length() > LARGO_MAXIMO) {
            mensaje = mensaje.substring(0, LARGO_MAXIMO);
        }

        // El cliente se toma del token, no del cuerpo de la petición:
        // así nadie puede consultar los pedidos de otra persona enviando un id ajeno.
        String respuestaIA = chatService.obtenerRespuestaIA(mensaje, leerHistorial(payload.get("historial")), clienteAutenticado());
        return Collections.singletonMap("respuesta", respuestaIA);
    }

    // Acepta solo turnos "user" y "assistant" con texto, recortados en cantidad y largo.
    // El historial lo envía el navegador: nunca puede reemplazar las reglas del sistema.
    private List<Map<String, String>> leerHistorial(Object valor) {
        List<Map<String, String>> historial = new ArrayList<>();
        if (!(valor instanceof List<?> lista)) {
            return historial;
        }
        for (Object item : lista.subList(Math.max(0, lista.size() - MENSAJES_DE_CONTEXTO), lista.size())) {
            if (item instanceof Map<?, ?> turno
                    && turno.get("rol") instanceof String rol
                    && ("user".equals(rol) || "assistant".equals(rol))
                    && turno.get("texto") instanceof String texto
                    && !texto.isBlank()) {
                String recortado = texto.length() > LARGO_MAXIMO ? texto.substring(0, LARGO_MAXIMO) : texto;
                historial.add(Map.of("role", rol, "content", recortado));
            }
        }
        return historial;
    }

    private Integer clienteAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities().stream().noneMatch(a -> "CLIENTE".equals(a.getAuthority()))) {
            return null;
        }
        return auth.getDetails() instanceof Integer id && id != 1 ? id : null;
    }
}
