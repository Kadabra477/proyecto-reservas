package com.example.reservafutbol.Servicio;

import com.mercadopago.MercadoPagoConfig;
import com.mercadopago.client.preference.PreferenceBackUrlsRequest;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceItemRequest;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.resources.preference.Preference;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class MercadoPagoService {

    @Value("${backend.url:http://localhost:8080}")
    private String backendUrl;

    @Value("${frontend.url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${mercadopago.notification.url:}")
    private String notificationUrl;

    @Value("${frontend.url.success:http://localhost:3000/pago-exitoso}")
    private String frontendSuccessUrl;

    @Value("${frontend.url.failure:http://localhost:3000/pago-fallido}")
    private String frontendFailureUrl;

    @Value("${frontend.url.pending:http://localhost:3000/pago-pendiente}")
    private String frontendPendingUrl;

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoService.class);

    @Value("${mercadopago.access-token:${MERCADO_PAGO_ACCESS_TOKEN:}}")
    private String accessToken;

    @PostConstruct
    public void init() {
        log.info("Configurando Mercado Pago SDK...");
        if (accessToken != null && !accessToken.isBlank() && !accessToken.contains("0000000000000000")) {
            MercadoPagoConfig.setAccessToken(accessToken);
            log.info("Mercado Pago SDK configurado exitosamente.");
        } else {
            log.warn("Mercado Pago Access Token no configurado o es de prueba. Las operaciones con Mercado Pago requerirán MERCADO_PAGO_ACCESS_TOKEN.");
        }
    }

    public String crearPreferencia(Long reservaId, String pagador, BigDecimal monto) throws MPException, MPApiException {
        if (accessToken == null || accessToken.isBlank() || accessToken.contains("0000000000000000")) {
            log.error("No se puede crear preferencia de pago: Mercado Pago Access Token no está configurado.");
            throw new IllegalStateException("Mercado Pago no está configurado en el servidor.");
        }

        PreferenceClient client = new PreferenceClient();

        // 1. Validar y redondear el monto antes de usarlo
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            log.error("Monto inválido o nulo para la preferencia de Mercado Pago. Reserva ID: {}, Monto recibido: {}", reservaId, monto);
            throw new IllegalArgumentException("El monto de la reserva para Mercado Pago debe ser un número positivo y válido.");
        }
        monto = monto.setScale(2, RoundingMode.HALF_UP);

        // 2. Construir el Item de la reserva
        String itemTitle = "Reserva de cancha";
        if (reservaId != null) {
            itemTitle += " #" + reservaId;
        } else {
            itemTitle += " (ID desconocido)";
        }

        PreferenceItemRequest item = PreferenceItemRequest.builder()
                .id(String.valueOf(reservaId != null ? reservaId : 0))
                .title(itemTitle)
                .description("Reserva realizada por " + (pagador != null ? pagador : "Invitado DondeJuego"))
                .quantity(1)
                .unitPrice(monto)
                .currencyId("ARS")
                .build();

        List<PreferenceItemRequest> items = new ArrayList<>();
        items.add(item);

        // URLs de redirección luego del pago (apuntando al frontend)
        PreferenceBackUrlsRequest backUrls = PreferenceBackUrlsRequest.builder()
                .success(frontendSuccessUrl)
                .failure(frontendFailureUrl)
                .pending(frontendPendingUrl)
                .build();

        PreferenceRequest.PreferenceRequestBuilder requestBuilder = PreferenceRequest.builder()
                .items(items)
                .backUrls(backUrls)
                .externalReference(String.valueOf(reservaId != null ? reservaId : "unknown_reserva"));

        // NOTA TÉCNICA: Mercado Pago RECHAZA la preferencia con error 400 si auto_return se especifica
        // con URLs http://localhost. Solo se agrega si es una URL pública segura (https).
        if (frontendSuccessUrl != null && frontendSuccessUrl.startsWith("https://")) {
            requestBuilder.autoReturn("approved");
        }

        // Mercado Pago también rechaza notification_url si es localhost o IP privada.
        if (notificationUrl != null && notificationUrl.startsWith("https://")) {
            requestBuilder.notificationUrl(notificationUrl);
        }

        PreferenceRequest preferenceRequest = requestBuilder.build();

        try {
            Preference preference = client.create(preferenceRequest);
            return preference.getInitPoint();
        } catch (MPApiException e) {
            String errorContent = "No content available";
            if (e.getApiResponse() != null && e.getApiResponse().getContent() != null) {
                errorContent = e.getApiResponse().getContent();
            } else if (e.getMessage() != null) {
                errorContent = e.getMessage();
            }

            log.error("ERROR API Mercado Pago al crear preferencia para reserva ID {}. Status: {}, Mensaje: {}, Contenido de respuesta: {}",
                    reservaId, e.getStatusCode(), e.getMessage(), errorContent, e);
            throw new MPException("Error en la API de Mercado Pago: " + errorContent, e);
        } catch (MPException e) {
            log.error("Error general de Mercado Pago al crear preferencia para reserva ID {}: {}", reservaId, e.getMessage(), e);
            throw new MPException("Error al crear la preferencia de pago: " + e.getMessage(), e);
        }
    }
}
