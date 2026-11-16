package com.dliciasfastfood.services;

import org.springframework.stereotype.Service;
import java.util.List;
import com.dliciasfastfood.entities.TipoPago;
import com.dliciasfastfood.repositories.TipoPagoRepository;

@Service
public class TipoPagoService {
    private final TipoPagoRepository repo;

    public TipoPagoService(TipoPagoRepository repo) {
        this.repo = repo;
    }

    public List<TipoPago> listar() {
        return repo.findAll();
    }
}
