package com.dliciasfastfood.services;

import com.dliciasfastfood.contracts.EmpleadoRequest;
import com.dliciasfastfood.entities.Empleado;
import com.dliciasfastfood.entities.EstadoEmpleado;
import com.dliciasfastfood.repositories.EmpleadoRepository;
import com.dliciasfastfood.repositories.RolRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
public class EmpleadoService {

    private final EmpleadoRepository empleadoRepository;
    private final RolRepository rolRepository;

    private final PasswordEncoder passwordEncoder;

    public EmpleadoService(EmpleadoRepository empleadoRepository, RolRepository rolRepository,
            PasswordEncoder passwordEncoder) {
        this.empleadoRepository = empleadoRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Listar todos
    public List<Empleado> listarTodos() {
        return empleadoRepository.findAll();
    }

    // Buscar por ID
    public Optional<Empleado> buscarPorId(Integer id) {
        return empleadoRepository.findById(id);
    }

    @Transactional
    public Empleado crearEmpleado(EmpleadoRequest solicitud) {
        if (solicitud.contrasenaHash() == null || solicitud.contrasenaHash().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña es obligatoria");
        }
        Empleado empleado = new Empleado();
        aplicarDatos(empleado, solicitud);
        EstadoEmpleado estadoInactivo = new EstadoEmpleado();
        estadoInactivo.setIdEstadoEmpleado(2);
        empleado.setEstado(estadoInactivo);
        return empleadoRepository.save(empleado);
    }

    @Transactional
    public Empleado actualizarEmpleado(Integer id, EmpleadoRequest solicitud) {
        Empleado empleado = empleadoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Empleado no encontrado"));
        aplicarDatos(empleado, solicitud);
        return empleadoRepository.save(empleado);
    }

    private void aplicarDatos(Empleado empleado, EmpleadoRequest solicitud) {
        if (solicitud.nombre() == null || solicitud.nombre().isBlank() || solicitud.apellido() == null
                || solicitud.usuarioLogin() == null || solicitud.usuarioLogin().isBlank()
                || solicitud.rol() == null || solicitud.rol().idRol() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Completa los datos y el rol del empleado");
        }
        var rol = rolRepository.findById(solicitud.rol().idRol())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rol de empleado inválido"));
        empleado.setNombre(solicitud.nombre());
        empleado.setApellido(solicitud.apellido());
        empleado.setUsuarioLogin(solicitud.usuarioLogin());
        empleado.setRol(rol);
        if (solicitud.contrasenaHash() != null && !solicitud.contrasenaHash().isBlank()) {
            empleado.setContrasenaHash(passwordEncoder.encode(solicitud.contrasenaHash()));
        }
    }

    // Eliminar un empleado
    public boolean eliminarEmpleado(Integer id) {
        empleadoRepository.deleteById(id);
        return true;
    }

    // Buscar por usuario
    public Optional<Empleado> buscarPorUsuario(String usuarioLogin) {
        return empleadoRepository.findByUsuarioLogin(usuarioLogin);
    }

    // validar contraseña en gestion empleados
    public boolean validarPassword(Empleado empleado, String contrasena) {
        return passwordEncoder.matches(contrasena, empleado.getContrasenaHash());
    }

    @Transactional
    public void logoutEmpleado(Integer idEmpleado) {
        Optional<Empleado> empleadoOpt = empleadoRepository.findById(idEmpleado);
        if (empleadoOpt.isPresent()) {
            Empleado empleado = empleadoOpt.get();

            EstadoEmpleado estadoInactivo = new EstadoEmpleado();
            estadoInactivo.setIdEstadoEmpleado(2);
            empleado.setEstado(estadoInactivo);

            empleadoRepository.save(empleado);
        }
    }
}
