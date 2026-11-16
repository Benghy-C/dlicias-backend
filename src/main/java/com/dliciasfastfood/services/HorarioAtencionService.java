package com.dliciasfastfood.services;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Horario de atención del local. Se usa para mostrar "Abierto / Cerrado" en la carta
 * y para no aceptar pedidos web cuando el local está cerrado.
 * Admite horarios que cruzan la medianoche (por ejemplo 18:00 a 00:00 o 18:00 a 02:00).
 */
@Service
public class HorarioAtencionService {

    /**
     * abierto: según el horario real. aceptaPedidos: si la web deja pedir ahora
     * (con la validación apagada, en pruebas, siempre deja pedir aunque el local esté cerrado).
     */
    public record Estado(boolean abierto, boolean aceptaPedidos, boolean validado, String apertura, String cierre, String mensaje) {
    }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-PE"));

    private final LocalTime apertura;
    private final LocalTime cierre;
    private final ZoneId zona;
    private final boolean validar;

    public HorarioAtencionService(
            @Value("${app.horario.apertura:18:00}") String apertura,
            @Value("${app.horario.cierre:00:00}") String cierre,
            @Value("${app.horario.zona:America/Lima}") String zona,
            @Value("${app.horario.validar:true}") boolean validar) {
        this.apertura = LocalTime.parse(apertura);
        this.cierre = LocalTime.parse(cierre);
        this.zona = ZoneId.of(zona);
        this.validar = validar;
    }

    public Estado estado() {
        return estado(LocalDateTime.now(zona).toLocalTime());
    }

    Estado estado(LocalTime ahora) {
        boolean dentro = cierre.isAfter(apertura)
                ? !ahora.isBefore(apertura) && ahora.isBefore(cierre)
                // El horario cruza la medianoche.
                : !ahora.isBefore(apertura) || ahora.isBefore(cierre);
        String mensaje = dentro
                ? "Abierto ahora · hasta las " + texto(cierre)
                : "Cerrado · abrimos a las " + texto(apertura);
        return new Estado(dentro, dentro || !validar, validar, texto(apertura), texto(cierre), mensaje);
    }

    public boolean aceptaPedidos() {
        return estado().aceptaPedidos();
    }

    private static String texto(LocalTime hora) {
        return HORA.format(hora);
    }
}
