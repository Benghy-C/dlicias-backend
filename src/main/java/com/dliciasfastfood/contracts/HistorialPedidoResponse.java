package com.dliciasfastfood.contracts;

import java.time.LocalDateTime;
import java.util.List;

public class HistorialPedidoResponse {

    private final Integer id;
    private final Integer numeroPedidoCliente;
    private final LocalDateTime fechaPedido;
    private final Double totalPedido;
    private final EstadoResponse estado;
    private final List<DetalleResponse> detalles;

    public HistorialPedidoResponse(Integer id, Integer numeroPedidoCliente, LocalDateTime fechaPedido,
            Double totalPedido, EstadoResponse estado, List<DetalleResponse> detalles) {
        this.id = id;
        this.numeroPedidoCliente = numeroPedidoCliente;
        this.fechaPedido = fechaPedido;
        this.totalPedido = totalPedido;
        this.estado = estado;
        this.detalles = detalles;
    }

    public Integer getId() {
        return id;
    }

    public Integer getNumeroPedidoCliente() {
        return numeroPedidoCliente;
    }

    public LocalDateTime getFechaPedido() {
        return fechaPedido;
    }

    public Double getTotalPedido() {
        return totalPedido;
    }

    public EstadoResponse getEstado() {
        return estado;
    }

    public List<DetalleResponse> getDetalles() {
        return detalles;
    }

    // Número del día (#057), el mismo que ve el personal.
    private Integer numeroDia;

    public Integer getNumeroDia() {
        return numeroDia;
    }

    public void setNumeroDia(Integer numeroDia) {
        this.numeroDia = numeroDia;
    }

    /** Número visible del pedido ("057"); en pedidos antiguos sin número del día usa el número del cliente. */
    public String getCodigo() {
        return numeroDia != null ? String.format("%03d", numeroDia) : String.valueOf(numeroPedidoCliente);
    }

    // Datos de entrega, pago y comprobante (se completan después de armar el pedido).
    private String direccionEntrega;
    private String referenciaEntrega;
    private String metodoPago;
    private String tipoComprobante;
    private String comprobanteNumero;
    private String comprobanteUrl;

    public HistorialPedidoResponse conExtras(String direccionEntrega, String referenciaEntrega, String metodoPago,
            String tipoComprobante, String comprobanteNumero, String comprobanteUrl) {
        this.direccionEntrega = direccionEntrega;
        this.referenciaEntrega = referenciaEntrega;
        this.metodoPago = metodoPago;
        this.tipoComprobante = tipoComprobante;
        this.comprobanteNumero = comprobanteNumero;
        this.comprobanteUrl = comprobanteUrl;
        return this;
    }

    public String getDireccionEntrega() {
        return direccionEntrega;
    }

    public String getReferenciaEntrega() {
        return referenciaEntrega;
    }

    public String getMetodoPago() {
        return metodoPago;
    }

    public String getTipoComprobante() {
        return tipoComprobante;
    }

    public String getComprobanteNumero() {
        return comprobanteNumero;
    }

    public String getComprobanteUrl() {
        return comprobanteUrl;
    }

    public static class EstadoResponse {
        private final Integer id;
        private final String nombre;

        public EstadoResponse(Integer id, String nombre) {
            this.id = id;
            this.nombre = nombre;
        }

        public Integer getId() {
            return id;
        }

        public String getNombre() {
            return nombre;
        }
    }

    public static class DetalleResponse {
        private final Integer cantidad;
        private final Double subtotal;
        private final String detalleExtra;
        private final ProductoResponse producto;

        public DetalleResponse(Integer cantidad, Double subtotal, String detalleExtra, ProductoResponse producto) {
            this.cantidad = cantidad;
            this.subtotal = subtotal;
            this.detalleExtra = detalleExtra;
            this.producto = producto;
        }

        public Integer getCantidad() {
            return cantidad;
        }

        public Double getSubtotal() {
            return subtotal;
        }

        public String getDetalleExtra() {
            return detalleExtra;
        }

        public ProductoResponse getProducto() {
            return producto;
        }
    }

    public static class ProductoResponse {
        private final Integer id;
        private final String nombre;

        public ProductoResponse(Integer id, String nombre) {
            this.id = id;
            this.nombre = nombre;
        }

        public Integer getId() {
            return id;
        }

        public String getNombre() {
            return nombre;
        }
    }
}
