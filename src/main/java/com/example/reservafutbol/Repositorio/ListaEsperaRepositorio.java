package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.ListaEsperaTurno;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Repository
public interface ListaEsperaRepositorio extends JpaRepository<ListaEsperaTurno, Long> {

    @Query("SELECT l FROM ListaEsperaTurno l WHERE l.complejo.id = :complejoId AND l.tipoCancha = :tipoCancha " +
           "AND l.fecha = :fecha AND l.hora = :hora AND l.activo = true AND l.notificado = false")
    List<ListaEsperaTurno> findByComplejoIdAndTipoCanchaAndFechaAndHoraAndActivoTrueAndNotificadoFalse(
            @Param("complejoId") Long complejoId,
            @Param("tipoCancha") String tipoCancha,
            @Param("fecha") LocalDate fecha,
            @Param("hora") LocalTime hora);

    @Query("SELECT l FROM ListaEsperaTurno l WHERE l.complejo.id = :complejoId AND l.activo = true ORDER BY l.fecha ASC, l.hora ASC")
    List<ListaEsperaTurno> findByComplejoIdAndActivoTrueOrderByFechaAscHoraAsc(@Param("complejoId") Long complejoId);

    @Query("SELECT l FROM ListaEsperaTurno l WHERE l.usuario.id = :usuarioId AND l.activo = true ORDER BY l.fecha ASC, l.hora ASC")
    List<ListaEsperaTurno> findByUsuarioIdAndActivoTrueOrderByFechaAscHoraAsc(@Param("usuarioId") Long usuarioId);

    @Query("SELECT COUNT(l) > 0 FROM ListaEsperaTurno l WHERE l.complejo.id = :complejoId AND l.tipoCancha = :tipoCancha " +
           "AND l.fecha = :fecha AND l.hora = :hora AND LOWER(l.email) = LOWER(:email) AND l.activo = true")
    boolean existsByComplejoIdAndTipoCanchaAndFechaAndHoraAndEmailIgnoreCaseAndActivoTrue(
            @Param("complejoId") Long complejoId,
            @Param("tipoCancha") String tipoCancha,
            @Param("fecha") LocalDate fecha,
            @Param("hora") LocalTime hora,
            @Param("email") String email);
}
