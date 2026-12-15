package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.User;

/**
 * Helper centralizado para validar permisos de operación multi-tenant sobre un complejo.
 */
public final class ComplejoAccessUtil {

    private ComplejoAccessUtil() {
    }

    public static boolean tienePermisoGestion(Complejo complejo, User usuario) {
        if (complejo == null || usuario == null) {
            return false;
        }
        boolean isAdmin = usuario.getRoles().stream()
                .anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        if (isAdmin) {
            return true;
        }

        boolean isOwner = usuario.getRoles().stream()
                .anyMatch(r -> r.getName().equals(ERole.ROLE_COMPLEX_OWNER))
                && complejo.getPropietario() != null
                && complejo.getPropietario().getId().equals(usuario.getId());
        if (isOwner) {
            return true;
        }

        boolean isStaff = usuario.getRoles().stream()
                .anyMatch(r -> r.getName().equals(ERole.ROLE_CLUB_STAFF));
        if (isStaff) {
            return usuario.getComplejoAsignadoId() != null
                    && usuario.getComplejoAsignadoId().equals(complejo.getId());
        }
        return false;
    }

    public static void verificarPermisoGestion(Complejo complejo, User usuario, String mensajeError) {
        if (!tienePermisoGestion(complejo, usuario)) {
            throw new SecurityException(mensajeError != null
                    ? mensajeError
                    : "Acceso denegado: No tenés permisos para operar sobre este complejo.");
        }
    }
}
