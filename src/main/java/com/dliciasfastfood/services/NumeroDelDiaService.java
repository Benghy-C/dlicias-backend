package com.dliciasfastfood.services;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Número de pedido del día (#001, #002…), compartido por el cliente y el personal.
 * La jornada empieza a las 6:00 a. m. (hora de Lima): los pedidos de madrugada cuentan en la noche anterior.
 */
@Service
public class NumeroDelDiaService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final int HORAS_DE_DESFASE = 6;

    private final JdbcTemplate jdbc;

    public NumeroDelDiaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Jornada a la que pertenece un momento dado. */
    public static LocalDate jornada(LocalDateTime momento) {
        return momento.minusHours(HORAS_DE_DESFASE).toLocalDate();
    }

    public LocalDate jornadaActual() {
        return jornada(LocalDateTime.now(LIMA));
    }

    /** Reserva el siguiente número de la jornada de forma atómica (sin repetidos aunque lleguen dos pedidos a la vez). */
    public int siguiente(LocalDate jornada) {
        Integer numero = jdbc.queryForObject(
                "INSERT INTO contador_diario (fecha, ultimo) VALUES (?, 1) "
                        + "ON CONFLICT (fecha) DO UPDATE SET ultimo = contador_diario.ultimo + 1 RETURNING ultimo",
                Integer.class, jornada);
        return numero == null ? 1 : numero;
    }

    /** Formato visible: 3 dígitos (#007). */
    public static String formatear(Integer numero) {
        return numero == null ? "" : String.format("%03d", numero);
    }
}
