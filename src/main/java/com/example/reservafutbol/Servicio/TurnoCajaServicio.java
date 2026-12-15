package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.TurnoCaja;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.TurnoCajaRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class TurnoCajaServicio {

    @Autowired
    private TurnoCajaRepositorio turnoCajaRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Transactional(readOnly = true)
    public Optional<TurnoCaja> obtenerTurnoActual(Long complejoId, String requesterUsername) {
        Complejo c = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(c, u, "No tenés permisos para operar la caja de este complejo.");
        return turnoCajaRepositorio.findFirstByComplejoIdAndEstadoOrderByFechaAperturaDesc(complejoId, "ABIERTO");
    }

    @Transactional(readOnly = true)
    public List<TurnoCaja> listarHistorial(Long complejoId, String requesterUsername) {
        Complejo c = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(c, u, "No tenés permisos para ver arqueos de este complejo.");
        return turnoCajaRepositorio.findByComplejoIdOrderByFechaAperturaDesc(complejoId);
    }

    @Transactional
    public TurnoCaja abrirTurno(Long complejoId, BigDecimal montoInicialEfectivo, String observaciones, String requesterUsername) {
        Complejo c = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(c, u, "No tenés permisos para abrir turno de caja.");

        if (turnoCajaRepositorio.findFirstByComplejoIdAndEstadoOrderByFechaAperturaDesc(complejoId, "ABIERTO").isPresent()) {
            throw new IllegalStateException("Ya existe un turno de caja abierto en este complejo. Cerralo antes de abrir uno nuevo.");
        }

        BigDecimal montoInicial = (montoInicialEfectivo != null && montoInicialEfectivo.compareTo(BigDecimal.ZERO) >= 0)
                ? montoInicialEfectivo : BigDecimal.ZERO;

        TurnoCaja turno = TurnoCaja.builder()
                .complejo(c)
                .usuarioApertura(u.getUsername())
                .nombreOperario(u.getNombreCompleto() != null ? u.getNombreCompleto() : u.getUsername())
                .fechaApertura(LocalDateTime.now())
                .montoInicialEfectivo(montoInicial)
                .ingresosEfectivoSistema(BigDecimal.ZERO)
                .ingresosDigitalSistema(BigDecimal.ZERO)
                .egresosSistema(BigDecimal.ZERO)
                .efectivoEsperado(montoInicial)
                .observaciones(observaciones)
                .estado("ABIERTO")
                .build();
        return turnoCajaRepositorio.save(turno);
    }

    @Transactional
    public TurnoCaja cerrarTurno(Long turnoId, BigDecimal efectivoDeclaradoCierre,
                                 BigDecimal ingresosEfectivoSistema, BigDecimal ingresosDigitalSistema,
                                 BigDecimal egresosSistema, String observaciones, String requesterUsername) {
        TurnoCaja turno = turnoCajaRepositorio.findById(turnoId)
                .orElseThrow(() -> new IllegalArgumentException("Turno de caja no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(turno.getComplejo(), u, "No tenés permisos para cerrar este turno.");

        if (!"ABIERTO".equalsIgnoreCase(turno.getEstado())) {
            throw new IllegalStateException("Este turno de caja ya fue cerrado.");
        }

        BigDecimal inicial = turno.getMontoInicialEfectivo() != null ? turno.getMontoInicialEfectivo() : BigDecimal.ZERO;
        BigDecimal ingEfec = ingresosEfectivoSistema != null ? ingresosEfectivoSistema : BigDecimal.ZERO;
        BigDecimal ingDig = ingresosDigitalSistema != null ? ingresosDigitalSistema : BigDecimal.ZERO;
        BigDecimal egr = egresosSistema != null ? egresosSistema : BigDecimal.ZERO;
        BigDecimal esperado = inicial.add(ingEfec).subtract(egr);
        BigDecimal declarado = efectivoDeclaradoCierre != null ? efectivoDeclaradoCierre : esperado;
        BigDecimal diferencia = declarado.subtract(esperado);

        turno.setIngresosEfectivoSistema(ingEfec);
        turno.setIngresosDigitalSistema(ingDig);
        turno.setEgresosSistema(egr);
        turno.setEfectivoEsperado(esperado);
        turno.setEfectivoDeclaradoCierre(declarado);
        turno.setDiferencia(diferencia);
        turno.setUsuarioCierre(u.getUsername());
        turno.setFechaCierre(LocalDateTime.now());
        if (observaciones != null && !observaciones.isBlank()) {
            turno.setObservaciones(observaciones);
        }
        turno.setEstado("CERRADO");
        return turnoCajaRepositorio.save(turno);
    }
}
