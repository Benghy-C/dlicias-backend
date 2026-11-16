package com.dliciasfastfood.services;

import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.entities.Producto;
import com.dliciasfastfood.entities.StockMovimiento;
import com.dliciasfastfood.repositories.CategoriaProductoRepository;
import com.dliciasfastfood.repositories.DetallePedidoRepository;
import com.dliciasfastfood.repositories.ProductoRepository;
import com.dliciasfastfood.repositories.StockMovimientoRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;

@Service
public class ProductoService {

    private final ProductoRepository repo;

    private final CategoriaProductoRepository categoriaRepo;

    public ProductoService(ProductoRepository repo, CategoriaProductoRepository categoriaRepo) {
        this.repo = repo;
        this.categoriaRepo = categoriaRepo;
    }

    public List<Producto> listar() {
        return productosUnicos(repo.findAllOrdenadosPorCategoriaYNombre());
    }

    public Producto obtener(Integer id) {
        return repo.findById(id).orElseThrow();
    }

    // Lista por Categoria
    public List<Producto> listarCategoria(Integer idCategoria) {
        CategoriaProducto categoria = categoriaRepo.findById(idCategoria).orElse(null);
        if (categoria == null) {
            return List.of();
        }
        return productosUnicos(repo.findByNombreCategoria(categoria.getNombreCategoria()));
    }

    // Gerente
    // Listar Categoria por Producto
    public List<Producto> listarPorCategoria() {
        return productosUnicos(repo.findAllOrdenadosPorCategoriaYNombre());
    }

    @Autowired
    private DetallePedidoRepository detalleRepo;

    @Autowired
    private StockMovimientoRepository movimientoRepo;

    /** Productos de la carta web (solo los visibles, en el orden del administrador). */
    public List<Producto> carta() {
        return repo.findCarta();
    }

    /**
     * Elimina el producto si nunca se vendió. Si ya tiene pedidos, solo lo oculta de la carta
     * para no romper el historial de ventas ni los comprobantes. Devuelve true si se eliminó.
     */
    @Transactional
    public boolean borrarProducto(Integer id) {
        if (detalleRepo.existsByProducto_Id(id)) {
            Producto producto = obtener(id);
            producto.setVisible(false);
            repo.save(producto);
            return false;
        }
        repo.deleteById(id);
        return true;
    }

    /**
     * Ajuste manual de stock. INGRESO suma, MERMA resta y CONTEO fija el stock al número contado.
     * Queda registrado en el historial con el usuario que lo hizo.
     */
    @Transactional
    public Producto ajustarStock(Integer id, String motivo, Integer cantidad, String nota, String usuario) {
        if (cantidad == null || cantidad < 0) {
            throw new IllegalArgumentException("Ingresa una cantidad válida.");
        }
        Producto producto = obtener(id);
        int actual = producto.getStock() == null ? 0 : producto.getStock();
        int diferencia;
        switch (motivo == null ? "" : motivo) {
            case "INGRESO" -> diferencia = cantidad;
            case "MERMA" -> diferencia = -cantidad;
            case "CONTEO" -> diferencia = cantidad - actual;
            default -> throw new IllegalArgumentException("Motivo no válido.");
        }
        int nuevo = actual + diferencia;
        if (nuevo < 0) {
            throw new IllegalArgumentException("El stock no puede quedar en negativo (hay " + actual + ").");
        }
        if (diferencia == 0 && !"CONTEO".equals(motivo)) {
            throw new IllegalArgumentException("La cantidad debe ser mayor que 0.");
        }
        producto.setStock(nuevo);
        repo.save(producto);

        StockMovimiento movimiento = new StockMovimiento();
        movimiento.setProducto(producto);
        movimiento.setCantidad(diferencia);
        movimiento.setMotivo(motivo);
        movimiento.setNota(nota == null || nota.isBlank() ? null : nota.trim());
        movimiento.setStockResultante(nuevo);
        movimiento.setUsuario(usuario);
        movimientoRepo.save(movimiento);
        return producto;
    }

    public List<StockMovimiento> movimientos(Integer id) {
        return movimientoRepo.findTop30ByProducto_IdOrderByFechaDesc(id);
    }

    // Actualizar o guardar
    public Producto actualizar(Producto producto) {
        return repo.save(producto);
    }

    private List<Producto> productosUnicos(List<Producto> productos) {
        LinkedHashMap<String, Producto> productosUnicos = new LinkedHashMap<>();

        for (Producto producto : productos) {
            String categoria = producto.getCategoria() == null ? "" : normalizar(producto.getCategoria().getNombreCategoria());
            String nombre = normalizar(producto.getNombre());
            String clave = categoria + "|" + nombre;

            if (!nombre.isBlank() && !productosUnicos.containsKey(clave)) {
                productosUnicos.put(clave, producto);
            }
        }

        return productosUnicos.values().stream().toList();
    }

    private String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase();
    }
}
