package com.dliciasfastfood.services;

import org.springframework.stereotype.Service;
import java.util.List;
import com.dliciasfastfood.entities.TipoComprobantePago;
import com.dliciasfastfood.repositories.TipoComprobantePagoRepository;

@Service
public class TipoComprobantePagoService {
    private final TipoComprobantePagoRepository repo;

    public TipoComprobantePagoService(TipoComprobantePagoRepository repo) {
        this.repo = repo;
    }

    public List<TipoComprobantePago> listar() {
        return repo.findAll();
    }
}
