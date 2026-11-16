package com.dliciasfastfood.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import com.dliciasfastfood.entities.TipoDocumento;
import java.util.Optional;

public interface TipoDocumentoRepository extends JpaRepository<TipoDocumento, Integer> {

    // Buscar por nombre de documento
    Optional<TipoDocumento> findByNombreDocumento(String nombreDocumento);

    // Eliminar por nombre de documento
    void deleteByNombreDocumento(String nombreDocumento);
}
