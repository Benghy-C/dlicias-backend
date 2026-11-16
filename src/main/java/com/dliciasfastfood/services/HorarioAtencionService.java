package com.dliciasfastfood.services;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Horario de atención del local, administrable desde el panel: horario por día de la semana,
 * días especiales (feriados) y pausa de pedidos web. Se usa para el aviso "Abierto / Cerrado" de la carta
 * y para no aceptar pedidos web fuera de horario.
 */
@Service
public class HorarioAtencionService {

    public record DiaSemana(int dia, String nombre, boolean abierto, String apertura, String cierre) {
    }

    public record DiaEspecial(LocalDate fecha, boolean cerrado, String apertura, String cierre, String motivo) {
    }

    public record PausaConfig(boolean activa, boolean indefinida, Instant hasta, String motivo, String usuario) {
    }

    public record Configuracion(List<DiaSemana> dias, List<DiaEspecial> especiales, PausaConfig pausa,
            HorarioCalculo.Estado estado) {
    }

    /** Lo que se lee de la base; se guarda unos segundos porque cada visita a la carta consulta el horario. */
    private record Datos(Map<Integer, HorarioCalculo.Tramo> semana, Map<LocalDate, HorarioCalculo.Tramo> especiales,
            HorarioCalculo.Pausa pausa, Instant leido) {
    }

    private static final Duration VIGENCIA_CACHE = Duration.ofSeconds(15);
    private static final int MAX_MOTIVO_PAUSA = 140;
    private static final int MAX_MOTIVO_ESPECIAL = 120;

    private final JdbcTemplate jdbc;
    private final ZoneId zona;
    private final boolean validar;
    private volatile Datos cache;

    public HorarioAtencionService(JdbcTemplate jdbc,
            @Value("${app.horario.zona:America/Lima}") String zona,
            @Value("${app.horario.validar:true}") boolean validar) {
        this.jdbc = jdbc;
        this.zona = ZoneId.of(zona);
        this.validar = validar;
    }

    // ===== Estado para el cliente =====

    public HorarioCalculo.Estado estado() {
        Datos datos = datos();
        return HorarioCalculo.calcular(Instant.now(), zona, dia -> tramo(datos, dia), datos.pausa(), validar);
    }

    public boolean aceptaPedidos() {
        return estado().aceptaPedidos();
    }

    private static HorarioCalculo.Tramo tramo(Datos datos, LocalDate dia) {
        HorarioCalculo.Tramo especial = datos.especiales().get(dia);
        return especial != null ? especial : datos.semana().get(dia.getDayOfWeek().getValue());
    }

    private Datos datos() {
        Datos actual = cache;
        if (actual != null && actual.leido().plus(VIGENCIA_CACHE).isAfter(Instant.now())) {
            return actual;
        }
        Map<Integer, HorarioCalculo.Tramo> semana = new HashMap<>();
        jdbc.query("SELECT dia, abierto, apertura, cierre FROM horario_semana", rs -> {
            semana.put(rs.getInt("dia"), new HorarioCalculo.Tramo(rs.getBoolean("abierto"),
                    rs.getObject("apertura", LocalTime.class), rs.getObject("cierre", LocalTime.class)));
        });
        Map<LocalDate, HorarioCalculo.Tramo> especiales = new HashMap<>();
        jdbc.query("SELECT fecha, cerrado, apertura, cierre FROM horario_especial WHERE fecha >= ?", rs -> {
            boolean cerrado = rs.getBoolean("cerrado");
            especiales.put(rs.getObject("fecha", LocalDate.class), cerrado
                    ? new HorarioCalculo.Tramo(false, null, null)
                    : new HorarioCalculo.Tramo(true, rs.getObject("apertura", LocalTime.class),
                            rs.getObject("cierre", LocalTime.class)));
        }, LocalDate.now(zona).minusDays(1));
        HorarioCalculo.Pausa pausa = jdbc.query("SELECT activa, hasta, motivo FROM horario_pausa WHERE id = 1",
                rs -> rs.next()
                        ? new HorarioCalculo.Pausa(rs.getBoolean("activa"), instante(rs.getTimestamp("hasta")),
                                rs.getString("motivo"))
                        : null);
        Datos nuevos = new Datos(semana, especiales, pausa, Instant.now());
        cache = nuevos;
        return nuevos;
    }

    private void invalidar() {
        cache = null;
    }

    private static Instant instante(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    // ===== Configuración (administrador) =====

    public Configuracion configuracion() {
        List<DiaSemana> dias = jdbc.query("SELECT dia, abierto, apertura, cierre FROM horario_semana ORDER BY dia",
                (rs, i) -> new DiaSemana(rs.getInt("dia"),
                        HorarioCalculo.nombreDia(DayOfWeek.of(rs.getInt("dia"))),
                        rs.getBoolean("abierto"),
                        texto(rs.getObject("apertura", LocalTime.class)),
                        texto(rs.getObject("cierre", LocalTime.class))));
        List<DiaEspecial> especiales = jdbc.query(
                "SELECT fecha, cerrado, apertura, cierre, motivo FROM horario_especial WHERE fecha >= ? ORDER BY fecha",
                (rs, i) -> new DiaEspecial(rs.getObject("fecha", LocalDate.class), rs.getBoolean("cerrado"),
                        texto(rs.getObject("apertura", LocalTime.class)),
                        texto(rs.getObject("cierre", LocalTime.class)), rs.getString("motivo")),
                LocalDate.now(zona));
        PausaConfig pausa = jdbc.query("SELECT activa, hasta, motivo, usuario FROM horario_pausa WHERE id = 1",
                rs -> {
                    if (!rs.next()) return new PausaConfig(false, false, null, null, null);
                    Instant hasta = instante(rs.getTimestamp("hasta"));
                    boolean activa = rs.getBoolean("activa") && (hasta == null || hasta.isAfter(Instant.now()));
                    return new PausaConfig(activa, activa && hasta == null, activa ? hasta : null,
                            activa ? rs.getString("motivo") : null, activa ? rs.getString("usuario") : null);
                });
        invalidar();
        return new Configuracion(dias, especiales, pausa, estado());
    }

    @Transactional
    public void guardarSemana(List<DiaSemana> dias) {
        if (dias == null || dias.size() != 7) {
            throw new IllegalArgumentException("Envía el horario de los 7 días de la semana.");
        }
        for (DiaSemana dia : dias) {
            if (dia.dia() < 1 || dia.dia() > 7) throw new IllegalArgumentException("Día de la semana inválido.");
            LocalTime apertura = hora(dia.apertura(), "apertura");
            LocalTime cierre = hora(dia.cierre(), "cierre");
            if (dia.abierto() && apertura.equals(cierre)) {
                throw new IllegalArgumentException("El " + HorarioCalculo.nombreDia(DayOfWeek.of(dia.dia()))
                        + " la hora de apertura y la de cierre no pueden ser iguales.");
            }
            jdbc.update("""
                    INSERT INTO horario_semana (dia, abierto, apertura, cierre) VALUES (?, ?, ?, ?)
                    ON CONFLICT (dia) DO UPDATE SET abierto = EXCLUDED.abierto,
                        apertura = EXCLUDED.apertura, cierre = EXCLUDED.cierre
                    """, dia.dia(), dia.abierto(), apertura, cierre);
        }
        invalidar();
    }

    public void guardarEspecial(DiaEspecial especial) {
        if (especial == null || especial.fecha() == null) throw new IllegalArgumentException("Elige una fecha.");
        if (especial.fecha().isBefore(LocalDate.now(zona))) {
            throw new IllegalArgumentException("La fecha ya pasó.");
        }
        if (especial.fecha().isAfter(LocalDate.now(zona).plusYears(1))) {
            throw new IllegalArgumentException("Elige una fecha dentro del próximo año.");
        }
        LocalTime apertura = null;
        LocalTime cierre = null;
        if (!especial.cerrado()) {
            apertura = hora(especial.apertura(), "apertura");
            cierre = hora(especial.cierre(), "cierre");
            if (apertura.equals(cierre)) {
                throw new IllegalArgumentException("La hora de apertura y la de cierre no pueden ser iguales.");
            }
        }
        String motivo = recortar(especial.motivo(), MAX_MOTIVO_ESPECIAL);
        jdbc.update("""
                INSERT INTO horario_especial (fecha, cerrado, apertura, cierre, motivo) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (fecha) DO UPDATE SET cerrado = EXCLUDED.cerrado, apertura = EXCLUDED.apertura,
                    cierre = EXCLUDED.cierre, motivo = EXCLUDED.motivo
                """, especial.fecha(), especial.cerrado(), apertura, cierre, motivo);
        invalidar();
    }

    public void eliminarEspecial(LocalDate fecha) {
        jdbc.update("DELETE FROM horario_especial WHERE fecha = ?", fecha);
        invalidar();
    }

    /** minutos == null: pausa hasta reanudar a mano. */
    public void pausar(Integer minutos, String motivo, String usuario) {
        if (minutos != null && (minutos < 5 || minutos > 12 * 60)) {
            throw new IllegalArgumentException("La pausa debe durar entre 5 minutos y 12 horas.");
        }
        Timestamp hasta = minutos == null ? null : Timestamp.from(Instant.now().plus(Duration.ofMinutes(minutos)));
        jdbc.update("""
                INSERT INTO horario_pausa (id, activa, hasta, motivo, usuario, actualizado) VALUES (1, true, ?, ?, ?, now())
                ON CONFLICT (id) DO UPDATE SET activa = true, hasta = EXCLUDED.hasta, motivo = EXCLUDED.motivo,
                    usuario = EXCLUDED.usuario, actualizado = now()
                """, hasta, recortar(motivo, MAX_MOTIVO_PAUSA), recortar(usuario, 60));
        invalidar();
    }

    public void reanudar(String usuario) {
        jdbc.update("UPDATE horario_pausa SET activa = false, hasta = NULL, motivo = NULL, usuario = ?, "
                + "actualizado = now() WHERE id = 1", recortar(usuario, 60));
        invalidar();
    }

    private static LocalTime hora(String texto, String campo) {
        try {
            return LocalTime.parse(texto == null ? "" : texto.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La hora de " + campo + " no es válida.");
        }
    }

    private static String texto(LocalTime hora) {
        return hora == null ? null : hora.toString();
    }

    private static String recortar(String texto, int maximo) {
        if (texto == null || texto.isBlank()) return null;
        String limpio = texto.trim();
        return limpio.length() > maximo ? limpio.substring(0, maximo) : limpio;
    }
}
