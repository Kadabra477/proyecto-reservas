package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.EquipoTorneo;
import com.example.reservafutbol.Modelo.PartidoTorneo;
import com.example.reservafutbol.Modelo.Torneo;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.EquipoTorneoRepositorio;
import com.example.reservafutbol.Repositorio.PartidoTorneoRepositorio;
import com.example.reservafutbol.Repositorio.TorneoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class TorneoServicio {

    private static final Logger log = LoggerFactory.getLogger(TorneoServicio.class);

    @Autowired
    private TorneoRepositorio torneoRepositorio;

    @Autowired
    private EquipoTorneoRepositorio equipoRepositorio;

    @Autowired
    private PartidoTorneoRepositorio partidoRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    private void enrichEquiposCount(Torneo torneo) {
        if (torneo != null && torneo.getId() != null) {
            torneo.setEquiposInscriptos((int) equipoRepositorio.countByTorneoId(torneo.getId()));
        }
    }

    @Transactional(readOnly = true)
    public List<Torneo> listarPorComplejo(Long complejoId) {
        List<Torneo> torneos = torneoRepositorio.findByComplejoIdOrderByFechaInicioDesc(complejoId);
        torneos.forEach(this::enrichEquiposCount);
        return torneos;
    }

    @Transactional(readOnly = true)
    public List<Torneo> listarActivos() {
        List<Torneo> torneos = torneoRepositorio.findByEstadoOrderByFechaInicioAsc("INSCRIPCION");
        torneos.forEach(this::enrichEquiposCount);
        return torneos;
    }

    @Transactional(readOnly = true)
    public Optional<Torneo> buscarPorId(Long id) {
        Optional<Torneo> opt = torneoRepositorio.findById(id);
        opt.ifPresent(this::enrichEquiposCount);
        return opt;
    }

    @Transactional
    public Torneo crearTorneo(Long complejoId, Torneo torneo, String requesterUsername) {
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requester,
                "No tenés permisos para crear torneos en este complejo.");
        torneo.setComplejo(complejo);
        if (torneo.getEstado() == null) torneo.setEstado("INSCRIPCION");
        log.info("Creando torneo '{}' para complejo '{}'", torneo.getNombre(), complejo.getNombre());
        return torneoRepositorio.save(torneo);
    }

    @Transactional
    public EquipoTorneo inscribirEquipo(Long torneoId, EquipoTorneo equipo) {
        Torneo torneo = torneoRepositorio.findById(torneoId)
                .orElseThrow(() -> new IllegalArgumentException("Torneo no encontrado con ID: " + torneoId));

        if (!"INSCRIPCION".equalsIgnoreCase(torneo.getEstado())) {
            throw new IllegalStateException("La inscripción para este torneo ya cerró.");
        }
        long actuales = equipoRepositorio.countByTorneoId(torneoId);
        if (actuales >= torneo.getCantidadEquipos()) {
            throw new IllegalStateException("El cupo de equipos para este torneo está completo.");
        }

        equipo.setTorneo(torneo);
        log.info("Inscribiendo equipo '{}' en torneo '{}'", equipo.getNombre(), torneo.getNombre());
        return equipoRepositorio.save(equipo);
    }

    @Transactional(readOnly = true)
    public List<EquipoTorneo> obtenerTablaPosiciones(Long torneoId) {
        return equipoRepositorio.findByTorneoIdOrderByPuntosDescDiferenciaGolDescGolesFavorDesc(torneoId);
    }

    @Transactional
    public Torneo cambiarEstado(Long torneoId, String nuevoEstado, String requesterUsername) {
        Torneo torneo = torneoRepositorio.findById(torneoId)
                .orElseThrow(() -> new IllegalArgumentException("Torneo no encontrado con ID: " + torneoId));
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));
        ComplejoAccessUtil.verificarPermisoGestion(torneo.getComplejo(), requester,
                "No tenés permisos para modificar el estado de este torneo.");
        torneo.setEstado(nuevoEstado);
        log.info("Torneo ID {} cambió su estado a {}", torneoId, nuevoEstado);
        return torneoRepositorio.save(torneo);
    }

    @Transactional(readOnly = true)
    public List<PartidoTorneo> listarFixture(Long torneoId) {
        return partidoRepositorio.findByTorneoIdOrderByNumeroFechaAscIdAsc(torneoId);
    }

    @Transactional
    public List<PartidoTorneo> generarFixtureRoundRobin(Long torneoId, String requesterUsername) {
        Torneo torneo = torneoRepositorio.findById(torneoId)
                .orElseThrow(() -> new IllegalArgumentException("Torneo no encontrado"));
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(torneo.getComplejo(), requester,
                "No tenés permisos para generar el fixture de este torneo.");

        List<EquipoTorneo> equipos = new ArrayList<>(
                equipoRepositorio.findByTorneoIdOrderByPuntosDescDiferenciaGolDescGolesFavorDesc(torneoId));
        if (equipos.size() < 2) {
            throw new IllegalStateException("Se necesitan al menos 2 equipos inscriptos para generar el fixture.");
        }

        List<PartidoTorneo> existentes = partidoRepositorio.findByTorneoIdOrderByNumeroFechaAscIdAsc(torneoId);
        boolean tieneFinalizados = existentes.stream().anyMatch(p -> "FINALIZADO".equalsIgnoreCase(p.getEstado()));
        if (tieneFinalizados) {
            throw new IllegalStateException("Ya existen partidos finalizados en el fixture. Podés agregar cruces manuales sin borrar el historial.");
        }
        partidoRepositorio.deleteByTorneoId(torneoId);

        List<EquipoTorneo> lista = new ArrayList<>(equipos);
        if (lista.size() % 2 != 0) {
            lista.add(null); // Fecha libre (Bye)
        }
        int n = lista.size();
        int rounds = n - 1;
        List<PartidoTorneo> generados = new ArrayList<>();

        for (int round = 0; round < rounds; round++) {
            for (int match = 0; match < n / 2; match++) {
                EquipoTorneo home = lista.get(match);
                EquipoTorneo away = lista.get(n - 1 - match);
                if (home != null && away != null) {
                    boolean swap = (round % 2 == 1 && match == 0);
                    EquipoTorneo local = swap ? away : home;
                    EquipoTorneo visita = swap ? home : away;
                    PartidoTorneo p = PartidoTorneo.builder()
                            .torneo(torneo)
                            .numeroFecha(round + 1)
                            .equipoLocal(local)
                            .equipoVisitante(visita)
                            .estado("PROGRAMADO")
                            .build();
                    generados.add(partidoRepositorio.save(p));
                }
            }
            EquipoTorneo ultimo = lista.remove(n - 1);
            lista.add(1, ultimo);
        }

        if ("INSCRIPCION".equalsIgnoreCase(torneo.getEstado())) {
            torneo.setEstado("EN_CURSO");
            torneoRepositorio.save(torneo);
        }
        return generados;
    }

    @Transactional
    public PartidoTorneo crearPartidoManual(Long torneoId, Long equipoLocalId, Long equipoVisitanteId,
                                            Integer numeroFecha, LocalDateTime fechaHoraProgramada,
                                            String canchaNombre, String requesterUsername) {
        Torneo torneo = torneoRepositorio.findById(torneoId)
                .orElseThrow(() -> new IllegalArgumentException("Torneo no encontrado"));
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(torneo.getComplejo(), requester,
                "No tenés permisos para agregar partidos a este torneo.");

        if (equipoLocalId.equals(equipoVisitanteId)) {
            throw new IllegalArgumentException("El equipo local y visitante no pueden ser el mismo.");
        }
        EquipoTorneo local = equipoRepositorio.findById(equipoLocalId)
                .orElseThrow(() -> new IllegalArgumentException("Equipo local no encontrado"));
        EquipoTorneo visitante = equipoRepositorio.findById(equipoVisitanteId)
                .orElseThrow(() -> new IllegalArgumentException("Equipo visitante no encontrado"));

        PartidoTorneo partido = PartidoTorneo.builder()
                .torneo(torneo)
                .numeroFecha(numeroFecha != null && numeroFecha > 0 ? numeroFecha : 1)
                .equipoLocal(local)
                .equipoVisitante(visitante)
                .fechaHoraProgramada(fechaHoraProgramada)
                .canchaNombre(canchaNombre)
                .estado("PROGRAMADO")
                .build();
        return partidoRepositorio.save(partido);
    }

    @Transactional
    public PartidoTorneo registrarResultado(Long partidoId, Integer golesLocal, Integer golesVisitante, String requesterUsername) {
        PartidoTorneo partido = partidoRepositorio.findById(partidoId)
                .orElseThrow(() -> new IllegalArgumentException("Partido no encontrado"));
        Torneo torneo = partido.getTorneo();
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(torneo.getComplejo(), requester,
                "No tenés permisos para cargar resultados en este torneo.");

        if (golesLocal == null || golesVisitante == null || golesLocal < 0 || golesVisitante < 0) {
            throw new IllegalArgumentException("Los goles deben ser números mayores o iguales a cero.");
        }
        partido.setGolesLocal(golesLocal);
        partido.setGolesVisitante(golesVisitante);
        partido.setEstado("FINALIZADO");
        PartidoTorneo guardado = partidoRepositorio.save(partido);

        recalcularTablaTorneo(torneo.getId());
        return guardado;
    }

    private void recalcularTablaTorneo(Long torneoId) {
        List<EquipoTorneo> equipos = equipoRepositorio.findByTorneoIdOrderByPuntosDescDiferenciaGolDescGolesFavorDesc(torneoId);
        Map<Long, EquipoTorneo> byId = new HashMap<>();
        for (EquipoTorneo eq : equipos) {
            eq.setPuntos(0);
            eq.setPartidosJugados(0);
            eq.setPartidosGanados(0);
            eq.setPartidosEmpatados(0);
            eq.setPartidosPerdidos(0);
            eq.setGolesFavor(0);
            eq.setGolesContra(0);
            eq.setDiferenciaGol(0);
            byId.put(eq.getId(), eq);
        }

        List<PartidoTorneo> partidos = partidoRepositorio.findByTorneoIdOrderByNumeroFechaAscIdAsc(torneoId);
        for (PartidoTorneo p : partidos) {
            if (!"FINALIZADO".equalsIgnoreCase(p.getEstado()) || p.getGolesLocal() == null || p.getGolesVisitante() == null) {
                continue;
            }
            EquipoTorneo local = byId.get(p.getEquipoLocal().getId());
            EquipoTorneo vis = byId.get(p.getEquipoVisitante().getId());
            if (local == null || vis == null) continue;

            int gl = p.getGolesLocal();
            int gv = p.getGolesVisitante();
            local.setPartidosJugados(local.getPartidosJugados() + 1);
            vis.setPartidosJugados(vis.getPartidosJugados() + 1);
            local.setGolesFavor(local.getGolesFavor() + gl);
            local.setGolesContra(local.getGolesContra() + gv);
            vis.setGolesFavor(vis.getGolesFavor() + gv);
            vis.setGolesContra(vis.getGolesContra() + gl);

            if (gl > gv) {
                local.setPartidosGanados(local.getPartidosGanados() + 1);
                local.setPuntos(local.getPuntos() + 3);
                vis.setPartidosPerdidos(vis.getPartidosPerdidos() + 1);
            } else if (gv > gl) {
                vis.setPartidosGanados(vis.getPartidosGanados() + 1);
                vis.setPuntos(vis.getPuntos() + 3);
                local.setPartidosPerdidos(local.getPartidosPerdidos() + 1);
            } else {
                local.setPartidosEmpatados(local.getPartidosEmpatados() + 1);
                vis.setPartidosEmpatados(vis.getPartidosEmpatados() + 1);
                local.setPuntos(local.getPuntos() + 1);
                vis.setPuntos(vis.getPuntos() + 1);
            }
        }

        for (EquipoTorneo eq : byId.values()) {
            eq.setDiferenciaGol(eq.getGolesFavor() - eq.getGolesContra());
            equipoRepositorio.save(eq);
        }
    }

    @Transactional
    public EquipoTorneo marcarPagoEquipo(Long equipoId, Boolean pagada, String requesterUsername) {
        EquipoTorneo equipo = equipoRepositorio.findById(equipoId)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado"));
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(equipo.getTorneo().getComplejo(), requester,
                "No tenés permisos para gestionar cobros de este torneo.");
        equipo.setInscripcionPagada(Boolean.TRUE.equals(pagada));
        return equipoRepositorio.save(equipo);
    }
}
