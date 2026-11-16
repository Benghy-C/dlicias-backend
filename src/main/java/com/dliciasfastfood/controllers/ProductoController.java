package com.dliciasfastfood.controllers;

import com.dliciasfastfood.entities.Producto;
import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.contracts.ReferenciaId;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.dliciasfastfood.services.ProductoService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/productos")
public class ProductoController {

    private final ProductoService service;

    public ProductoController(ProductoService service) {
        this.service = service;
    }

    @GetMapping
    public List<Producto> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    public Producto obtener(@PathVariable Integer id) {
        return service.obtener(id);
    }

    // Busqueda de producto por ID para ver en los botones
    @GetMapping("/categoria/{idCategoria}")
    public List<Producto> listarPorCategoria(@PathVariable Integer idCategoria) {
        return service.listarCategoria(idCategoria);
    }

    // Gerente
    // Listado de productos por categoria
    @GetMapping("/categoriaPro")
    public List<Producto> obtenerProductosConCategoria() {
        return service.listarPorCategoria();
    }

    // Eliminar
    @DeleteMapping("/borrar/{id}")
    public void borrar(@PathVariable Integer id) {
        service.borrarProducto(id);
    }

    // Actualizar Pedidos
    @PutMapping("/Actualizar/{id}")
    public Producto actualizarProducto(@PathVariable Integer id, @RequestBody DatosProducto productoActualizado) {
        Producto producto = service.obtener(id);
        producto.setPrecio(productoActualizado.precio());
        producto.setStock(productoActualizado.stock());
        return service.actualizar(producto);
    }

    // Crear un nuevo Producto
    @PostMapping("/crear")
    public Producto crear(@RequestBody DatosProducto solicitud) {
        Producto producto = new Producto();
        producto.setNombre(solicitud.nombre());
        producto.setPrecio(solicitud.precio());
        producto.setStock(solicitud.stock());
        if (solicitud.categoria() != null) {
            CategoriaProducto categoria = new CategoriaProducto();
            categoria.setId(solicitud.categoria().id());
            producto.setCategoria(categoria);
        }
        return service.actualizar(producto);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DatosProducto(String nombre, Double precio, Integer stock, ReferenciaId categoria) {}
}
