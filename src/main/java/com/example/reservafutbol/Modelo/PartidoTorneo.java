package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "partidos_torneo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PartidoTorneo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "torneo_id", nullable = false)
    @JsonIgnore
    private Torneo torneo;

    @Column(nullable = false)
    @Builder.Default
    private Integer numeroFecha = 1;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "equipo_local_id", nullable = false)
    private EquipoTorneo equipoLocal;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "equipo_visitante_id", nullable = false)
    private EquipoTorneo equipoVisitante;

    private Integer golesLocal;
    private Integer golesVisitante;

    private LocalDateTime fechaHoraProgramada;
    private String canchaNombre;

    @Column(nullable = false)
    @Builder.Default
    private String estado = "PROGRAMADO"; // "PROGRAMADO" | "FINALIZADO"
}
