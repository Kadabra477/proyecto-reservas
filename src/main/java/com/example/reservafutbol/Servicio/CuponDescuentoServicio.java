package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.CuponDescuentoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class CuponDescuentoServicio {

    @Autowired
    private CuponDescuentoRepositorio cuponRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Transactional(readOnly = true)
    public List<CuponDescuento> listarPorComplejo(Long complejoId, String requesterUsername) {
        Complejo c = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(c, u, "No tenés permisos para administrar cupones de este complejo.");
        return cuponRepositorio.findByComplejoIdOrderByIdDesc(complejoId);
    }

    @Transactional
    public CuponDescuento crearCupon(Long complejoId, CuponDescuento req, String requesterUsername) {
        Complejo c = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(c, u, "No tenés permisos para crear cupones en este complejo.");

        if (req.getCodigo() == null || req.getCodigo().isBlank()) {
            throw new IllegalArgumentException("El código del cupón es obligatorio.");
        }
        String codeNorm = req.getCodigo().trim().toUpperCase().replaceAll("\\s+", "");
        if (cuponRepositorio.findByComplejoIdAndCodigoIgnoreCaseAndActivoTrue(complejoId, codeNorm).isPresent()) {
            throw new IllegalStateException("Ya existe un cupón activo con el código " + codeNorm);
        }
        int pct = req.getPorcentajeDescuento() != null ? req.getPorcentajeDescuento() : 10;
        if (pct <= 0 || pct > 80) {
            throw new IllegalArgumentException("El descuento debe estar entre 1% y 80%.");
        }

        CuponDescuento cupon = CuponDescuento.builder()
                .complejo(c)
                .codigo(codeNorm)
                .porcentajeDescuento(pct)
                .descripcion(req.getDescripcion())
                .validoDesde(req.getValidoDesde())
                .validoHasta(req.getValidoHasta())
                .soloHorarioValle(Boolean.TRUE.equals(req.getSoloHorarioValle()))
                .usosMaximos(req.getUsosMaximos() != null && req.getUsosMaximos() > 0 ? req.getUsosMaximos() : 100)
                .usosActuales(0)
                .activo(true)
                .build();
        return cuponRepositorio.save(cupon);
    }

    @Transactional
    public void desactivarCupon(Long cuponId, String requesterUsername) {
        CuponDescuento cupon = cuponRepositorio.findById(cuponId)
                .orElseThrow(() -> new IllegalArgumentException("Cupón no encontrado"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        ComplejoAccessUtil.verificarPermisoGestion(cupon.getComplejo(), u, "No tenés permisos para eliminar este cupón.");
        cupon.setActivo(false);
        cuponRepositorio.save(cupon);
    }

    @Transactional(readOnly = true)
    public CuponDescuento validarCupon(Long complejoId, String codigo, LocalDate fecha, LocalTime hora) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("Ingresá un código de cupón.");
        }
        CuponDescuento cupon = cuponRepositorio.findByComplejoIdAndCodigoIgnoreCaseAndActivoTrue(complejoId, codigo.trim())
                .orElseThrow(() -> new IllegalArgumentException("El cupón ingresado no existe o no está activo para este complejo."));

        LocalDate hoy = fecha != null ? fecha : LocalDate.now();
        if (cupon.getValidoDesde() != null && hoy.isBefore(cupon.getValidoDesde())) {
            throw new IllegalStateException("Este cupón todavía no entró en vigencia.");
        }
        if (cupon.getValidoHasta() != null && hoy.isAfter(cupon.getValidoHasta())) {
            throw new IllegalStateException("Este cupón ya venció.");
        }
        if (cupon.getUsosMaximos() != null && cupon.getUsosActuales() >= cupon.getUsosMaximos()) {
            throw new IllegalStateException("Este cupón alcanzó el límite máximo de usos.");
        }
        if (Boolean.TRUE.equals(cupon.getSoloHorarioValle())) {
            Complejo c = cupon.getComplejo();
            if (hora == null || c == null || !c.esHorarioValle(hora)) {
                throw new IllegalStateException("Este cupón aplica únicamente en horarios promocionales Valle.");
            }
        }
        return cupon;
    }

    @Transactional
    public void registrarUso(CuponDescuento cupon) {
        if (cupon == null) return;
        cupon.setUsosActuales((cupon.getUsosActuales() != null ? cupon.getUsosActuales() : 0) + 1);
        cuponRepositorio.save(cupon);
    }
}
