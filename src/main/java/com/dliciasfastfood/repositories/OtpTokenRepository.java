package com.dliciasfastfood.repositories;

import com.dliciasfastfood.entities.OtpToken;
import com.dliciasfastfood.entities.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface OtpTokenRepository extends JpaRepository<OtpToken, Integer> {

    // Buscar un token por su codigo
    Optional<OtpToken> findByToken(String token);

    List<OtpToken> findByCliente(Cliente cliente);
}