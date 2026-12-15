package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ComplejoRepositorio extends JpaRepository<Complejo, Long> {

    Optional<Complejo> findByNombre(String nombre);
    Optional<Complejo> findBySlug(String slug);
    boolean existsBySlug(String slug);
    List<Complejo> findByPropietario(User propietario);
    List<Complejo> findByActivoTrue();
    List<Complejo> findByTipoDeporte(String tipoDeporte);
    List<Complejo> findByTipoDeporteAndActivoTrue(String tipoDeporte);
}
