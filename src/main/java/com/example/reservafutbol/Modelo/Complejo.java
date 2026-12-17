package com.example.reservafutbol.Modelo;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "complejos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Complejo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @Column(unique = true)
    private String slug;

    private String descripcion;
    private String descripcionCorta;
    private String tipoDeporte = "FUTBOL";
    private String colorPrimario = "#16a34a";
    private Boolean activo = true;
    private Integer duracionTurnoMinutos = 60;

    // Políticas de Cobro (Seña vs Total)
    private Double porcentajeSena = 50.0;
    private Boolean permiteSena = true;
    private Boolean permitePagoTotal = true;
    private Boolean permiteTransferencia = true;
    private Boolean permiteEfectivo = true;

    // Datos Bancarios para Transferencias
    private String aliasBancario;
    private String cbuBancario;
    private String bancoNombre;
    private String titularCuenta;
    private String cuitTitular;

    private String ubicacion;
    private Double latitud;
    private Double longitud;

    @Column(name = "google_maps_url", length = 500)
    private String googleMapsUrl;

    private String telefono;

    @Column(name = "portada_url", columnDefinition = "TEXT")
    private String portadaUrl;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_fotos", joinColumns = @JoinColumn(name = "complejo_id"))
    @Column(name = "foto_url")
    private List<String> fotoUrls = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_fotos_resoluciones", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_resolucion")
    @Column(name = "foto_url")
    private Map<String, String> fotoUrlsPorResolucion = new HashMap<>();

    @Column(nullable = false)
    private LocalTime horarioApertura;

    @Column(nullable = false)
    private LocalTime horarioCierre;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "propietario_id")
    private User propietario;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_counts", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "cantidad")
    private Map<String, Integer> canchaCounts = new HashMap<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_prices", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "precio_por_hora")
    private Map<String, Double> canchaPrices = new HashMap<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_durations", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "duracion_minutos")
    private Map<String, Integer> canchaDurations = new HashMap<>();

    public int obtenerDuracionParaTipo(String tipoCancha) {
        if (tipoCancha != null && canchaDurations != null && !canchaDurations.isEmpty()) {
            String target = normalizarClaveDeporte(tipoCancha);
            for (Map.Entry<String, Integer> entry : canchaDurations.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() >= 30) {
                    if (entry.getKey().equalsIgnoreCase(tipoCancha.trim())
                            || normalizarClaveDeporte(entry.getKey()).equals(target)) {
                        return entry.getValue();
                    }
                }
            }
        }
        return (duracionTurnoMinutos != null && duracionTurnoMinutos >= 30) ? duracionTurnoMinutos : 60;
    }

    private static String normalizarClaveDeporte(String input) {
        if (input == null) return "";
        return java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase().trim();
    }

    @Column(name = "hora_inicio_pico")
    private LocalTime horaInicioPico;

    @Column(name = "hora_fin_pico")
    private LocalTime horaFinPico;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_prices_pico", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "precio_pico_por_hora")
    private Map<String, Double> canchaPricesPico = new HashMap<>();

    @Column(name = "descuento_horario_valle_pct")
    private Integer descuentoHorarioVallePct = 0;

    @Column(name = "hora_inicio_valle")
    private LocalTime horaInicioValle;

    @Column(name = "hora_fin_valle")
    private LocalTime horaFinValle;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_adicionales", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "nombre_adicional")
    @Column(name = "precio_adicional")
    private Map<String, Double> adicionalesPrecios = new HashMap<>();

    public boolean esHorarioValle(LocalTime hora) {
        if (hora == null || horaInicioValle == null || horaFinValle == null
                || descuentoHorarioVallePct == null || descuentoHorarioVallePct <= 0) {
            return false;
        }
        if (horaFinValle.isAfter(horaInicioValle)) {
            return !hora.isBefore(horaInicioValle) && hora.isBefore(horaFinValle);
        }
        return !hora.isBefore(horaInicioValle) || hora.isBefore(horaFinValle);
    }

    public Double obtenerPrecioParaHorario(String tipoCancha, LocalTime hora) {
        if (tipoCancha == null) return null;
        if (hora != null && horaInicioPico != null && horaFinPico != null && canchaPricesPico != null && canchaPricesPico.containsKey(tipoCancha)) {
            boolean esPico;
            if (horaFinPico.isAfter(horaInicioPico)) {
                esPico = !hora.isBefore(horaInicioPico) && hora.isBefore(horaFinPico);
            } else {
                esPico = !hora.isBefore(horaInicioPico) || hora.isBefore(horaFinPico);
            }
            if (esPico) {
                Double precioPico = canchaPricesPico.get(tipoCancha);
                if (precioPico != null && precioPico > 0) {
                    return precioPico;
                }
            }
        }
        if (canchaPrices != null && canchaPrices.containsKey(tipoCancha)) {
            return canchaPrices.get(tipoCancha);
        }
        return null;
    }

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_surfaces", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "superficie")
    private Map<String, String> canchaSurfaces = new HashMap<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_iluminacion", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "iluminacion")
    private Map<String, Boolean> canchaIluminacion = new HashMap<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_cancha_techo", joinColumns = @JoinColumn(name = "complejo_id"))
    @MapKeyColumn(name = "tipo_cancha")
    @Column(name = "techo")
    private Map<String, Boolean> canchaTecho = new HashMap<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "complejo_servicios", joinColumns = @JoinColumn(name = "complejo_id"))
    @Column(name = "servicio")
    private List<String> serviciosIncluidos = new ArrayList<>();

    @Column(name = "layout_3d_json", columnDefinition = "TEXT")
    private String layout3dJson;

    public Complejo(String nombre, String ubicacion, String telefono, LocalTime horarioApertura, LocalTime horarioCierre) {
        this.nombre = nombre;
        this.ubicacion = ubicacion;
        this.telefono = telefono;
        this.horarioApertura = horarioApertura;
        this.horarioCierre = horarioCierre;
    }
}
