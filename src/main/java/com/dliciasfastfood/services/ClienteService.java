package com.dliciasfastfood.services;

import org.springframework.beans.factory.annotation.Value;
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

    private final EmailService emailService;

    @Value("${app.frontend.url:}")
    private String urlFrontend;

    public ClienteService(ClienteRepository clienteRepository, PasswordEncoder passwordEncoder, EmailService emailService) {
        this.clienteRepository = clienteRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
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

        boolean esNuevo = cliente.getId() == null;
        if (esNuevo) {
            cliente.setContrasena(passwordEncoder.encode(cliente.getContrasena()));
        } else {
            Cliente existente = clienteRepository.findById(cliente.getId()).orElseThrow();
            cliente.setContrasena(existente.getContrasena());
        }
        Cliente guardado = clienteRepository.save(cliente);
        if (esNuevo && guardado.getCorreo() != null && !guardado.getCorreo().isBlank()) {
            String urlCarta = urlFrontend == null || urlFrontend.isBlank() ? null : urlFrontend.replaceAll("/+$", "") + "/";
            emailService.enviarEnSegundoPlano(guardado.getCorreo(),
                    CorreoPlantilla.bienvenida(guardado.getNombre(), guardado.getCorreo(), urlCarta));
        }
        return guardado;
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