package com.example.reservafutbol.Modelo;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "turnos_fijos")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TurnoFijo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "complejo_id", nullable = false)
    private Complejo complejo;

    @Column(nullable = false)
    private String tipoCancha;

    @Column(nullable = false)
    private String nombreCanchaAsignada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DayOfWeek diaSemana;

    @Column(nullable = false)
    private LocalTime horaInicio;

    @Column(nullable = false)
    @Builder.Default
    private Integer duracionMinutos = 60;

    @Column(nullable = false)
    private String nombreCliente;

    private String telefono;
    private String email;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precio;

    @Column(nullable = false)
    private LocalDate fechaInicio;

    /** null = turno fijo indefinido (sin fecha de fin) */
    private LocalDate fechaFin;

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;

    private String notas;
}
