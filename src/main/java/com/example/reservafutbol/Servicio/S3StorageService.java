package com.example.reservafutbol.Servicio;

import com.amazonaws.AmazonServiceException;
import com.amazonaws.SdkClientException;
import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.regions.Regions;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import net.coobird.thumbnailator.Thumbnails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;

@Service
public class S3StorageService {

    private static final Logger log = LoggerFactory.getLogger(S3StorageService.class);

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10 MB
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "pdf");
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/pjpeg", "application/pdf"
    );

    private final AmazonS3 s3Client;
    private final String bucketName;
    private final boolean localFallbackMode;
    private final String localUploadPath = "uploads/";

    public S3StorageService(@Value("${aws.s3.bucket-name:dondejuego-bucket}") String bucketName,
                            @Value("${AWS_ACCESS_KEY_ID:dummy-key}") String awsAccessKeyId,
                            @Value("${AWS_SECRET_ACCESS_KEY:dummy-secret}") String awsSecretAccessKey,
                            @Value("${AWS_REGION_STATIC:us-east-1}") String awsRegionStatic) {

        this.bucketName = bucketName;

        boolean isDummy = awsAccessKeyId == null || awsAccessKeyId.isBlank()
                || awsAccessKeyId.contains("dummy") || awsAccessKeyId.contains("YOUR_AWS")
                || awsSecretAccessKey == null || awsSecretAccessKey.isBlank()
                || awsSecretAccessKey.contains("dummy") || awsSecretAccessKey.contains("your_aws");

        AmazonS3 client = null;
        boolean fallback = isDummy;

        if (!isDummy) {
            try {
                AWSStaticCredentialsProvider credentialsProvider = new AWSStaticCredentialsProvider(
                        new BasicAWSCredentials(awsAccessKeyId, awsSecretAccessKey)
                );
                Regions regionEnum;
                try {
                    regionEnum = Regions.fromName(awsRegionStatic);
                } catch (Exception e) {
                    regionEnum = Regions.US_EAST_1;
                }
                client = AmazonS3ClientBuilder.standard()
                        .withCredentials(credentialsProvider)
                        .withRegion(regionEnum)
                        .build();
                log.info("S3StorageService inicializado con cliente AWS S3 real (Región: {}).", regionEnum.getName());
            } catch (Exception e) {
                log.warn("Error al inicializar cliente AWS S3. Activando almacenamiento local de respaldo: {}", e.getMessage());
                fallback = true;
            }
        } else {
            log.info("Credenciales AWS S3 no configuradas. Modo de almacenamiento local activado en './{}'", localUploadPath);
        }

        this.s3Client = client;
        this.localFallbackMode = fallback;

        // Asegurar que el directorio local de subida exista
        try {
            Files.createDirectories(Paths.get(localUploadPath + "complejos/original"));
            Files.createDirectories(Paths.get(localUploadPath + "complejos/thumbnail"));
            Files.createDirectories(Paths.get(localUploadPath + "comprobantes"));
        } catch (IOException e) {
            log.error("No se pudo crear el directorio local de almacenamiento: {}", e.getMessage());
        }
    }

    /**
     * Valida el archivo: tamaño máximo, extensión y Content-Type permitido.
     */
    private void validarArchivo(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("El archivo no puede ser nulo o vacío.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("El archivo supera el tamaño máximo permitido de 10 MB.");
        }
        String ext = getFileExtension(file);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Extensión de archivo no permitida (." + ext + "). Formatos admitidos: JPG, PNG, WEBP, PDF.");
        }
        String mime = file.getContentType();
        if (mime != null && !ALLOWED_MIME_TYPES.contains(mime.toLowerCase())) {
            throw new IllegalArgumentException("Tipo de contenido no admitido: " + mime);
        }
    }

    private String sanitizePrefix(String prefix) {
        if (prefix == null) return "";
        return prefix.replaceAll("[^a-zA-Z0-9_/-]", "").replaceAll("\\.\\.", "");
    }

    /**
     * Sube un archivo general (comprobante PDF o imagen) a S3 o almacenamiento local.
     */
    public String uploadFile(MultipartFile file, String keyPrefix) throws IOException {
        validarArchivo(file);

        String cleanPrefix = sanitizePrefix(keyPrefix);
        String extension = getFileExtension(file);
        String baseFileName = UUID.randomUUID().toString() + "_" + System.currentTimeMillis() + "." + extension;
        String key = "complejos/" + cleanPrefix + baseFileName;

        if (!localFallbackMode && s3Client != null) {
            try (InputStream is = file.getInputStream()) {
                ObjectMetadata metadata = new ObjectMetadata();
                metadata.setContentLength(file.getSize());
                if (file.getContentType() != null) {
                    metadata.setContentType(file.getContentType());
                }
                s3Client.putObject(new PutObjectRequest(bucketName, key, is, metadata));
                return s3Client.getUrl(bucketName, key).toString();
            } catch (Exception e) {
                log.warn("Fallo al subir a S3, usando almacenamiento local como respaldo: {}", e.getMessage());
            }
        }

        // Fallback local seguro
        Path baseDir = Paths.get(localUploadPath).toAbsolutePath().normalize();
        Path target = baseDir.resolve(cleanPrefix + baseFileName).normalize();
        if (!target.startsWith(baseDir)) {
            throw new SecurityException("Ruta de almacenamiento inválida.");
        }
        Files.createDirectories(target.getParent());
        try (InputStream is = file.getInputStream()) {
            Files.copy(is, target, StandardCopyOption.REPLACE_EXISTING);
        }
        log.info("Archivo almacenado localmente en: {}", target);
        return "/uploads/" + cleanPrefix + baseFileName;
    }

    /**
     * Sube una imagen individual generando versión original y thumbnail optimizada.
     */
    public Map<String, String> uploadImageWithResolutions(MultipartFile multipartFile, String keyPrefix) throws IOException {
        validarArchivo(multipartFile);

        Map<String, String> imageUrls = new HashMap<>();
        String baseFileName = UUID.randomUUID().toString() + "_" + System.currentTimeMillis();

        try (InputStream originalInputStream = multipartFile.getInputStream();
             ByteArrayOutputStream originalOs = new ByteArrayOutputStream()) {

            BufferedImage originalImage = ImageIO.read(originalInputStream);
            if (originalImage == null) {
                throw new IllegalArgumentException("El archivo subido no es una imagen gráfica decodificable.");
            }

            // Versión Original comprimida en JPG
            Thumbnails.of(originalImage)
                    .scale(1.0)
                    .outputFormat("jpg")
                    .outputQuality(0.85)
                    .toOutputStream(originalOs);

            // Versión Thumbnail
            ByteArrayOutputStream thumbnailOs = new ByteArrayOutputStream();
            Thumbnails.of(originalImage)
                    .size(400, 300)
                    .keepAspectRatio(true)
                    .outputFormat("jpg")
                    .outputQuality(0.75)
                    .toOutputStream(thumbnailOs);

            if (!localFallbackMode && s3Client != null) {
                try {
                    String originalKey = "complejos/" + keyPrefix + "original/" + baseFileName + ".jpg";
                    ObjectMetadata origMeta = new ObjectMetadata();
                    origMeta.setContentLength(originalOs.size());
                    origMeta.setContentType("image/jpeg");
                    try (InputStream is = new ByteArrayInputStream(originalOs.toByteArray())) {
                        s3Client.putObject(new PutObjectRequest(bucketName, originalKey, is, origMeta));
                        imageUrls.put("original", s3Client.getUrl(bucketName, originalKey).toString());
                    }

                    String thumbKey = "complejos/" + keyPrefix + "thumbnail/" + baseFileName + ".jpg";
                    ObjectMetadata thumbMeta = new ObjectMetadata();
                    thumbMeta.setContentLength(thumbnailOs.size());
                    thumbMeta.setContentType("image/jpeg");
                    try (InputStream is = new ByteArrayInputStream(thumbnailOs.toByteArray())) {
                        s3Client.putObject(new PutObjectRequest(bucketName, thumbKey, is, thumbMeta));
                        imageUrls.put("thumbnail", s3Client.getUrl(bucketName, thumbKey).toString());
                    }
                    return imageUrls;
                } catch (Exception e) {
                    log.warn("Fallo subida a S3 de imagen con resoluciones, usando local: {}", e.getMessage());
                }
            }

            // Fallback local
            Path origPath = Paths.get(localUploadPath + "complejos/original/" + baseFileName + ".jpg");
            Path thumbPath = Paths.get(localUploadPath + "complejos/thumbnail/" + baseFileName + ".jpg");
            Files.write(origPath, originalOs.toByteArray());
            Files.write(thumbPath, thumbnailOs.toByteArray());

            imageUrls.put("original", "/uploads/complejos/original/" + baseFileName + ".jpg");
            imageUrls.put("thumbnail", "/uploads/complejos/thumbnail/" + baseFileName + ".jpg");
            return imageUrls;

        } catch (IOException e) {
            log.error("Error al procesar la imagen: {}", e.getMessage(), e);
            throw new IOException("Error al procesar la imagen: " + e.getMessage(), e);
        }
    }

    /**
     * Sube múltiples imágenes para carruseles de complejo.
     */
    public List<Map<String, String>> uploadMultipleImagesWithResolutions(MultipartFile[] multipartFiles, String keyPrefix) throws IOException {
        List<Map<String, String>> uploadedImages = new ArrayList<>();
        if (multipartFiles == null || multipartFiles.length == 0) {
            return uploadedImages;
        }

        for (MultipartFile file : multipartFiles) {
            if (file != null && !file.isEmpty()) {
                uploadedImages.add(uploadImageWithResolutions(file, keyPrefix));
            }
        }
        return uploadedImages;
    }

    /**
     * Elimina archivos de S3 o del disco local.
     */
    public void deleteFile(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank()) {
            return;
        }
        if (!localFallbackMode && s3Client != null && fileUrl.contains(bucketName)) {
            try {
                String urlPath = new java.net.URL(fileUrl).getPath();
                String key = urlPath.startsWith("/") ? urlPath.substring(1) : urlPath;
                s3Client.deleteObject(bucketName, key);
                log.info("Archivo eliminado de S3: {}", fileUrl);
                return;
            } catch (Exception e) {
                log.warn("No se pudo eliminar de S3: {}", e.getMessage());
            }
        }

        // Eliminación local si aplica
        if (fileUrl.startsWith("/uploads/")) {
            try {
                Path localFile = Paths.get(localUploadPath + fileUrl.substring("/uploads/".length()));
                Files.deleteIfExists(localFile);
                log.info("Archivo local eliminado: {}", localFile);
            } catch (Exception e) {
                log.warn("No se pudo eliminar archivo local: {}", e.getMessage());
            }
        }
    }

    private String getFileExtension(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && originalFilename.lastIndexOf('.') > 0) {
            return originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase();
        }
        return "jpg";
    }
}
