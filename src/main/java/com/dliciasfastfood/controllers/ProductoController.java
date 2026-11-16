package com.dliciasfastfood.controllers;

import com.dliciasfastfood.entities.Producto;
import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.contracts.ReferenciaId;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.dliciasfastfood.services.ProductoService;
import com.dliciasfastfood.entities.StockMovimiento;
import com.dliciasfastfood.services.ImagenProductoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/productos")
public class ProductoController {

    private final ProductoService service;
    private final ImagenProductoService imagenes;

    public ProductoController(ProductoService service, ImagenProductoService imagenes) {
        this.service = service;
        this.imagenes = imagenes;
    }

    /** Carta pública: solo productos visibles, con foto, descripción y si están agotados. */
    @GetMapping("/carta")
    public List<Producto> carta() {
        return service.carta();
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

    // Eliminar: si el producto ya se vendió, solo se oculta de la carta.
    @DeleteMapping("/borrar/{id}")
    public Map<String, Object> borrar(@PathVariable Integer id) {
        boolean eliminado = service.borrarProducto(id);
        return Map.of("eliminado", eliminado, "ocultado", !eliminado);
    }

    // Actualizar Pedidos
    @PutMapping("/Actualizar/{id}")
    public Producto actualizarProducto(@PathVariable Integer id, @RequestBody DatosProducto productoActualizado) {
        Producto producto = service.obtener(id);
        producto.setPrecio(productoActualizado.precio());
        producto.setStock(productoActualizado.stock());
        return service.actualizar(producto);
    }

    // Crear un nuevo producto con todos sus datos de la carta
    @PostMapping("/crear")
    public ResponseEntity<Object> crear(@RequestBody DatosProducto solicitud) {
        String error = validar(solicitud, true);
        if (error != null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", error));
        }
        Producto producto = new Producto();
        aplicar(producto, solicitud);
        producto.setStock(solicitud.stock() == null ? 0 : solicitud.stock());
        return ResponseEntity.ok(service.actualizar(producto));
    }

    /** Edita los datos de la carta (el stock se cambia con ajustes para dejar historial). */
    @PutMapping("/{id}/datos")
    public ResponseEntity<Object> editar(@PathVariable Integer id, @RequestBody DatosProducto solicitud) {
        String error = validar(solicitud, false);
        if (error != null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", error));
        }
        Producto producto = service.obtener(id);
        aplicar(producto, solicitud);
        return ResponseEntity.ok(service.actualizar(producto));
    }

    /** Interruptores rápidos: visible en la carta, agotado hoy, destacado. */
    @PutMapping("/{id}/estado")
    public Producto cambiarEstado(@PathVariable Integer id, @RequestBody EstadoProducto estado) {
        Producto producto = service.obtener(id);
        if (estado.visible() != null) producto.setVisible(estado.visible());
        if (estado.disponible() != null) producto.setDisponible(estado.disponible());
        if (estado.destacado() != null) producto.setDestacado(estado.destacado());
        return service.actualizar(producto);
    }

    /** Sube la foto del producto a Supabase Storage y guarda su enlace. */
    @PostMapping("/{id}/imagen")
    public ResponseEntity<Object> subirImagen(@PathVariable Integer id, @RequestParam("archivo") MultipartFile archivo) {
        try {
            Producto producto = service.obtener(id);
            producto.setImagenUrl(imagenes.subir(id, archivo.getBytes(), archivo.getContentType()));
            return ResponseEntity.ok(service.actualizar(producto));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
        } catch (IllegalStateException | IOException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("mensaje", e.getMessage()));
        }
    }

    @GetMapping("/fotos/disponible")
    public Map<String, Boolean> fotosDisponibles() {
        return Map.of("disponible", imagenes.configurado());
    }

    /** Ajuste de stock con motivo: INGRESO, MERMA o CONTEO. */
    @PostMapping("/{id}/stock")
    public ResponseEntity<Object> ajustarStock(@PathVariable Integer id, @RequestBody AjusteStock ajuste) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            String usuario = auth != null ? auth.getName() : null;
            return ResponseEntity.ok(service.ajustarStock(id, ajuste.motivo(), ajuste.cantidad(), ajuste.nota(), usuario));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
        }
    }

    @GetMapping("/{id}/movimientos")
    public List<StockMovimiento> movimientos(@PathVariable Integer id) {
        return service.movimientos(id);
    }

    private static String validar(DatosProducto datos, boolean nuevo) {
        if (datos.nombre() == null || datos.nombre().trim().length() < 2) return "Ingresa el nombre del producto.";
        if (datos.nombre().trim().length() > 120) return "El nombre es demasiado largo.";
        if (datos.precio() == null || datos.precio() <= 0) return "El precio debe ser mayor que 0.";
        if (datos.categoria() == null || datos.categoria().id() == null) return "Elige una categoría.";
        if (datos.descripcion() != null && datos.descripcion().length() > 300) return "La descripción admite hasta 300 caracteres.";
        if (nuevo && datos.stock() != null && datos.stock() < 0) return "El stock no puede ser negativo.";
        return null;
    }

    private static void aplicar(Producto producto, DatosProducto datos) {
        producto.setNombre(datos.nombre().trim());
        producto.setPrecio(Math.round(datos.precio() * 100.0) / 100.0);
        CategoriaProducto categoria = new CategoriaProducto();
        categoria.setId(datos.categoria().id());
        producto.setCategoria(categoria);
        producto.setDescripcion(datos.descripcion() == null || datos.descripcion().isBlank() ? null : datos.descripcion().trim());
        if (datos.imagenUrl() != null) producto.setImagenUrl(datos.imagenUrl().isBlank() ? null : datos.imagenUrl().trim());
        if (datos.visible() != null) producto.setVisible(datos.visible());
        if (datos.disponible() != null) producto.setDisponible(datos.disponible());
        if (datos.destacado() != null) producto.setDestacado(datos.destacado());
        if (datos.orden() != null) producto.setOrden(datos.orden());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DatosProducto(String nombre, Double precio, Integer stock, ReferenciaId categoria,
            String descripcion, String imagenUrl, Boolean visible, Boolean disponible, Boolean destacado, Integer orden) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EstadoProducto(Boolean visible, Boolean disponible, Boolean destacado) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AjusteStock(String motivo, Integer cantidad, String nota) {}
}
