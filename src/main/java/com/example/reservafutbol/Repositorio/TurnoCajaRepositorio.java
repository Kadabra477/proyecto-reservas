package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.TurnoCaja;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TurnoCajaRepositorio extends JpaRepository<TurnoCaja, Long> {
    Optional<TurnoCaja> findFirstByComplejoIdAndEstadoOrderByFechaAperturaDesc(Long complejoId, String estado);
    List<TurnoCaja> findByComplejoIdOrderByFechaAperturaDesc(Long complejoId);
}
