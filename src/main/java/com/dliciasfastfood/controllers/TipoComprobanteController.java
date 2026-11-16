package com.dliciasfastfood.controllers;

import com.dliciasfastfood.entities.TipoComprobantePago;
import com.dliciasfastfood.repositories.TipoComprobantePagoRepository;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/tipos/comprobantes")
public class TipoComprobanteController {

    private final TipoComprobantePagoRepository repository;

    public TipoComprobanteController(TipoComprobantePagoRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<TipoComprobantePago> listar() {
        return repository.findCanonicalTypes();
    }
}
