package com.dliciasfastfood.services;

import java.util.List;

import org.springframework.stereotype.Service;

import com.dliciasfastfood.entities.EstadoEmpleado;
import com.dliciasfastfood.repositories.EstadoEmpleadoRepository;

@Service
public class EstadoEmpleadoService {

    private final EstadoEmpleadoRepository estadoEmpleadoRepository;

    public EstadoEmpleadoService(EstadoEmpleadoRepository estadoEmpleadoRepository) {
        this.estadoEmpleadoRepository = estadoEmpleadoRepository;
    }

    // Lista de estado de empleado
    public List<EstadoEmpleado> listarEstadosDeEmpleado() {
        return estadoEmpleadoRepository.findAll();
    }
}
