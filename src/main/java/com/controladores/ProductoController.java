package com.controladores;

import com.model.Producto;
import com.repository.PaymentRepository;
import com.repository.ProductoRepository;
import com.service.AzureBlobService;
import com.service.CustomUserDetails;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

@Controller
public class ProductoController {

    private final ProductoRepository productoRepository;
    private final AzureBlobService azureBlobService;

    private final PaymentRepository pagos;

    public ProductoController(
            PaymentRepository pagos,
            ProductoRepository productoRepository,
            AzureBlobService azureBlobService) {
        this.pagos = pagos;
        this.productoRepository = productoRepository;
        this.azureBlobService = azureBlobService;
    }

    @GetMapping("/infografias")
    public String verInfografias(Model model) {
        List<Producto> productos =
                productoRepository.findByDisponibleTrue().stream()
                        .map(this::construirProductoParaVista)
                        .toList();

        model.addAttribute("productos", productos);

        return "infografias";
    }

    private Producto construirProductoParaVista(Producto producto) {

        Producto vista = new Producto();

        vista.setId(producto.getId());
        vista.setNombre(producto.getNombre());
        vista.setDescripcion(producto.getDescripcion());
        vista.setPrecio(producto.getPrecio());

        // Mantener la disponibilidad real
        vista.setDisponible(producto.isDisponible());

        if (producto.getRutaImagen() != null
                && !producto.getRutaImagen().isBlank()) {

            vista.setRutaImagen(
                    azureBlobService.generarSasUrlVisualizacion(
                            "imagenes",
                            producto.getRutaImagen()
                    )
            );
        }

        return vista;
    }

    @GetMapping("/admin/subir-producto")
    public String subirProducto() {
        return "admin/subir-producto";
    }

    @PostMapping("/admin/productos/crear")
    public String crearProducto(
            @RequestParam String nombre,
            @RequestParam String descripcion,
            @RequestParam BigDecimal precio,
            @RequestParam("archivoProducto") MultipartFile archivoProducto,
            @RequestParam("imagenProducto") MultipartFile imagenProducto,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) throws IOException {

        // Subir producto a Azure
        String urlArchivoProducto = azureBlobService.subirArchivo(
                archivoProducto,
                "productos"
        );

        // Subir imagen a Azure
        String urlImagen = azureBlobService.subirArchivo(
                imagenProducto,
                "imagenes"
        );

        // Crear producto
        Producto producto = new Producto();

        producto.setNombre(nombre);
        producto.setDescripcion(descripcion);
        producto.setPrecio(precio);
        producto.setDisponible(true);
        producto.setRutaArchivo(urlArchivoProducto);
        producto.setRutaImagen(urlImagen);
        producto.setUsuario(userDetails.getUsuario());

        productoRepository.save(producto);

        return "redirect:/infografias";
    }

    @PostMapping("/admin/productos/eliminar/{id}")
    public String eliminarProducto(@PathVariable Long id) {

        Producto producto =
                productoRepository
                        .findById(id)
                        .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));

        // Conservar el historial y las descargas, incluso durante un pago pendiente.
        if (pagos.existsByProducto_Id(id)) {
            producto.setDisponible(false);
            productoRepository.save(producto);
            return "redirect:/infografias";
        }

        azureBlobService.eliminarBlobDesdeUrl(producto.getRutaArchivo(), "productos");
        azureBlobService.eliminarBlobDesdeUrl(producto.getRutaImagen(), "imagenes");

        // 🔥 Eliminar de BD
        productoRepository.delete(producto);

        return "redirect:/infografias";
    }
}
