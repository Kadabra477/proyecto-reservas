package com.example.reservafutbol.Configuracion;

import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class DotenvLoader {

    private static final Logger log = LoggerFactory.getLogger(DotenvLoader.class);

    @PostConstruct
    public void init() {
        try {
            Dotenv dotenv = Dotenv.configure()
                    .ignoreIfMissing()
                    .ignoreIfMalformed()
                    .load();

            dotenv.entries().forEach(entry -> {
                String key = entry.getKey();
                String value = entry.getValue();
                if (key != null && value != null) {
                    System.setProperty(key, value);
                    if (key.contains("SECRET") || key.contains("PASSWORD") || key.contains("KEY") || key.contains("TOKEN")) {
                        log.debug("Cargada variable de entorno segura: [{} = ********]", key);
                    } else {
                        log.debug("Cargada variable de entorno: [{} = {}]", key, value);
                    }
                }
            });
            log.info("DotenvLoader inicializado correctamente.");
        } catch (Exception e) {
            log.warn("No se pudo cargar el archivo .env o no está presente. Usando valores predeterminados de application.properties: {}", e.getMessage());
        }
    }
}
