package com.dliciasfastfood.services;

import java.util.List;
import java.util.LinkedHashMap;

import org.springframework.stereotype.Service;

import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.repositories.CategoriaProductoRepository;

@Service
public class CategoriaProductoService {
    private final CategoriaProductoRepository categoriaProRepo;

    public CategoriaProductoService(CategoriaProductoRepository categoriaProRepo) {
        this.categoriaProRepo = categoriaProRepo;
    }

    // lista la Categoria
    public List<CategoriaProducto> listarCategorias() {
        LinkedHashMap<String, CategoriaProducto> categoriasUnicas = new LinkedHashMap<>();

        for (CategoriaProducto categoria : categoriaProRepo.findAll()) {
            String clave = normalizar(categoria.getNombreCategoria());
            if (!clave.isBlank() && !categoriasUnicas.containsKey(clave)) {
                categoriasUnicas.put(clave, categoria);
            }
        }

        return categoriasUnicas.values().stream()
                .sorted((a, b) -> a.getNombreCategoria().compareToIgnoreCase(b.getNombreCategoria()))
                .toList();
    }

    private String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase();
    }
}
