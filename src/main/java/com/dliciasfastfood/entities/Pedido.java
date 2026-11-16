package com.dliciasfastfood.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "pedido")
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_Pedido")
    private Integer id;

    @ManyToOne
    @JoinColumn(name = "ID_Cliente", nullable = false)
    private Cliente cliente;

    @Column(name = "Numero_Pedido_Cliente", nullable = true)
    private Integer numeroPedidoCliente;

    // Número del día (#001…), el que ven el cliente y el personal. Se reinicia cada jornada.
    @Column(name = "numero_dia")
    private Integer numeroDia;

    @Column(name = "fecha_operacion")
    private java.time.LocalDate fechaOperacion;

    public Integer getNumeroDia() {
        return numeroDia;
    }

    public void setNumeroDia(Integer numeroDia) {
        this.numeroDia = numeroDia;
    }

    public java.time.LocalDate getFechaOperacion() {
        return fechaOperacion;
    }

    public void setFechaOperacion(java.time.LocalDate fechaOperacion) {
        this.fechaOperacion = fechaOperacion;
    }

    /** Número visible del pedido: "057". Si es un pedido antiguo sin número del día, usa el id. */
    public String getCodigo() {
        return numeroDia != null ? String.format("%03d", numeroDia) : String.valueOf(id);
    }

    @Column(name = "Fecha_Pedido", nullable = false)
    private LocalDateTime fechaPedido = LocalDateTime.now(ZoneId.systemDefault());

    @Column(name = "Total_Pedido", nullable = false)
    private Double totalPedido;

    @ManyToOne
    @JoinColumn(name = "ID_Estado_Pedido", nullable = false)
    private EstadoPedido estado;

    @ManyToOne
    @JoinColumn(name = "ID_Empleado", nullable = false)
    private Empleado empleado;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @JsonManagedReference
    private List<DetallePedido> detalles = new ArrayList<>();

    @OneToMany(mappedBy = "pedido", fetch = FetchType.EAGER)
    @JsonIgnoreProperties("pedido")
    private List<Pago> pagos;

    @Column(name = "Direccion_Entrega")
    private String direccionEntrega;

    @Column(name = "Referencia_Entrega")
    private String referenciaEntrega;

    @Column(name = "latitud_entrega")
    private Double latitudEntrega;

    @Column(name = "longitud_entrega")
    private Double longitudEntrega;

    // Adquirente de la factura (solo cuando el comprobante es factura).
    @Column(name = "ruc_factura")
    private String rucFactura;

    @Column(name = "razon_social_factura")
    private String razonSocialFactura;

    @Column(name = "direccion_factura")
    private String direccionFactura;

    // Comprobante emitido por Nubefact (serie-número y enlace al PDF).
    @Column(name = "comprobante_numero")
    private String comprobanteNumero;

    @Column(name = "comprobante_url")
    private String comprobanteUrl;

    public String getComprobanteNumero() {
        return comprobanteNumero;
    }

    public void setComprobanteNumero(String comprobanteNumero) {
        this.comprobanteNumero = comprobanteNumero;
    }

    public String getComprobanteUrl() {
        return comprobanteUrl;
    }

    public void setComprobanteUrl(String comprobanteUrl) {
        this.comprobanteUrl = comprobanteUrl;
    }

    public String getRucFactura() {
        return rucFactura;
    }

    public void setRucFactura(String rucFactura) {
        this.rucFactura = rucFactura;
    }

    public String getRazonSocialFactura() {
        return razonSocialFactura;
    }

    public void setRazonSocialFactura(String razonSocialFactura) {
        this.razonSocialFactura = razonSocialFactura;
    }

    public String getDireccionFactura() {
        return direccionFactura;
    }

    public void setDireccionFactura(String direccionFactura) {
        this.direccionFactura = direccionFactura;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public Integer getNumeroPedidoCliente() {
        return numeroPedidoCliente;
    }

    public void setNumeroPedidoCliente(Integer numeroPedidoCliente) {
        this.numeroPedidoCliente = numeroPedidoCliente;
    }

    public LocalDateTime getFechaPedido() {
        return fechaPedido;
    }

    public void setFechaPedido(LocalDateTime fechaPedido) {
        this.fechaPedido = fechaPedido;
    }

    public Double getTotalPedido() {
        return totalPedido;
    }

    public void setTotalPedido(Double totalPedido) {
        this.totalPedido = totalPedido;
    }

    public EstadoPedido getEstado() {
        return estado;
    }

    public void setEstado(EstadoPedido estado) {
        this.estado = estado;
    }

    public Empleado getEmpleado() {
        return empleado;
    }

    public void setEmpleado(Empleado empleado) {
        this.empleado = empleado;
    }

    public List<DetallePedido> getDetalles() {
        return detalles;
    }

    public void setDetalles(List<DetallePedido> detalles) {
        this.detalles = detalles;
    }

    public List<Pago> getPagos() {
        return pagos;
    }

    public void setPagos(List<Pago> pagos) {
        this.pagos = pagos;
    }

    public String getDireccionEntrega() {
        return direccionEntrega;
    }

    public void setDireccionEntrega(String direccionEntrega) {
        this.direccionEntrega = direccionEntrega;
    }

    public String getReferenciaEntrega() {
        return referenciaEntrega;
    }

    public void setReferenciaEntrega(String referenciaEntrega) {
        this.referenciaEntrega = referenciaEntrega;
    }

    public Double getLatitudEntrega() {
        return latitudEntrega;
    }

    public void setLatitudEntrega(Double latitudEntrega) {
        this.latitudEntrega = latitudEntrega;
    }

    public Double getLongitudEntrega() {
        return longitudEntrega;
    }

    public void setLongitudEntrega(Double longitudEntrega) {
        this.longitudEntrega = longitudEntrega;
    }

}
