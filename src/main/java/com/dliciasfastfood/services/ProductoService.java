package com.dliciasfastfood.services;

import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.entities.Producto;
import com.dliciasfastfood.repositories.CategoriaProductoRepository;
import com.dliciasfastfood.repositories.ProductoRepository;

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

    // Eliminar producto
    public void borrarProducto(Integer id) {
        repo.deleteById(id);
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
