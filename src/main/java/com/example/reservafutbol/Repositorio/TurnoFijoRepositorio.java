package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.TurnoFijo;
import com.example.reservafutbol.Modelo.Complejo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface TurnoFijoRepositorio extends JpaRepository<TurnoFijo, Long> {

    List<TurnoFijo> findByComplejoAndActivoTrue(Complejo complejo);

    List<TurnoFijo> findByComplejoIdAndActivoTrue(Long complejoId);

    @Query("SELECT t FROM TurnoFijo t WHERE t.complejo.id = :complejoId " +
           "AND t.tipoCancha = :tipoCancha " +
           "AND t.diaSemana = :diaSemana " +
           "AND t.activo = true " +
           "AND (:fecha >= t.fechaInicio) " +
           "AND (t.fechaFin IS NULL OR :fecha <= t.fechaFin)")
    List<TurnoFijo> findActivosEnDia(
            @Param("complejoId") Long complejoId,
            @Param("tipoCancha") String tipoCancha,
            @Param("diaSemana") DayOfWeek diaSemana,
            @Param("fecha") LocalDate fecha
    );

    default List<TurnoFijo> findActivosParaSlot(
            Long complejoId,
            String tipoCancha,
            DayOfWeek diaSemana,
            java.time.LocalTime horaInicio,
            LocalDate fecha) {
        return findActivosParaSlot(complejoId, tipoCancha, diaSemana, horaInicio, 60, fecha);
    }

    default List<TurnoFijo> findActivosParaSlot(
            Long complejoId,
            String tipoCancha,
            DayOfWeek diaSemana,
            java.time.LocalTime horaInicio,
            int duracionSlotMinutos,
            LocalDate fecha) {
        java.time.LocalDateTime slotStart = java.time.LocalDateTime.of(fecha, horaInicio);
        java.time.LocalDateTime slotEnd = slotStart.plusMinutes(duracionSlotMinutos > 0 ? duracionSlotMinutos : 60);
        return findActivosEnDia(complejoId, tipoCancha, diaSemana, fecha).stream()
                .filter(t -> t.getHoraInicio() != null)
                .filter(t -> {
                    int dur = t.getDuracionMinutos() != null ? t.getDuracionMinutos() : 60;
                    java.time.LocalDateTime tStart = java.time.LocalDateTime.of(fecha, t.getHoraInicio());
                    java.time.LocalDateTime tEnd = tStart.plusMinutes(dur);
                    return tStart.isBefore(slotEnd) && tEnd.isAfter(slotStart);
                })
                .collect(java.util.stream.Collectors.toList());
    }
}
