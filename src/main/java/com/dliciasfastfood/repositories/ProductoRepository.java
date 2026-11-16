package com.dliciasfastfood.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.entities.Producto;

public interface ProductoRepository extends JpaRepository<Producto, Integer> {

    // Obtiene productos por Id de categoria
    List<Producto> findByCategoria(CategoriaProducto categoria);

    @Query("""
            SELECT p FROM Producto p
            WHERE LOWER(p.categoria.nombreCategoria) = LOWER(:nombreCategoria)
            ORDER BY p.nombre ASC
            """)
    List<Producto> findByNombreCategoria(@Param("nombreCategoria") String nombreCategoria);

    @Query("""
            SELECT p FROM Producto p
            ORDER BY p.categoria.nombreCategoria ASC, p.nombre ASC
            """)
    List<Producto> findAllOrdenadosPorCategoriaYNombre();

    /** Productos visibles en la carta: primero los destacados, luego por orden y nombre. */
    @Query("""
            SELECT p FROM Producto p
            WHERE p.visible = true
            ORDER BY p.destacado DESC, p.orden ASC, p.nombre ASC
            """)
    List<Producto> findCarta();

    // Listar todos los productos
    List<Producto> findAll();

    // Eliminar productos
    void deleteById(Integer id);
}
