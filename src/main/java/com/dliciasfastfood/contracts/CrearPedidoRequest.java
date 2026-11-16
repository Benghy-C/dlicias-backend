package com.dliciasfastfood.contracts;

import java.util.List;

public class CrearPedidoRequest {

    private Integer idCliente;
    private Integer idEmpleado;
    private List<ItemCarrito> items;
    private Integer idTipoPago;
    private Integer idTipoComprobante;
    private String direccionEntrega;
    private String referenciaEntrega;

    private Double latitudEntrega;

    private Double longitudEntrega;

    // Solo para facturas: el backend valida el RUC y toma la razón social oficial.
    private String rucFactura;
    private String razonSocialFactura;
    private String direccionFactura;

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

    // Getters/Setters
    public Integer getIdCliente() {
        return idCliente;
    }

    public void setIdCliente(Integer idCliente) {
        this.idCliente = idCliente;
    }

    public Integer getIdEmpleado() {
        return idEmpleado;
    }

    public void setIdEmpleado(Integer idEmpleado) {
        this.idEmpleado = idEmpleado;
    }

    public List<ItemCarrito> getItems() {
        return items;
    }

    public void setItems(List<ItemCarrito> items) {
        this.items = items;
    }

    public Integer getIdTipoPago() {
        return idTipoPago;
    }

    public void setIdTipoPago(Integer idTipoPago) {
        this.idTipoPago = idTipoPago;
    }

    public Integer getIdTipoComprobante() {
        return idTipoComprobante;
    }

    public void setIdTipoComprobante(Integer idTipoComprobante) {
        this.idTipoComprobante = idTipoComprobante;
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

    public static class ItemCarrito {
        private Integer idProducto;
        private Integer cantidad;
        private String detalleExtra;

        public Integer getIdProducto() {
            return idProducto;
        }

        public void setIdProducto(Integer idProducto) {
            this.idProducto = idProducto;
        }

        public Integer getCantidad() {
            return cantidad;
        }

        public void setCantidad(Integer cantidad) {
            this.cantidad = cantidad;
        }

        public String getDetalleExtra() {
            return detalleExtra;
        }

        public void setDetalleExtra(String detalleExtra) {
            this.detalleExtra = detalleExtra;
        }
    }
}
