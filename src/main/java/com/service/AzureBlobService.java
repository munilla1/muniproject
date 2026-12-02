package com.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.sas.BlobSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;

@Service
public class AzureBlobService {

    private final BlobServiceClient blobServiceClient;

    @Value("${azure.storage.sas.minutes:10}")
    private int sasExpiryMinutes;

    public AzureBlobService(
            @Value("${azure.storage.connection-string}") String connectionString
    ) {
        this.blobServiceClient = new BlobServiceClientBuilder()
                .connectionString(connectionString)
                .buildClient();
    }

    /**
     * Sube un archivo a un contenedor concreto (imagenes / productos)
     */
    public String subirArchivo(MultipartFile file, String containerName) throws IOException {

        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(containerName);

        // Crear contenedor si no existe (robusto)
        if (!containerClient.exists()) {
            containerClient.create();
        }

        String nombreArchivo =
                UUID.randomUUID() + "-" + file.getOriginalFilename();

        BlobClient blobClient = containerClient.getBlobClient(nombreArchivo);

        BlobHttpHeaders headers = new BlobHttpHeaders()
                .setContentType(file.getContentType());

        blobClient.upload(file.getInputStream(), file.getSize(), true);
        blobClient.setHttpHeaders(headers);

        return blobClient.getBlobUrl();
    }

    /**
     * Descarga directa (si el contenedor es privado)
     */
    public byte[] downloadFile(String containerName, String fileName) throws IOException {

        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(containerName);

        BlobClient blobClient = containerClient.getBlobClient(fileName);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        blobClient.download(outputStream);

        return outputStream.toByteArray();
    }

    /**
     * Genera URL SAS temporal (para productos privados)
     */
    public String generarSasUrl(String containerName, String fileName) {
        String blobName = normalizarNombreBlob(fileName);
        return generarSasUrl(containerName, blobName, extraerNombreDescarga(fileName));
    }

    public String generarSasUrl(String containerName, String fileName, String downloadFileName) {
        String blobName = normalizarNombreBlob(fileName);
        String nombreDescarga = extraerNombreDescarga(downloadFileName);

        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(containerName);

        BlobClient blobClient = containerClient.getBlobClient(blobName);

        BlobSasPermission permission = new BlobSasPermission()
                .setReadPermission(true);

        OffsetDateTime expiryTime = OffsetDateTime.now().plusMinutes(sasExpiryMinutes);

        String responseDisposition = "attachment; filename=\"" + nombreDescarga + "\"";

        BlobServiceSasSignatureValues sasValues =
            new BlobServiceSasSignatureValues(expiryTime, permission)
                .setContentDisposition(responseDisposition);

        String sasToken = blobClient.generateSas(sasValues);

        return blobClient.getBlobUrl() + "?" + sasToken;
    }

        /**
         * Genera URL SAS temporal para visualización (sin forzar descarga).
         */
        public String generarSasUrlVisualizacion(String containerName, String fileName) {
        String blobName = normalizarNombreBlob(fileName);

        BlobContainerClient containerClient =
            blobServiceClient.getBlobContainerClient(containerName);

        BlobClient blobClient = containerClient.getBlobClient(blobName);

        BlobSasPermission permission = new BlobSasPermission()
            .setReadPermission(true);

        OffsetDateTime expiryTime = OffsetDateTime.now().plusMinutes(sasExpiryMinutes);

        BlobServiceSasSignatureValues sasValues =
            new BlobServiceSasSignatureValues(expiryTime, permission);

        String sasToken = blobClient.generateSas(sasValues);

        return blobClient.getBlobUrl() + "?" + sasToken;
        }
    
    public void eliminarArchivo(String containerName, String fileName) {

        BlobContainerClient containerClient =
                blobServiceClient.getBlobContainerClient(containerName);

        BlobClient blobClient = containerClient.getBlobClient(fileName);

        if (blobClient.exists()) {
            blobClient.delete();
        }
    }

    public void eliminarBlobDesdeUrl(String blobUrl, String containerName) {
        if (blobUrl == null) return;

        String fileName = normalizarNombreBlob(blobUrl);
        eliminarArchivo(containerName, fileName);
    }

    private String normalizarNombreBlob(String fileNameOrUrl) {
        if (fileNameOrUrl == null || fileNameOrUrl.isBlank()) {
            return fileNameOrUrl;
        }

        if (!fileNameOrUrl.startsWith("http://") && !fileNameOrUrl.startsWith("https://")) {
            return fileNameOrUrl;
        }

        String path = URI.create(fileNameOrUrl).getPath();
        int index = path.lastIndexOf('/');
        if (index < 0 || index == path.length() - 1) {
            return fileNameOrUrl;
        }

        return URLDecoder.decode(path.substring(index + 1), StandardCharsets.UTF_8);
    }

    private String extraerNombreDescarga(String fileNameOrUrl) {
        String blobName = normalizarNombreBlob(fileNameOrUrl);
        if (blobName == null || blobName.isBlank()) {
            return "archivo";
        }

        return blobName;
    }

}

