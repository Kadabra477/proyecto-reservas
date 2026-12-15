package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "torneos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Torneo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "complejo_id", nullable = false)
    @JsonIgnore
    private Complejo complejo;

    @JsonProperty("complejoId")
    public Long getComplejoId() {
        return complejo != null ? complejo.getId() : null;
    }

    @JsonProperty("complejoNombre")
    public String getComplejoNombre() {
        return complejo != null ? complejo.getNombre() : null;
    }

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private String disciplina; // "Fútbol 5", "Fútbol 7", "Pádel 6ta", etc.

    @Column(nullable = false)
    private LocalDate fechaInicio;

    private LocalDate fechaFin;

    @Column(nullable = false)
    private Integer cantidadEquipos;

    @Column(precision = 10, scale = 2)
    private BigDecimal precioInscripcion;

    private String premio;

    @Column(nullable = false)
    @Builder.Default
    private String estado = "INSCRIPCION"; // "INSCRIPCION", "EN_CURSO", "FINALIZADO"

    @OneToMany(mappedBy = "torneo", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @Builder.Default
    private List<EquipoTorneo> equipos = new ArrayList<>();

    @Transient
    @Builder.Default
    private Integer equiposInscriptos = 0;
}
