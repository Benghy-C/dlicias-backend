package com.dliciasfastfood.services;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.function.Function;

/**
 * Cálculo puro del estado del local (sin base de datos), para poder probarlo con cualquier fecha y hora.
 * Un horario cuyo cierre es igual o anterior a la apertura termina al día siguiente (18:00 a 02:00).
 */
public final class HorarioCalculo {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", ES);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", ES);
    private static final int DIAS_A_BUSCAR = 21;

    private HorarioCalculo() {
    }

    /** Horario de un día concreto (ya resuelto: día especial o día de la semana). */
    public record Tramo(boolean abierto, LocalTime apertura, LocalTime cierre) {
        static final Tramo CERRADO = new Tramo(false, null, null);

        LocalDateTime inicio(LocalDate dia) {
            return dia.atTime(apertura);
        }

        LocalDateTime fin(LocalDate dia) {
            return cierre.isAfter(apertura) ? dia.atTime(cierre) : dia.plusDays(1).atTime(cierre);
        }
    }

    /** Pausa de pedidos web. hasta == null con activa == true: hasta reanudar a mano. */
    public record Pausa(boolean activa, Instant hasta, String motivo) {
        static final Pausa NINGUNA = new Pausa(false, null, null);

        boolean vigente(Instant ahora) {
            return activa && (hasta == null || hasta.isAfter(ahora));
        }
    }

    /**
     * abierto: según el horario. aceptaPedidos: si la web deja pedir ahora (con la validación apagada, en pruebas,
     * siempre deja pedir). detalle: texto para el aviso del cliente cuando no se puede pedir.
     */
    public record Estado(boolean abierto, boolean aceptaPedidos, boolean validado, String apertura, String cierre,
            String mensaje, boolean pausado, String motivoPausa, String pausaHasta, String proximaApertura,
            String detalle) {
    }

    public static Estado calcular(Instant instante, ZoneId zona, Function<LocalDate, Tramo> tramoDe, Pausa pausa,
            boolean validar) {
        LocalDateTime ahora = LocalDateTime.ofInstant(instante, zona);
        LocalDate hoy = ahora.toLocalDate();

        // ¿Estamos dentro de un horario? Se revisa ayer (por si cruzó la medianoche) y hoy.
        LocalDateTime finActual = null;
        Tramo tramoActual = null;
        for (LocalDate dia : new LocalDate[] { hoy.minusDays(1), hoy }) {
            Tramo tramo = tramoDe.apply(dia);
            if (tramo != null && tramo.abierto()
                    && !ahora.isBefore(tramo.inicio(dia)) && ahora.isBefore(tramo.fin(dia))) {
                finActual = tramo.fin(dia);
                tramoActual = tramo;
            }
        }
        boolean abierto = tramoActual != null;

        // Próxima apertura (después de ahora).
        LocalDateTime proxima = null;
        Tramo tramoProximo = null;
        for (int i = 0; i <= DIAS_A_BUSCAR && proxima == null; i++) {
            LocalDate dia = hoy.plusDays(i);
            Tramo tramo = tramoDe.apply(dia);
            if (tramo != null && tramo.abierto() && tramo.inicio(dia).isAfter(ahora)) {
                proxima = tramo.inicio(dia);
                tramoProximo = tramo;
            }
        }

        Pausa p = pausa == null ? Pausa.NINGUNA : pausa;
        // La pausa es una decisión del administrador: se respeta siempre, también con la validación
        // de horario apagada (modo pruebas). Solo se ignora si el local ya está cerrado por horario.
        boolean pausado = p.vigente(instante) && (abierto || !validar);
        // La pausa dura como máximo 12 horas: basta con la hora ("a las 7:30 p. m.").
        String pausaHasta = pausado && p.hasta() != null
                ? "a las " + hora(LocalDateTime.ofInstant(p.hasta(), zona).toLocalTime()) : null;
        String motivo = pausado && p.motivo() != null && !p.motivo().isBlank() ? p.motivo().trim() : null;

        String textoProxima = proxima == null ? null : cuando(proxima, hoy);
        Tramo referencia = abierto ? tramoActual : tramoProximo;
        String apertura = referencia == null ? "" : hora(referencia.apertura());
        String cierre = referencia == null ? "" : hora(referencia.cierre());

        String mensaje;
        String detalle;
        if (pausado) {
            mensaje = "Pedidos web en pausa";
            detalle = (motivo != null ? quitarPunto(motivo) + ". " : "Pausamos los pedidos web por un momento. ")
                    + (pausaHasta != null ? oracion("Volvemos a recibir pedidos " + pausaHasta) : "Volvemos pronto.");
        } else if (abierto) {
            mensaje = "Abierto ahora · hasta las " + hora(finActual.toLocalTime());
            detalle = "";
        } else {
            mensaje = textoProxima != null ? "Cerrado · abrimos " + textoProxima : "Cerrado por ahora";
            detalle = textoProxima != null
                    ? oracion("Abrimos " + textoProxima)
                    : "Por ahora no tenemos un horario de apertura programado.";
        }

        boolean aceptaPedidos = !pausado && (abierto || !validar);
        return new Estado(abierto, aceptaPedidos, validar, apertura, cierre, mensaje, pausado, motivo,
                pausaHasta, textoProxima, detalle);
    }

    /** "hoy a las 6:00 p. m.", "mañana a las …", "el lunes a las …", "el 25 de diciembre a las …". */
    static String cuando(LocalDateTime momento, LocalDate hoy) {
        LocalDate dia = momento.toLocalDate();
        long dias = java.time.temporal.ChronoUnit.DAYS.between(hoy, dia);
        String hora = "a las " + hora(momento.toLocalTime());
        if (dias == 0) return "hoy " + hora;
        if (dias == 1) return "mañana " + hora;
        if (dias > 1 && dias < 7) return "el " + nombreDia(dia.getDayOfWeek()) + " " + hora;
        return "el " + FECHA.format(dia) + " " + hora;
    }

    public static String nombreDia(DayOfWeek dia) {
        return dia.getDisplayName(TextStyle.FULL, ES);
    }

    static String hora(LocalTime hora) {
        return hora == null ? "" : HORA.format(hora);
    }

    /** Agrega el punto final si falta (las horas ya terminan en "p. m."). */
    private static String oracion(String texto) {
        return texto.endsWith(".") ? texto : texto + ".";
    }

    private static String quitarPunto(String texto) {
        return texto.endsWith(".") ? texto.substring(0, texto.length() - 1) : texto;
    }
}
