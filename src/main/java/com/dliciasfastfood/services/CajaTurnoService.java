package com.dliciasfastfood.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobros registrados en caja y cierre de caja (arqueo).
 * Cada cobro queda en el turno abierto hasta que el cajero cierra la caja; el cierre guarda los totales,
 * el efectivo esperado (fondo inicial + cobros en efectivo), el efectivo contado y la diferencia.
 */
@Service
public class CajaTurnoService {

    private static final Logger LOG = LoggerFactory.getLogger(CajaTurnoService.class);

    /** Métodos de pago de caja: id de tipo_pago → clave usada por el frontend. */
    private static final Map<Integer, String> METODOS = Map.of(1, "EFECTIVO", 2, "TARJETA", 3, "YAPE", 4, "PLIN");

    public record Cobro(int id, int idPedido, String codigo, String cliente, String metodo, BigDecimal monto,
            String comprobante, String comprobanteUrl, String usuario, Instant fecha, boolean cerrado) {
    }

    public record Resumen(int cantidad, BigDecimal total, Map<String, BigDecimal> porMetodo, Instant desde) {
    }

    public record Jornada(LocalDate fecha, List<Cobro> cobros, Resumen turno) {
    }

    public record Cierre(int id, String usuario, Instant desde, Instant hasta, int cantidad, BigDecimal total,
            Map<String, BigDecimal> porMetodo, BigDecimal fondoInicial, BigDecimal efectivoEsperado,
            BigDecimal efectivoContado, BigDecimal diferencia, String nota) {
    }

    private final JdbcTemplate jdbc;
    private final NumeroDelDiaService numeroDelDia;

    public CajaTurnoService(JdbcTemplate jdbc, NumeroDelDiaService numeroDelDia) {
        this.jdbc = jdbc;
        this.numeroDelDia = numeroDelDia;
    }

    /**
     * Registra el cobro de un pedido en el turno abierto. Un pedido se cobra una sola vez:
     * si ya estaba registrado, no se duplica.
     */
    public void registrarCobro(int idPedido, Integer idTipoPago, BigDecimal monto, String comprobante,
            String comprobanteUrl, String usuario) {
        int metodo = idTipoPago != null && METODOS.containsKey(idTipoPago) ? idTipoPago : 1;
        try {
            jdbc.update("""
                    INSERT INTO cobro_caja (id_pedido, id_tipopago, monto, comprobante, comprobante_url, usuario, fecha_operacion)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (id_pedido) DO NOTHING
                    """, idPedido, metodo, monto.setScale(2, RoundingMode.HALF_UP), comprobante, comprobanteUrl,
                    usuario, numeroDelDia.jornadaActual());
        } catch (RuntimeException e) {
            // El comprobante ya se emitió: un fallo aquí no debe deshacer el cobro.
            LOG.warn("No se pudo registrar el cobro del pedido {} en caja ({}).", idPedido, e.getMessage());
        }
    }

    /** Cobros de la jornada (más recientes primero) y resumen del turno abierto. */
    public Jornada jornada() {
        LocalDate fecha = numeroDelDia.jornadaActual();
        List<Cobro> cobros = jdbc.query("""
                SELECT c.id_cobro, c.id_pedido, p.numero_dia, cl.id_cliente, cl.nombre, cl.apellido,
                       c.id_tipopago, c.monto, c.comprobante, c.comprobante_url, c.usuario, c.fecha, c.id_cierre
                FROM cobro_caja c
                JOIN pedido p ON p.id_pedido = c.id_pedido
                JOIN cliente cl ON cl.id_cliente = p.id_cliente
                WHERE c.fecha_operacion = ? OR c.id_cierre IS NULL
                ORDER BY c.fecha DESC
                """, (rs, i) -> {
            int idCliente = rs.getInt("id_cliente");
            String nombre = idCliente == 1 ? "Clientes varios"
                    : (nulo(rs.getString("nombre")) + " " + nulo(rs.getString("apellido"))).trim();
            Integer numero = (Integer) rs.getObject("numero_dia");
            return new Cobro(rs.getInt("id_cobro"), rs.getInt("id_pedido"),
                    numero != null ? NumeroDelDiaService.formatear(numero) : String.valueOf(rs.getInt("id_pedido")),
                    nombre.isEmpty() ? "Clientes varios" : nombre,
                    METODOS.getOrDefault(rs.getInt("id_tipopago"), "EFECTIVO"),
                    rs.getBigDecimal("monto"), rs.getString("comprobante"), rs.getString("comprobante_url"),
                    rs.getString("usuario"), rs.getTimestamp("fecha").toInstant(), rs.getObject("id_cierre") != null);
        }, fecha);
        return new Jornada(fecha, cobros, resumen(cobros.stream().filter(c -> !c.cerrado()).toList()));
    }

    private static Resumen resumen(List<Cobro> cobros) {
        Map<String, BigDecimal> porMetodo = metodosEnCero();
        BigDecimal total = BigDecimal.ZERO;
        Instant desde = null;
        for (Cobro c : cobros) {
            porMetodo.merge(c.metodo(), c.monto(), BigDecimal::add);
            total = total.add(c.monto());
            if (desde == null || c.fecha().isBefore(desde)) desde = c.fecha();
        }
        return new Resumen(cobros.size(), total, porMetodo, desde);
    }

    private static Map<String, BigDecimal> metodosEnCero() {
        Map<String, BigDecimal> mapa = new LinkedHashMap<>();
        for (String m : List.of("EFECTIVO", "TARJETA", "YAPE", "PLIN")) mapa.put(m, BigDecimal.ZERO);
        return mapa;
    }

    /**
     * Cierra el turno: guarda los totales de los cobros abiertos y el arqueo del efectivo,
     * y deja esos cobros asociados al cierre.
     */
    @Transactional
    public Cierre cerrar(BigDecimal fondoInicial, BigDecimal efectivoContado, String nota, String usuario) {
        if (efectivoContado == null || efectivoContado.signum() < 0) {
            throw new IllegalArgumentException("Ingresa el efectivo que contaste en caja.");
        }
        BigDecimal fondo = fondoInicial == null ? BigDecimal.ZERO : fondoInicial;
        if (fondo.signum() < 0) throw new IllegalArgumentException("El fondo inicial no puede ser negativo.");

        // Bloquea los cobros abiertos para que dos cierres simultáneos no tomen los mismos.
        List<Map<String, Object>> abiertos = jdbc.queryForList(
                "SELECT id_cobro, id_tipopago, monto, fecha FROM cobro_caja WHERE id_cierre IS NULL FOR UPDATE");
        Map<String, BigDecimal> porMetodo = metodosEnCero();
        BigDecimal total = BigDecimal.ZERO;
        Timestamp desde = null;
        for (Map<String, Object> fila : abiertos) {
            BigDecimal monto = (BigDecimal) fila.get("monto");
            porMetodo.merge(METODOS.getOrDefault(((Number) fila.get("id_tipopago")).intValue(), "EFECTIVO"), monto,
                    BigDecimal::add);
            total = total.add(monto);
            Timestamp fecha = (Timestamp) fila.get("fecha");
            if (desde == null || fecha.before(desde)) desde = fecha;
        }
        BigDecimal esperado = fondo.add(porMetodo.get("EFECTIVO"));
        BigDecimal contado = efectivoContado.setScale(2, RoundingMode.HALF_UP);
        BigDecimal diferencia = contado.subtract(esperado);
        String notaLimpia = nota == null || nota.isBlank() ? null
                : nota.trim().substring(0, Math.min(200, nota.trim().length()));

        Integer id = jdbc.queryForObject("""
                INSERT INTO cierre_caja (usuario, desde, cantidad, total, total_efectivo, total_tarjeta, total_yape,
                    total_plin, fondo_inicial, efectivo_contado, diferencia, nota)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id_cierre
                """, Integer.class, usuario == null ? "caja" : usuario, desde, abiertos.size(), total,
                porMetodo.get("EFECTIVO"), porMetodo.get("TARJETA"), porMetodo.get("YAPE"), porMetodo.get("PLIN"),
                fondo, contado, diferencia, notaLimpia);
        if (!abiertos.isEmpty()) {
            jdbc.update("UPDATE cobro_caja SET id_cierre = ? WHERE id_cierre IS NULL", id);
        }
        LOG.info("Cierre de caja {} por {}: {} cobros, total {}, diferencia {}.", id, usuario, abiertos.size(), total,
                diferencia);
        return cierres(1).get(0);
    }

    /** Cierres más recientes primero. */
    public List<Cierre> cierres(int limite) {
        return jdbc.query("""
                SELECT * FROM cierre_caja ORDER BY hasta DESC, id_cierre DESC LIMIT ?
                """, (rs, i) -> {
            Map<String, BigDecimal> porMetodo = new LinkedHashMap<>();
            porMetodo.put("EFECTIVO", rs.getBigDecimal("total_efectivo"));
            porMetodo.put("TARJETA", rs.getBigDecimal("total_tarjeta"));
            porMetodo.put("YAPE", rs.getBigDecimal("total_yape"));
            porMetodo.put("PLIN", rs.getBigDecimal("total_plin"));
            BigDecimal fondo = rs.getBigDecimal("fondo_inicial");
            Timestamp desde = rs.getTimestamp("desde");
            return new Cierre(rs.getInt("id_cierre"), rs.getString("usuario"),
                    desde == null ? null : desde.toInstant(), rs.getTimestamp("hasta").toInstant(),
                    rs.getInt("cantidad"), rs.getBigDecimal("total"), porMetodo, fondo,
                    fondo.add(rs.getBigDecimal("total_efectivo")), rs.getBigDecimal("efectivo_contado"),
                    rs.getBigDecimal("diferencia"), rs.getString("nota"));
        }, Math.max(1, Math.min(limite, 60)));
    }

    private static String nulo(String texto) {
        return texto == null ? "" : texto;
    }
}
