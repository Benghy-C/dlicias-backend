package com.dliciasfastfood.services;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.dliciasfastfood.entities.Cliente;
import com.dliciasfastfood.repositories.ClienteRepository;

import java.util.List;
import java.util.Optional;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;

    private final PasswordEncoder passwordEncoder;

    public ClienteService(ClienteRepository clienteRepository, PasswordEncoder passwordEncoder) {
        this.clienteRepository = clienteRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Listar todos
    public List<Cliente> listarTodos() {
        return clienteRepository.findAll();
    }

    // Buscar por ID
    public Optional<Cliente> buscarPorId(Integer id) {
        return clienteRepository.findById(id);
    }

    public Cliente guardar(Cliente cliente) {

        if (cliente.getId() == null) {
            cliente.setContrasena(passwordEncoder.encode(cliente.getContrasena()));
        } else {
            Cliente existente = clienteRepository.findById(cliente.getId()).orElseThrow();
            cliente.setContrasena(existente.getContrasena());
        }
        return clienteRepository.save(cliente);
    }

    // Eliminar
    public void eliminar(Integer id) {
        clienteRepository.deleteById(id);
    }

    public Optional<Cliente> buscarPorCorreo(String correo) {
        return clienteRepository.findByCorreo(correo);
    }

    public boolean existeCorreo(String correo) {
        return clienteRepository.existsByCorreo(correo);
    }

    public boolean existeNumeroDocumento(String numeroDocumento) {
        return clienteRepository.existsByNumeroDocumento(numeroDocumento);
    }

    public boolean cambiarContrasenaPerfil(Integer idCliente, String contrasenaActual, String contrasenaNueva) {
        Optional<Cliente> clienteOpt = clienteRepository.findById(idCliente);

        if (clienteOpt.isPresent()) {
            Cliente cliente = clienteOpt.get();

            if (passwordEncoder.matches(contrasenaActual, cliente.getContrasena())) {

                cliente.setContrasena(passwordEncoder.encode(contrasenaNueva));
                clienteRepository.save(cliente);
                return true;
            }
        }
        return false;
    }
}