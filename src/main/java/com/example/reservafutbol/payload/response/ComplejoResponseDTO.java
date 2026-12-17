package com.example.reservafutbol.payload.response;

import com.example.reservafutbol.Modelo.Complejo;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ComplejoResponseDTO {
    private Long id;
    private String nombre;
    private String slug;
    private String descripcion;
    private String descripcionCorta;
    private String tipoDeporte;
    private String colorPrimario;
    private Boolean activo;
    private Integer duracionTurnoMinutos;

    // Políticas de Cobro
    private Double porcentajeSena;
    private Boolean permiteSena;
    private Boolean permitePagoTotal;
    private Boolean permiteTransferencia;
    private Boolean permiteEfectivo;

    // Datos Bancarios
    private String aliasBancario;
    private String cbuBancario;
    private String bancoNombre;
    private String titularCuenta;
    private String cuitTitular;

    private String ubicacion;
    private Double latitud;
    private Double longitud;
    private String googleMapsUrl;
    private String telefono;
    private String portadaUrl;
    private List<String> carruselUrls;
    private LocalTime horarioApertura;
    private LocalTime horarioCierre;
    private String propietarioUsername;
    private Map<String, Integer> canchaCounts;
    private Map<String, Double> canchaPrices;
    private Map<String, Integer> canchaDurations;
    private LocalTime horaInicioPico;
    private LocalTime horaFinPico;
    private Map<String, Double> canchaPricesPico;
    private Integer descuentoHorarioVallePct;
    private LocalTime horaInicioValle;
    private LocalTime horaFinValle;
    private Map<String, Double> adicionalesPrecios;
    private Map<String, String> canchaSurfaces;
    private Map<String, Boolean> canchaIluminacion;
    private Map<String, Boolean> canchaTecho;
    private List<String> serviciosIncluidos;
    private String layout3dJson;

    public ComplejoResponseDTO(Complejo complejo) {
        this.id = complejo.getId();
        this.nombre = complejo.getNombre();
        this.slug = complejo.getSlug();
        this.descripcion = complejo.getDescripcion();
        this.descripcionCorta = complejo.getDescripcionCorta();
        this.tipoDeporte = complejo.getTipoDeporte();
        this.colorPrimario = complejo.getColorPrimario();
        this.activo = complejo.getActivo();
        this.duracionTurnoMinutos = complejo.getDuracionTurnoMinutos();

        this.porcentajeSena = complejo.getPorcentajeSena() != null ? complejo.getPorcentajeSena() : 50.0;
        this.permiteSena = complejo.getPermiteSena() != null ? complejo.getPermiteSena() : true;
        this.permitePagoTotal = complejo.getPermitePagoTotal() != null ? complejo.getPermitePagoTotal() : true;
        this.permiteTransferencia = complejo.getPermiteTransferencia() != null ? complejo.getPermiteTransferencia() : true;
        this.permiteEfectivo = complejo.getPermiteEfectivo() != null ? complejo.getPermiteEfectivo() : true;

        this.aliasBancario = complejo.getAliasBancario();
        this.cbuBancario = complejo.getCbuBancario();
        this.bancoNombre = complejo.getBancoNombre();
        this.titularCuenta = complejo.getTitularCuenta();
        this.cuitTitular = complejo.getCuitTitular();

        this.ubicacion = complejo.getUbicacion();
        this.latitud = complejo.getLatitud();
        this.longitud = complejo.getLongitud();
        this.googleMapsUrl = complejo.getGoogleMapsUrl();
        this.telefono = complejo.getTelefono();

        if (complejo.getPortadaUrl() != null && !complejo.getPortadaUrl().isBlank()) {
            this.portadaUrl = complejo.getPortadaUrl();
        } else if (complejo.getFotoUrlsPorResolucion() != null && complejo.getFotoUrlsPorResolucion().containsKey("thumbnail")) {
            this.portadaUrl = complejo.getFotoUrlsPorResolucion().get("thumbnail");
        } else if (complejo.getFotoUrls() != null && !complejo.getFotoUrls().isEmpty()) {
            this.portadaUrl = complejo.getFotoUrls().get(0);
        } else {
            this.portadaUrl = null;
        }

        if (complejo.getFotoUrlsPorResolucion() != null) {
            this.carruselUrls = complejo.getFotoUrlsPorResolucion().entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("carousel_"))
                    .map(Map.Entry::getValue)
                    .collect(Collectors.toList());
        } else {
            this.carruselUrls = Collections.emptyList();
        }

        this.horarioApertura = complejo.getHorarioApertura();
        this.horarioCierre = complejo.getHorarioCierre();
        this.propietarioUsername = complejo.getPropietario() != null ? complejo.getPropietario().getUsername() : null;
        this.canchaCounts = complejo.getCanchaCounts();
        this.canchaPrices = complejo.getCanchaPrices();
        this.canchaDurations = complejo.getCanchaDurations();
        this.horaInicioPico = complejo.getHoraInicioPico();
        this.horaFinPico = complejo.getHoraFinPico();
        this.canchaPricesPico = complejo.getCanchaPricesPico();
        this.descuentoHorarioVallePct = complejo.getDescuentoHorarioVallePct() != null ? complejo.getDescuentoHorarioVallePct() : 0;
        this.horaInicioValle = complejo.getHoraInicioValle();
        this.horaFinValle = complejo.getHoraFinValle();
        this.adicionalesPrecios = complejo.getAdicionalesPrecios();
        this.canchaSurfaces = complejo.getCanchaSurfaces();
        this.canchaIluminacion = complejo.getCanchaIluminacion();
        this.canchaTecho = complejo.getCanchaTecho();
        this.serviciosIncluidos = complejo.getServiciosIncluidos() != null
                ? new ArrayList<>(complejo.getServiciosIncluidos())
                : Collections.emptyList();
        this.layout3dJson = complejo.getLayout3dJson();
    }
}
