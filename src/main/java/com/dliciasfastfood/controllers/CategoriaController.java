package com.dliciasfastfood.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.entities.CategoriaProducto;
import com.dliciasfastfood.services.CategoriaProductoService;

@RestController
@RequestMapping("/categorias")
public class CategoriaController {
    private final CategoriaProductoService categoriaProductoService;

    public CategoriaController(CategoriaProductoService categoriaProductoService) {
        this.categoriaProductoService = categoriaProductoService;
    }

    @GetMapping("/listarCategoria")
    public List<CategoriaProducto> listarCategoria() {
        return categoriaProductoService.listarCategorias();
    }

}
