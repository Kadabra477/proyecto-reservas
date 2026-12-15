package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.TurnoFijo;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.TurnoFijoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
public class TurnoFijoServicio {

    private static final Logger log = LoggerFactory.getLogger(TurnoFijoServicio.class);

    @Autowired
    private TurnoFijoRepositorio turnoFijoRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Transactional(readOnly = true)
    public List<TurnoFijo> listarPorComplejo(Long complejoId, String requesterUsername) {
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado: " + complejoId));

        ComplejoAccessUtil.verificarPermisoGestion(complejo, requester,
                "Acceso denegado: Este complejo no te pertenece.");

        return turnoFijoRepositorio.findByComplejoIdAndActivoTrue(complejoId);
    }

    @Transactional
    public TurnoFijo crear(TurnoFijo turnoFijo, String requesterUsername) {
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        Complejo complejo = turnoFijo.getComplejo();
        if (complejo == null || complejo.getId() == null) {
            throw new IllegalArgumentException("El complejo del turno fijo es obligatorio.");
        }
        complejo = complejoRepositorio.findById(complejo.getId())
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado."));

        ComplejoAccessUtil.verificarPermisoGestion(complejo, requester,
                "Acceso denegado: No podés agregar turnos fijos a este complejo.");

        int duracion = turnoFijo.getDuracionMinutos() != null
                ? turnoFijo.getDuracionMinutos()
                : (complejo.getDuracionTurnoMinutos() != null ? complejo.getDuracionTurnoMinutos() : 60);

        // Verificar conflicto con otro turno fijo (incluyendo solapamiento por duración)
        List<TurnoFijo> conflictos = turnoFijoRepositorio.findActivosParaSlot(
                complejo.getId(),
                turnoFijo.getTipoCancha(),
                turnoFijo.getDiaSemana(),
                turnoFijo.getHoraInicio(),
                duracion,
                turnoFijo.getFechaInicio() != null ? turnoFijo.getFechaInicio() : LocalDate.now()
        );

        Integer totalCanchas = complejo.getCanchaCounts().getOrDefault(turnoFijo.getTipoCancha(), 0);
        if (conflictos.size() >= totalCanchas) {
            throw new IllegalArgumentException("No hay canchas disponibles para ese día y horario en el complejo.");
        }

        turnoFijo.setComplejo(complejo);
        turnoFijo.setActivo(true);
        if (turnoFijo.getDuracionMinutos() == null) turnoFijo.setDuracionMinutos(complejo.getDuracionTurnoMinutos() != null ? complejo.getDuracionTurnoMinutos() : 60);
        if (turnoFijo.getFechaInicio() == null) turnoFijo.setFechaInicio(LocalDate.now());

        // Asignar nombre de cancha
        String nombreCancha = asignarNombreCancha(complejo, turnoFijo.getTipoCancha(), conflictos);
        turnoFijo.setNombreCanchaAsignada(nombreCancha);

        TurnoFijo guardado = turnoFijoRepositorio.save(turnoFijo);
        log.info("TurnoFijo creado con ID {} para complejo '{}' - {} cada {}.", guardado.getId(), complejo.getNombre(), turnoFijo.getDiaSemana(), turnoFijo.getHoraInicio());
        return guardado;
    }

    @Transactional
    public TurnoFijo actualizar(Long id, TurnoFijo datos, String requesterUsername) {
        TurnoFijo existente = turnoFijoRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("TurnoFijo no encontrado: " + id));

        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        ComplejoAccessUtil.verificarPermisoGestion(existente.getComplejo(), requester,
                "Acceso denegado: No tenés permisos para modificar este turno fijo.");

        existente.setNombreCliente(datos.getNombreCliente());
        existente.setTelefono(datos.getTelefono());
        existente.setEmail(datos.getEmail());
        existente.setPrecio(datos.getPrecio());
        existente.setFechaFin(datos.getFechaFin());
        existente.setNotas(datos.getNotas());
        existente.setActivo(datos.getActivo() != null ? datos.getActivo() : existente.getActivo());

        return turnoFijoRepositorio.save(existente);
    }

    @Transactional
    public void eliminar(Long id, String requesterUsername) {
        TurnoFijo existente = turnoFijoRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("TurnoFijo no encontrado: " + id));

        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        ComplejoAccessUtil.verificarPermisoGestion(existente.getComplejo(), requester,
                "Acceso denegado: No tenés permisos para eliminar este turno fijo.");

        // Soft delete: desactivar en lugar de eliminar
        existente.setActivo(false);
        turnoFijoRepositorio.save(existente);
        log.info("TurnoFijo ID {} desactivado por {}.", id, requesterUsername);
    }

    @Transactional(readOnly = true)
    public List<TurnoFijo> findActivosParaSlot(Long complejoId, String tipoCancha, DayOfWeek diaSemana, java.time.LocalTime horaInicio, LocalDate fecha) {
        return turnoFijoRepositorio.findActivosParaSlot(complejoId, tipoCancha, diaSemana, horaInicio, fecha);
    }

    private String asignarNombreCancha(Complejo complejo, String tipoCancha, List<TurnoFijo> conflictos) {
        int total = complejo.getCanchaCounts().getOrDefault(tipoCancha, 1);
        java.util.Set<String> ocupadas = new java.util.HashSet<>();
        for (TurnoFijo t : conflictos) {
            ocupadas.add(t.getNombreCanchaAsignada());
        }
        for (int i = 1; i <= total; i++) {
            String nombre = tipoCancha + " - Instancia " + i;
            if (!ocupadas.contains(nombre)) return nombre;
        }
        return tipoCancha + " - Instancia 1";
    }
}
