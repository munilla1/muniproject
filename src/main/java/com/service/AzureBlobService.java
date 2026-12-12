package com.service;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.sas.BlobSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.common.sas.SasProtocol;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class AzureBlobService {

    private final BlobServiceClient blobServiceClient;

    @Value("${azure.storage.sas.minutes:5}")
    private int sasExpiryMinutes;

    // =====================================================
    // CONSTRUCTOR
    // =====================================================

    public AzureBlobService(
            @Value("${azure.storage.connection-string}")
            String connectionString
    ) {

        this.blobServiceClient = new BlobServiceClientBuilder()
                .connectionString(connectionString)
                .buildClient();
    }

    // =====================================================
    // SUBIR ARCHIVOS A AZURE BLOB STORAGE
    // =====================================================

    /**
     * Sube un archivo a un contenedor de Azure.
     * Compatible con los contenedores imagenes y productos.
     */
    public String subirArchivo(
            MultipartFile file,
            String containerName
    ) throws IOException {

        // 1. Validar el archivo
        if (file == null || file.isEmpty()) {

            throw new IllegalArgumentException(
                    "El archivo está vacío o no es válido."
            );
        }

        // 2. Obtener el contenedor
        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(
                        containerName
                );

        // 3. Crear el contenedor si no existe
        containerClient.createIfNotExists();

        // 4. Obtener y limpiar el nombre original
        String nombreOriginal = limpiarNombreArchivo(
                file.getOriginalFilename()
        );

        // 5. Generar un nombre único
        String nombreArchivo =
                UUID.randomUUID() + "-" + nombreOriginal;

        // 6. Obtener el cliente del archivo
        BlobClient blobClient =
                containerClient.getBlobClient(nombreArchivo);

        // 7. Configurar el tipo de contenido
        String contentType = file.getContentType();

        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        BlobHttpHeaders headers = new BlobHttpHeaders()
                .setContentType(contentType);

        // 8. Subir el archivo
        try (InputStream inputStream = file.getInputStream()) {

            blobClient.upload(
                    inputStream,
                    file.getSize(),
                    false
            );
        }

        // 9. Establecer las cabeceras
        blobClient.setHttpHeaders(headers);

        // 10. Devolver la URL del archivo sin token SAS
        return blobClient.getBlobUrl();
    }

    // =====================================================
    // DESCARGA DIRECTA DESDE AZURE
    // =====================================================

    /**
     * Obtiene el contenido de un archivo como byte[].
     * Utilizar únicamente después de comprobar los permisos.
     */
    public byte[] downloadFile(
            String containerName,
            String fileName
    ) throws IOException {

        String blobName = normalizarNombreBlob(
                fileName,
                containerName
        );

        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(
                        containerName
                );

        BlobClient blobClient =
                containerClient.getBlobClient(blobName);

        if (!blobClient.exists()) {

            throw new IllegalStateException(
                    "El archivo solicitado no existe."
            );
        }

        try (ByteArrayOutputStream outputStream =
                     new ByteArrayOutputStream()) {

            blobClient.downloadStream(outputStream);

            return outputStream.toByteArray();
        }
    }

    // =====================================================
    // GENERAR URL SAS PARA DESCARGA
    // =====================================================

    /**
     * Genera un enlace temporal de descarga.
     * Obtiene automáticamente el nombre original del archivo.
     */
    public String generarSasUrl(
            String containerName,
            String fileName
    ) {

        String blobName = normalizarNombreBlob(
                fileName,
                containerName
        );

        return generarSasUrl(
                containerName,
                blobName,
                extraerNombreDescarga(blobName)
        );
    }

    /**
     * Genera un enlace SAS temporal con nombre de descarga
     * personalizado, acceso de lectura y HTTPS obligatorio.
     */
    public String generarSasUrl(
            String containerName,
            String fileName,
            String downloadFileName
    ) {

        // 1. Obtener el nombre real del blob
        String blobName = normalizarNombreBlob(
                fileName,
                containerName
        );

        // 2. Obtener el contenedor
        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(
                        containerName
                );

        // 3. Obtener el archivo
        BlobClient blobClient =
                containerClient.getBlobClient(blobName);

        // 4. Comprobar que existe
        if (!blobClient.exists()) {

            throw new IllegalStateException(
                    "El archivo solicitado no existe."
            );
        }

        // 5. Permitir únicamente lectura
        BlobSasPermission permission =
                new BlobSasPermission()
                        .setReadPermission(true);

        // 6. Configurar la caducidad
        OffsetDateTime expiryTime =
                obtenerFechaCaducidad();

        // 7. Preparar el nombre de descarga
        String nombreDescarga =
                extraerNombreDescarga(downloadFileName);

        String responseDisposition = ContentDisposition
                .attachment()
                .filename(
                        nombreDescarga,
                        StandardCharsets.UTF_8
                )
                .build()
                .toString();

        // 8. Configurar los permisos SAS
        BlobServiceSasSignatureValues sasValues =
                new BlobServiceSasSignatureValues(
                        expiryTime,
                        permission
                )
                .setProtocol(SasProtocol.HTTPS_ONLY)
                .setContentDisposition(responseDisposition)
                .setCacheControl("private, no-store");

        // 9. Generar el token SAS
        String sasToken = blobClient.generateSas(sasValues);

        // 10. Devolver la URL temporal
        return blobClient.getBlobUrl() + "?" + sasToken;
    }

    // =====================================================
    // GENERAR URL SAS PARA VISUALIZACIÓN
    // =====================================================

    /**
     * Genera una URL SAS temporal para visualizar un archivo
     * en el navegador sin forzar su descarga.
     */
    public String generarSasUrlVisualizacion(
            String containerName,
            String fileName
    ) {

        // 1. Obtener el nombre real del blob
        String blobName = normalizarNombreBlob(
                fileName,
                containerName
        );

        // 2. Obtener el contenedor
        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(
                        containerName
                );

        // 3. Obtener el archivo
        BlobClient blobClient =
                containerClient.getBlobClient(blobName);

        // 4. Comprobar que existe
        if (!blobClient.exists()) {

            throw new IllegalStateException(
                    "El archivo solicitado no existe."
            );
        }

        // 5. Permitir únicamente lectura
        BlobSasPermission permission =
                new BlobSasPermission()
                        .setReadPermission(true);

        // 6. Configurar la caducidad
        OffsetDateTime expiryTime =
                obtenerFechaCaducidad();

        // 7. Configurar visualización en el navegador
        BlobServiceSasSignatureValues sasValues =
                new BlobServiceSasSignatureValues(
                        expiryTime,
                        permission
                )
                .setProtocol(SasProtocol.HTTPS_ONLY)
                .setContentDisposition("inline")
                .setCacheControl("private, no-store");

        // 8. Generar el token SAS
        String sasToken = blobClient.generateSas(sasValues);

        // 9. Devolver la URL temporal
        return blobClient.getBlobUrl() + "?" + sasToken;
    }

    // =====================================================
    // ELIMINAR ARCHIVO
    // =====================================================

    /**
     * Elimina un archivo de Azure si existe.
     */
    public void eliminarArchivo(
            String containerName,
            String fileName
    ) {

        String blobName = normalizarNombreBlob(
                fileName,
                containerName
        );

        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(
                        containerName
                );

        BlobClient blobClient =
                containerClient.getBlobClient(blobName);

        blobClient.deleteIfExists();
    }

    // =====================================================
    // ELIMINAR ARCHIVO DESDE SU URL
    // =====================================================

    /**
     * Elimina un archivo utilizando la URL almacenada
     * en la base de datos.
     */
    public void eliminarBlobDesdeUrl(
            String blobUrl,
            String containerName
    ) {

        if (blobUrl == null || blobUrl.isBlank()) {
            return;
        }

        eliminarArchivo(containerName, blobUrl);
    }

    // =====================================================
    // FECHA DE CADUCIDAD DEL TOKEN SAS
    // =====================================================

    /**
     * Calcula la fecha de expiración del token SAS en UTC.
     */
    private OffsetDateTime obtenerFechaCaducidad() {

        if (sasExpiryMinutes <= 0) {

            throw new IllegalStateException(
                    "La duración del token SAS debe ser positiva."
            );
        }

        return OffsetDateTime.now(ZoneOffset.UTC)
                .plusMinutes(sasExpiryMinutes);
    }

    // =====================================================
    // NORMALIZAR NOMBRE DEL BLOB
    // =====================================================

    /**
     * Permite utilizar tanto nombres de archivo como URLs
     * completas de Azure Blob Storage.
     *
     * Conserva las subcarpetas y elimina los parámetros SAS
     * cuando recibe una URL.
     */
    private String normalizarNombreBlob(
            String fileNameOrUrl,
            String containerName
    ) {

        if (fileNameOrUrl == null ||
                fileNameOrUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "El nombre del archivo no es válido."
            );
        }

        // Si ya recibimos un nombre de blob, devolverlo
        if (!fileNameOrUrl.regionMatches(
                    true, 0, "http://", 0, 7)
                && !fileNameOrUrl.regionMatches(
                    true, 0, "https://", 0, 8)) {

            return fileNameOrUrl;
        }

        // Obtener la URL recibida
        URI blobUri = URI.create(fileNameOrUrl);

        // Obtener la URL real del contenedor configurado
        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(
                        containerName
                );

        URI containerUri = URI.create(
                containerClient.getBlobContainerUrl()
        );

        // Comprobar que pertenece a nuestra cuenta de Azure
        if (blobUri.getHost() == null ||
                !blobUri.getHost().equalsIgnoreCase(
                        containerUri.getHost())) {

            throw new IllegalArgumentException(
                    "La URL no pertenece a la cuenta de Azure."
            );
        }

        String blobPath = blobUri.getPath();

        String containerPath =
                containerUri.getPath() + "/";

        // Comprobar que pertenece al contenedor indicado
        if (blobPath == null ||
                !blobPath.startsWith(containerPath)) {

            throw new IllegalArgumentException(
                    "La URL no pertenece al contenedor indicado."
            );
        }

        // Obtener la ruta relativa al contenedor
        String blobName = blobPath.substring(
                containerPath.length()
        );

        if (blobName.isBlank()) {

            throw new IllegalArgumentException(
                    "No se pudo obtener el nombre del archivo."
            );
        }

        return blobName;
    }

    // =====================================================
    // EXTRAER NOMBRE ORIGINAL PARA LA DESCARGA
    // =====================================================

    /**
     * Elimina el UUID inicial utilizado durante la subida
     * para recuperar el nombre original del archivo.
     */
    private String extraerNombreDescarga(
            String fileNameOrUrl
    ) {

        if (fileNameOrUrl == null ||
                fileNameOrUrl.isBlank()) {

            return "archivo";
        }

        String nombre = fileNameOrUrl;

        // Si recibe una URL, obtener únicamente su ruta
        if (nombre.regionMatches(
                    true, 0, "http://", 0, 7)
                || nombre.regionMatches(
                    true, 0, "https://", 0, 8)) {

            nombre = URI.create(nombre).getPath();
        }

        // Limpiar rutas y caracteres especiales
        nombre = limpiarNombreArchivo(nombre);

        // Eliminar UUID inicial
        nombre = nombre.replaceFirst(
                "(?i)^[0-9a-f]{8}-" +
                "[0-9a-f]{4}-" +
                "[0-9a-f]{4}-" +
                "[0-9a-f]{4}-" +
                "[0-9a-f]{12}-",
                ""
        );

        if (nombre.isBlank()
                || nombre.equals(".")
                || nombre.equals("..")) {

            return "archivo";
        }

        return nombre;
    }

    // =====================================================
    // LIMPIAR NOMBRE DEL ARCHIVO
    // =====================================================

    /**
     * Elimina rutas locales, caracteres de control
     * y caracteres problemáticos del nombre del archivo.
     */
    private String limpiarNombreArchivo(String nombre) {

        if (nombre == null || nombre.isBlank()) {
            return "archivo";
        }

        // Normalizar separadores de Windows y Linux
        nombre = nombre.replace('\\', '/');

        // Obtener únicamente el nombre del archivo
        nombre = nombre.substring(
                nombre.lastIndexOf('/') + 1
        );

        // Sustituir caracteres problemáticos
        nombre = nombre.replaceAll(
                "[\\p{Cntrl}\\\\/:*?\"<>|]",
                "_"
        ).trim();

        if (nombre.isBlank()
                || nombre.equals(".")
                || nombre.equals("..")) {

            return "archivo";
        }

        return nombre;
    }
}