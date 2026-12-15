package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.AvisoPartido;
import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.AvisoPartidoRepositorio;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class AvisoPartidoServicio {

    private static final Logger log = LoggerFactory.getLogger(AvisoPartidoServicio.class);

    @Autowired
    private AvisoPartidoRepositorio avisoRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Transactional(readOnly = true)
    public List<AvisoPartido> listarProximos() {
        return avisoRepositorio.findByActivoTrueAndFechaGreaterThanEqualOrderByFechaAscHoraAsc(LocalDate.now());
    }

    @Transactional(readOnly = true)
    public List<AvisoPartido> listarPorComplejo(Long complejoId) {
        return avisoRepositorio.findByComplejoIdAndActivoTrueOrderByFechaAscHoraAsc(complejoId);
    }

    @Transactional
    public AvisoPartido crearAviso(Long complejoId, AvisoPartido aviso, String username) {
        if (username == null || username.isBlank() || "anonymousUser".equals(username)) {
            throw new SecurityException("Debés iniciar sesión para publicar un aviso de 'Me Falta 1'.");
        }
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));

        User creador = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));

        aviso.setComplejo(complejo);
        aviso.setCreador(creador);
        if (aviso.getCreadorNombre() == null || aviso.getCreadorNombre().isBlank()) {
            aviso.setCreadorNombre(creador.getNombreCompleto() != null ? creador.getNombreCompleto() : creador.getUsername());
        }
        aviso.setActivo(true);
        log.info("Creando aviso 'Me Falta 1' para el día {} {} en {}", aviso.getFecha(), aviso.getHora(), complejo.getNombre());
        return avisoRepositorio.save(aviso);
    }

    @Transactional
    public void cerrarAviso(Long avisoId, String requesterUsername) {
        if (requesterUsername == null || requesterUsername.isBlank() || "anonymousUser".equals(requesterUsername)) {
            throw new SecurityException("Debés iniciar sesión para cerrar este aviso.");
        }
        AvisoPartido aviso = avisoRepositorio.findById(avisoId)
                .orElseThrow(() -> new IllegalArgumentException("Aviso no encontrado con ID: " + avisoId));

        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        boolean isAdmin = requester.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        boolean isCreador = aviso.getCreador() != null && aviso.getCreador().getId().equals(requester.getId());
        boolean isComplexManager = ComplejoAccessUtil.tienePermisoGestion(aviso.getComplejo(), requester);

        if (!isAdmin && !isCreador && !isComplexManager) {
            throw new SecurityException("Solo el creador del aviso o un administrador puede cerrarlo.");
        }

        aviso.setActivo(false);
        avisoRepositorio.save(aviso);
        log.info("Aviso 'Me Falta 1' ID {} cerrado por {}.", avisoId, requesterUsername);
    }
}
