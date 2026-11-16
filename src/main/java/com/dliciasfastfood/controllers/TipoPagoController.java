package com.dliciasfastfood.controllers;

import com.dliciasfastfood.entities.TipoPago;
import com.dliciasfastfood.repositories.TipoPagoRepository;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/tipos/pagos")
public class TipoPagoController {

    private final TipoPagoRepository repository;

    public TipoPagoController(TipoPagoRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<TipoPago> listar() {
        return repository.findAll();
    }
}
