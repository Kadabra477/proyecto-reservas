package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.Torneo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TorneoRepositorio extends JpaRepository<Torneo, Long> {

    @Query("SELECT t FROM Torneo t WHERE t.complejo.id = :complejoId ORDER BY t.fechaInicio DESC")
    List<Torneo> findByComplejoIdOrderByFechaInicioDesc(@Param("complejoId") Long complejoId);

    List<Torneo> findByEstadoOrderByFechaInicioAsc(String estado);
}
