package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.AvisoPartido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface AvisoPartidoRepositorio extends JpaRepository<AvisoPartido, Long> {

    @Query("SELECT a FROM AvisoPartido a LEFT JOIN FETCH a.complejo LEFT JOIN FETCH a.creador WHERE a.activo = true AND a.fecha >= :fecha ORDER BY a.fecha ASC, a.hora ASC")
    List<AvisoPartido> findByActivoTrueAndFechaGreaterThanEqualOrderByFechaAscHoraAsc(@Param("fecha") LocalDate fecha);

    @Query("SELECT a FROM AvisoPartido a LEFT JOIN FETCH a.complejo LEFT JOIN FETCH a.creador WHERE a.complejo.id = :complejoId AND a.activo = true ORDER BY a.fecha ASC, a.hora ASC")
    List<AvisoPartido> findByComplejoIdAndActivoTrueOrderByFechaAscHoraAsc(@Param("complejoId") Long complejoId);
}
