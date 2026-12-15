package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "lista_espera_turnos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ListaEsperaTurno {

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

    @JsonProperty("complejoSlug")
    public String getComplejoSlug() {
        return complejo != null ? complejo.getSlug() : null;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    @JsonIgnore
    private User usuario;

    @Column(nullable = false)
    private String nombreCliente;

    @Column(nullable = false)
    private String email;

    private String telefono;

    @Column(nullable = false)
    private String tipoCancha;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private LocalTime hora;

    @Column(nullable = false)
    @Builder.Default
    private Boolean notificado = false;

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime fechaCreacion = LocalDateTime.now();
}
