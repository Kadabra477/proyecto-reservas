package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.PartidoTorneo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PartidoTorneoRepositorio extends JpaRepository<PartidoTorneo, Long> {
    @Query("SELECT p FROM PartidoTorneo p WHERE p.torneo.id = :torneoId ORDER BY p.numeroFecha ASC, p.id ASC")
    List<PartidoTorneo> findByTorneoIdOrderByNumeroFechaAscIdAsc(@Param("torneoId") Long torneoId);

    @Modifying
    @Query("DELETE FROM PartidoTorneo p WHERE p.torneo.id = :torneoId")
    void deleteByTorneoId(@Param("torneoId") Long torneoId);
}
