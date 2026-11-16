package com.dliciasfastfood.repositories;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

import com.dliciasfastfood.entities.Pedido;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.id = :id")
    Optional<Pedido> findByIdForUpdate(@Param("id") Integer id);

    List<Pedido> findByClienteIdOrderByFechaPedidoDesc(Integer idCliente);

    Optional<Pedido> findFirstByCliente_IdAndNumeroPedidoCliente(Integer idCliente, Integer numeroPedidoCliente);

    Optional<Pedido> findFirstByFechaOperacionAndNumeroDia(java.time.LocalDate fechaOperacion, Integer numeroDia);

    Optional<Pedido> findFirstByCliente_IdAndNumeroDiaOrderByFechaPedidoDesc(Integer idCliente, Integer numeroDia);

    @Query("""
                SELECT
                    p.id AS id,
                    p.numeroPedidoCliente AS numeroPedidoCliente,
                    p.fechaPedido AS fechaPedido,
                    p.totalPedido AS totalPedido,
                    e.id AS estadoId,
                    e.nombre AS estadoNombre,
                    d.id AS detalleId,
                    d.cantidad AS cantidad,
                    d.subtotal AS subtotal,
                    d.detalleExtra AS detalleExtra,
                    pr.id AS productoId,
                    pr.nombre AS productoNombre
                FROM Pedido p
                JOIN p.estado e
                LEFT JOIN p.detalles d
                LEFT JOIN d.producto pr
                WHERE p.cliente.id = :idCliente
                AND NOT EXISTS (
                    SELECT 1 FROM Pago pago
                    WHERE pago.pedido = p
                    AND pago.codigoAutorizacion = 'PENDIENTE_NIUBIZ'
                )
                ORDER BY p.fechaPedido DESC, p.id DESC, d.id ASC
            """)
    List<HistorialPedidoRow> findHistorialVisibleRowsByClienteId(@Param("idCliente") Integer idCliente);

    interface HistorialPedidoRow {
        Integer getId();

        Integer getNumeroPedidoCliente();

        LocalDateTime getFechaPedido();

        Double getTotalPedido();

        Integer getEstadoId();

        String getEstadoNombre();

        Integer getDetalleId();

        Integer getCantidad();

        Double getSubtotal();

        String getDetalleExtra();

        Integer getProductoId();

        String getProductoNombre();
    }

    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE Pedido p SET p.comprobanteNumero = :numero, p.comprobanteUrl = :url WHERE p.id = :idPedido")
    int guardarComprobante(@Param("idPedido") Integer idPedido, @Param("numero") String numero, @Param("url") String url);

    /** Datos de entrega, pago y comprobante de cada pedido del cliente, para "Mis pedidos". */
    @Query("""
                SELECT
                    p.id AS id,
                    p.numeroDia AS numeroDia,
                    p.direccionEntrega AS direccionEntrega,
                    p.referenciaEntrega AS referenciaEntrega,
                    p.latitudEntrega AS latitudEntrega,
                    p.longitudEntrega AS longitudEntrega,
                    p.comprobanteNumero AS comprobanteNumero,
                    p.comprobanteUrl AS comprobanteUrl,
                    p.rucFactura AS rucFactura,
                    p.razonSocialFactura AS razonSocialFactura,
                    p.direccionFactura AS direccionFactura,
                    tp.nombreTipoPago AS metodoPago,
                    tc.nombreTipoComprobante AS tipoComprobante
                FROM Pedido p
                LEFT JOIN p.pagos pa
                LEFT JOIN pa.tipoPago tp
                LEFT JOIN pa.tipoComprobante tc
                WHERE p.cliente.id = :idCliente
                ORDER BY p.fechaPedido DESC, p.id DESC
            """)
    List<PedidoExtraRow> findExtrasByClienteId(@Param("idCliente") Integer idCliente);

    interface PedidoExtraRow {
        Integer getId();

        Integer getNumeroDia();

        String getDireccionEntrega();

        String getReferenciaEntrega();

        Double getLatitudEntrega();

        Double getLongitudEntrega();

        String getComprobanteNumero();

        String getComprobanteUrl();

        String getRucFactura();

        String getRazonSocialFactura();

        String getDireccionFactura();

        String getMetodoPago();

        String getTipoComprobante();
    }

    int countByClienteId(Integer idCliente);

    // Lista a todos los pedidos
    List<Pedido> findAll();

    List<Pedido> findByEmpleadoIdEmpleadoOrderByFechaPedidoDesc(Integer idEmpleado);

    @Query("""
            select p from Pedido p where p.estado.id in :idsEstado
            and not exists (select 1 from Pago pago where pago.pedido = p
                            and pago.codigoAutorizacion = 'PENDIENTE_NIUBIZ')
            order by p.fechaPedido desc
            """)
    List<Pedido> findPedidosParaChef(Collection<Integer> idsEstado);

    List<Pedido> findByCliente_IdAndEstado_IdNotInOrderByFechaPedidoDesc(Integer idCliente,
            Collection<Integer> idsEstado);

    List<Pedido> findByCliente_IdNotAndEstado_IdInOrderByFechaPedidoDesc(Integer idCliente,
            Collection<Integer> idsEstado);

    Optional<Pedido> findById(Integer idPedido);

    // Graficos
    @Query("""
                SELECT p FROM Pedido p
                JOIN p.estado e
                WHERE e.id = 5
                AND p.fechaPedido BETWEEN :inicio AND :fin
                ORDER BY p.fechaPedido DESC
            """)
    List<Pedido> findAllCompletado(@Param("inicio") LocalDateTime inicio, @Param("fin") LocalDateTime fin);

    public interface GananciaProducto {
        String getProducto();

        Double getTotalGanancia();
    }

    // Ventas por Producto
    @Query("""
                SELECT pr.nombre AS producto, SUM(dp.precioUnitario * dp.cantidad) AS totalGanancia
                FROM Pedido p
                JOIN p.detalles dp
                JOIN dp.producto pr
                WHERE p.estado.id = 5
                AND p.fechaPedido BETWEEN :inicio AND :fin
                GROUP BY pr.nombre
                ORDER BY SUM(dp.precioUnitario * dp.cantidad) desc
            """)
    List<GananciaProducto> gananciasPorProducto(@Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);

    // Productos mas Vendidos
    public interface ProMasVent {
        String getProducto();

        Double getCantidad();
    }

    @Query("""
                SELECT pr.nombre AS producto, SUM(dp.cantidad) AS cantidad
                FROM Pedido p
                JOIN p.detalles dp
                JOIN dp.producto pr
                WHERE p.estado.id = 5
                AND p.fechaPedido BETWEEN :inicio AND :fin
                GROUP BY pr.nombre
            """)
    List<ProMasVent> productosMasVendidos(Pageable pageable, @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);

    // Comparacion de Ventas Mensuales
    @Query("""
                SELECT DAY(p.fechaPedido), SUM(dp.precioUnitario * dp.cantidad)
                FROM Pedido p
                JOIN p.detalles dp
                WHERE p.estado.id = 5
                AND MONTH( p.fechaPedido) = :mes
                AND YEAR( p.fechaPedido) = :anio
                GROUP BY DAY(p.fechaPedido)
                ORDER BY DAY(p.fechaPedido)
            """)
    List<Object[]> comparacionVentasMensuales(@Param("mes") int mes, @Param("anio") int anio);

    @Query("""
            select distinct year(p.fechaPedido) as anio, month(p.fechaPedido) as mes
            from Pedido p
            where p.estado.id = 5
            order by anio, mes asc
            """)
    List<Object[]> mesAnio();

    @Query("SELECT MAX(p.numeroPedidoCliente) FROM Pedido p WHERE p.cliente.id = :idCliente")
    Integer findMaxNumeroPedidoByClienteId(Integer idCliente);

}
