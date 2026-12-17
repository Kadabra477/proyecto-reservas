package com.example.reservafutbol.payload.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CrearComplejoWizardRequest {
    // Datos de la cuenta (si no está autenticado previamente)
    private String email;
    private String password;
    private String nombrePropietario;

    // Paso 1: Datos del Complejo
    private String nombre;
    private String direccion;
    private Double latitud;
    private Double longitud;
    private String googleMapsUrl;
    private String telefono;
    private String slug;

    // Paso 2: Canchas y deportes
    private Map<String, Integer> canchaCounts;       // {"Pádel": 2, "Fútbol 5": 2, "Fútbol 7": 1, "Tenis": 0}
    private Map<String, Double> canchaPrices;        // {"Pádel": 22000.0, "Fútbol 5": 20000.0, ...}
    private Map<String, String> canchaSurfaces;      // {"Pádel": "Césped Sintético Azul", ...}
    private Map<String, Boolean> canchaIluminacion;  // {"Pádel": true, ...}
    private Map<String, Boolean> canchaTecho;        // {"Pádel": true, ...}
    private Map<String, Integer> canchaDurations;    // {"Pádel": 90, "Fútbol 5": 60}
    private Integer duracionTurnoMinutos;

    // Paso 3: Horarios y Precios
    private String horaApertura;                     // "08:00"
    private String horaCierre;                       // "23:00"
    private String horaInicioPico;                   // "18:00"
    private String horaFinPico;                     // "23:59"
    private Map<String, Double> canchaPricesPico;
    private Boolean luzNocturna;
    private Double precioLuz;

    // Paso 4: Señas y Cobros
    private Double porcentajeSena;                   // 50.0
    private Boolean permiteSena;
    private Boolean permitePagoTotal;
    private Boolean permiteTransferencia;
    private String aliasBancario;
    private String cbuBancario;

    // Foto de portada, descripción, comodidades y deporte general
    private String tipoDeporte;
    private String portadaUrl;
    private String descripcion;
    private List<String> serviciosIncluidos;
}
