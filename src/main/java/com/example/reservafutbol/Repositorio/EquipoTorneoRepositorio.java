package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.EquipoTorneo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EquipoTorneoRepositorio extends JpaRepository<EquipoTorneo, Long> {

    @Query("SELECT e FROM EquipoTorneo e WHERE e.torneo.id = :torneoId ORDER BY e.puntos DESC, e.diferenciaGol DESC, e.golesFavor DESC")
    List<EquipoTorneo> findByTorneoIdOrderByPuntosDescDiferenciaGolDescGolesFavorDesc(@Param("torneoId") Long torneoId);

    long countByTorneoId(Long torneoId);
}
