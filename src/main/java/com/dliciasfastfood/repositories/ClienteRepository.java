package com.dliciasfastfood.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import com.dliciasfastfood.entities.Cliente;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Integer> {

    Optional<Cliente> findByCorreo(String correo);

    Optional<Cliente> findByNumeroDocumento(String numeroDocumento);

    void deleteByCorreo(String correo);

    boolean existsByCorreo(String correo);

    boolean existsByNumeroDocumento(String numeroDocumento);
}