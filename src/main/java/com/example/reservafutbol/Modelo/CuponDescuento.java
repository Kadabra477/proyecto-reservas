package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "cupones_descuento")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CuponDescuento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "complejo_id", nullable = false)
    @JsonIgnore
    private Complejo complejo;

    @Column(nullable = false)
    private String codigo;

    @Column(nullable = false)
    private Integer porcentajeDescuento; // 1 a 100

    private String descripcion;
    private LocalDate validoDesde;
    private LocalDate validoHasta;

    @Column(nullable = false)
    @Builder.Default
    private Boolean soloHorarioValle = false;

    @Column(nullable = false)
    @Builder.Default
    private Integer usosMaximos = 100;

    @Column(nullable = false)
    @Builder.Default
    private Integer usosActuales = 0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;
}
