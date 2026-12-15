package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "equipos_torneo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipoTorneo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "torneo_id", nullable = false)
    @JsonIgnore
    private Torneo torneo;

    @Column(nullable = false)
    private String nombre;

    private String capitanNombre;

    private String capitanTelefono;

    @Builder.Default
    private Integer puntos = 0;

    @Builder.Default
    private Integer partidosJugados = 0;

    @Builder.Default
    private Integer partidosGanados = 0;

    @Builder.Default
    private Integer partidosEmpatados = 0;

    @Builder.Default
    private Integer partidosPerdidos = 0;

    @Builder.Default
    private Integer golesFavor = 0;

    @Builder.Default
    private Integer golesContra = 0;

    @Builder.Default
    private Integer diferenciaGol = 0;

    @Builder.Default
    private Boolean inscripcionPagada = false;
}
