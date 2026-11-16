package com.dliciasfastfood.repositories;

import com.dliciasfastfood.entities.Empleado;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmpleadoRepository extends JpaRepository<Empleado, Integer> {
    Optional<Empleado> findByUsuarioLogin(String usuarioLogin);
}
