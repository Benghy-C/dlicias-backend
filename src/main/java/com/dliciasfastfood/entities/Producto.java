package com.dliciasfastfood.entities;

import jakarta.persistence.*;

@Entity
@Table(name = "producto")
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_Producto")
    private Integer id;

    @Column(name = "Nombre", nullable = false)
    private String nombre;

    @Column(name = "Precio", nullable = false)
    private Double precio;

    @Column(name = "Stock", nullable = false)
    private Integer stock;

    @ManyToOne
    @JoinColumn(name = "ID_CategoriaProducto", nullable = false)
    private CategoriaProducto categoria;

    // Datos de la carta, administrados desde el panel.
    @Column(name = "descripcion", length = 300)
    private String descripcion;

    @Column(name = "imagen_url", length = 500)
    private String imagenUrl;

    /** Se muestra en la carta web. Ocultarlo no lo borra (conserva su historial de ventas). */
    @Column(name = "visible", nullable = false)
    private Boolean visible = true;

    /** false = "Agotado hoy": se ve en la carta pero no se puede pedir. */
    @Column(name = "disponible", nullable = false)
    private Boolean disponible = true;

    @Column(name = "destacado", nullable = false)
    private Boolean destacado = false;

    @Column(name = "orden", nullable = false)
    private Integer orden = 0;

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getImagenUrl() {
        return imagenUrl;
    }

    public void setImagenUrl(String imagenUrl) {
        this.imagenUrl = imagenUrl;
    }

    public Boolean getVisible() {
        return visible == null || visible;
    }

    public void setVisible(Boolean visible) {
        this.visible = visible;
    }

    public Boolean getDisponible() {
        return disponible == null || disponible;
    }

    public void setDisponible(Boolean disponible) {
        this.disponible = disponible;
    }

    public Boolean getDestacado() {
        return destacado != null && destacado;
    }

    public void setDestacado(Boolean destacado) {
        this.destacado = destacado;
    }

    public Integer getOrden() {
        return orden == null ? 0 : orden;
    }

    public void setOrden(Integer orden) {
        this.orden = orden;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Double getPrecio() {
        return precio;
    }

    public void setPrecio(Double precio) {
        this.precio = precio;
    }

    public Integer getStock() {
        return stock;
    }

    public void setStock(Integer stock) {
        this.stock = stock;
    }

    public CategoriaProducto getCategoria() {
        return categoria;
    }

    public void setCategoria(CategoriaProducto categoria) {
        this.categoria = categoria;
    }
}
