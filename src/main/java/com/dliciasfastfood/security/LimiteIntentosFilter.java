package com.dliciasfastfood.security;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Límite de intentos por IP para inicios de sesión, códigos de recuperación y consultas de correo/documento.
 * Frena a quien intente adivinar contraseñas o códigos, o revisar en masa qué correos están registrados.
 * Guarda los contadores en memoria (el backend corre en una sola instancia).
 */
public class LimiteIntentosFilter extends OncePerRequestFilter {

    /** soloFallos: cuenta solo las respuestas de error (contraseña o código incorrecto). */
    private record Regla(String metodo, String prefijo, int maximo, Duration ventana, boolean soloFallos) {
        boolean aplica(HttpServletRequest request) {
            return metodo.equalsIgnoreCase(request.getMethod()) && request.getRequestURI().startsWith(prefijo);
        }
    }

    private static final List<Regla> REGLAS = List.of(
            new Regla("POST", "/clientes/login", 5, Duration.ofMinutes(15), true),
            new Regla("POST", "/empleados/login", 5, Duration.ofMinutes(15), true),
            new Regla("POST", "/clientes/eliminar-cuenta", 5, Duration.ofMinutes(15), true),
            new Regla("POST", "/api/auth/recuperar-contrasena", 5, Duration.ofMinutes(15), false),
            new Regla("POST", "/api/auth/validar-codigo", 10, Duration.ofMinutes(15), true),
            new Regla("POST", "/api/auth/cambiar-contrasena", 10, Duration.ofMinutes(15), true),
            new Regla("GET", "/clientes/existe/", 30, Duration.ofMinutes(10), false),
            new Regla("GET", "/clientes/documento/existe/", 30, Duration.ofMinutes(10), false),
            new Regla("GET", "/clientes/validar-documento/", 30, Duration.ofMinutes(10), false));

    private final Map<String, Deque<Long>> registros = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return REGLAS.stream().noneMatch(regla -> regla.aplica(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Regla regla = REGLAS.stream().filter(r -> r.aplica(request)).findFirst().orElseThrow();
        String clave = regla.prefijo() + "|" + ipCliente(request);
        long ahora = System.currentTimeMillis();
        long desde = ahora - regla.ventana().toMillis();

        Deque<Long> intentos = registros.computeIfAbsent(clave, k -> new ArrayDeque<>());
        long esperaMs;
        synchronized (intentos) {
            while (!intentos.isEmpty() && intentos.peekFirst() < desde) {
                intentos.pollFirst();
            }
            esperaMs = intentos.size() >= regla.maximo() ? intentos.peekFirst() + regla.ventana().toMillis() - ahora : 0;
        }
        if (esperaMs > 0) {
            long minutos = Math.max(1, (esperaMs + 59_999) / 60_000);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(esperaMs / 1000));
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"mensaje\":\"Demasiados intentos. Intenta de nuevo en " + minutos
                    + (minutos == 1 ? " minuto." : " minutos.") + "\"}");
            return;
        }

        chain.doFilter(request, response);

        int estado = response.getStatus();
        if (!regla.soloFallos() || estado == 400 || estado == 401 || estado == 403 || estado == 404) {
            synchronized (intentos) {
                intentos.addLast(ahora);
            }
        }
        if (registros.size() > 20_000) {
            registros.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty() || e.getValue().peekLast() < ahora - Duration.ofHours(1).toMillis();
                }
            });
        }
    }

    /** Railway pone la IP real del cliente en X-Forwarded-For. */
    private static String ipCliente(HttpServletRequest request) {
        String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) {
            return reenviada.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
