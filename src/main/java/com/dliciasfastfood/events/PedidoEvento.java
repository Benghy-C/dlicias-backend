package com.dliciasfastfood.events;

import java.time.LocalDateTime;
import java.time.ZoneId;

public class PedidoEvento {

    private String tipo;
    private Integer pedidoId;
    private Integer estadoId;
    private Integer clienteId;
    private Boolean pedidoLocal;
    private LocalDateTime fecha;
    // Número del día visible (#057), para que las notificaciones usen el mismo número que ve el cliente.
    private String codigo;

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public PedidoEvento() {
    }

    public PedidoEvento(String tipo, Integer pedidoId, Integer estadoId, Integer clienteId, Boolean pedidoLocal) {
        this.tipo = tipo;
        this.pedidoId = pedidoId;
        this.estadoId = estadoId;
        this.clienteId = clienteId;
        this.pedidoLocal = pedidoLocal;
        this.fecha = LocalDateTime.now(ZoneId.systemDefault());
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    public Integer getPedidoId() {
        return pedidoId;
    }

    public void setPedidoId(Integer pedidoId) {
        this.pedidoId = pedidoId;
    }

    public Integer getEstadoId() {
        return estadoId;
    }

    public void setEstadoId(Integer estadoId) {
        this.estadoId = estadoId;
    }

    public Integer getClienteId() {
        return clienteId;
    }

    public void setClienteId(Integer clienteId) {
        this.clienteId = clienteId;
    }

    public Boolean getPedidoLocal() {
        return pedidoLocal;
    }

    public void setPedidoLocal(Boolean pedidoLocal) {
        this.pedidoLocal = pedidoLocal;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public void setFecha(LocalDateTime fecha) {
        this.fecha = fecha;
    }
}
