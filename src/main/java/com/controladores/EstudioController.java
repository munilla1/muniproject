package com.controladores;

import com.repository.ProductoRepository;
import com.service.AzureBlobService;
import com.service.PaymentService;
import com.stripe.exception.StripeException;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Semaphore;

@Controller
public class EstudioController {
    private final PaymentService pagos;
    private final ProductoRepository productos;
    private final AzureBlobService azure;
    private final Optional<TutorService> proveedor;
    private final Semaphore plazas = new Semaphore(1);

    public EstudioController(
            PaymentService pagos,
            ProductoRepository productos,
            AzureBlobService azure,
            Optional<TutorService> proveedor) {
        this.pagos = pagos;
        this.productos = productos;
        this.azure = azure;
        this.proveedor = proveedor;
    }

    @PostMapping("/perfil/estudiar")
    public String estudiar(
            @RequestParam("productoId") Long id,
            @RequestParam("paymentIntentId") String pago,
            @RequestParam("pregunta") String pregunta,
            Model vista,
            @RequestParam(name = "aceptoIA", defaultValue = "false") boolean acepto) {
        if (proveedor.isEmpty()) return aviso(vista, "El tutor está desactivado.");
        var tutor = proveedor.get();
        if (tutor.externo() && !acepto)
            return aviso(vista, "Confirma el envío a OpenAI antes de continuar.");
        if (pregunta.isBlank() || pregunta.length() > 600)
            return aviso(vista, "Escribe una pregunta de hasta 600 caracteres.");
        if (!plazas.tryAcquire())
            return aviso(vista, "El asistente está ocupado. Prueba en un momento.");
        try {
            if (!pagos.puedeDescargar(pago, id))
                throw new AccessDeniedException("Compra no autorizada");
            var producto =
                    productos
                            .findById(id)
                            .orElseThrow(() -> new AccessDeniedException("Producto no disponible"));
            String texto = extraer(azure.leerPdfEstudio(producto.getRutaArchivo()), pregunta);
            vista.addAttribute("titulo", producto.getNombre());
            vista.addAttribute("pregunta", pregunta);
            vista.addAttribute("productoId", id);
            vista.addAttribute("paymentIntentId", pago);
            vista.addAttribute("respuesta", tutor.consultar(texto, pregunta));
            return "estudio";
        } catch (AccessDeniedException e) {
            throw e;
        } catch (StripeException e) {
            return aviso(vista, "No se pudo verificar la compra. Vuelve a tu biblioteca.");
        } catch (IOException e) {
            return aviso(
                    vista,
                    "Se necesita un PDF con texto seleccionable de hasta 10 MiB, 100 páginas.");
        } catch (TutorService.Limite e) {
            return aviso(
                    vista,
                    "Límite diario alcanzado. Vuelve a intentarlo después de las 00:00 UTC.");
        } catch (TutorService.NoDisponible e) {
            if (tutor.externo())
                return aviso(vista, "OpenAI no pudo completar la consulta. Inténtalo más tarde.");
            return aviso(
                    vista, "Comprueba que Ollama está abierto y que el modelo está descargado.");
        } catch (RuntimeException e) {
            return aviso(vista, "No se pudo preparar la consulta. Vuelve a tu biblioteca.");
        } finally {
            plazas.release();
        }
    }

    private String aviso(Model vista, String mensaje) {
        vista.addAttribute("aviso", mensaje);
        return "estudio";
    }

    static String extraer(byte[] pdf, String pregunta) throws IOException {
        if (pdf.length > 10 * 1024 * 1024) throw new IOException();
        try (var doc = Loader.loadPDF(pdf)) {
            if (doc.getNumberOfPages() > 100
                    || !doc.getCurrentAccessPermission().canExtractContent())
                throw new IOException();
            var lector = new PDFTextStripper();
            record Parte(int pagina, String contenido, long puntos) {}
            var partes = new ArrayList<Parte>();
            var palabras =
                    Arrays.stream(pregunta.toLowerCase(Locale.ROOT).split("[^\\p{L}0-9]+"))
                            .filter(t -> t.length() >= 4)
                            .distinct()
                            .toList();
            int total = 0;
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                lector.setStartPage(i);
                lector.setEndPage(i);
                String pagina = lector.getText(doc).strip();
                if (pagina.isBlank()) continue;
                total += pagina.length();
                if (total > 1500000) throw new IOException();
                for (int j = 0; j < pagina.length(); j += 1400) {
                    String trozo = pagina.substring(j, Math.min(j + 1400, pagina.length()));
                    String minusculas = trozo.toLowerCase(Locale.ROOT);
                    partes.add(
                            new Parte(
                                    i,
                                    trozo,
                                    palabras.stream().filter(minusculas::contains).count()));
                }
            }
            if (partes.isEmpty()) throw new IOException();
            if (partes.size() > 7 && partes.stream().allMatch(t -> t.puntos() == 0)) {
                var muestra = new ArrayList<Parte>();
                for (int k = 0; k < 7; k++) muestra.add(partes.get(k * (partes.size() - 1) / 6));
                partes = muestra;
            }
            var texto = new StringBuilder();
            partes.stream()
                    .sorted(Comparator.comparingLong(Parte::puntos).reversed())
                    .limit(7)
                    .sorted(Comparator.comparingInt(Parte::pagina))
                    .forEach(
                            t ->
                                    texto.append("[Página ")
                                            .append(t.pagina())
                                            .append("]\n")
                                            .append(t.contenido())
                                            .append("\n"));
            return texto.toString();
        }
    }
}
