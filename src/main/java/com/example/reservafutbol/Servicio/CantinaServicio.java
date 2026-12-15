package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.*;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.ProductoCantinaRepositorio;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import com.example.reservafutbol.Repositorio.VentaCantinaRepositorio;
import com.example.reservafutbol.payload.request.VentaCantinaRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class CantinaServicio {

    private static final Logger log = LoggerFactory.getLogger(CantinaServicio.class);

    @Autowired
    private ProductoCantinaRepositorio productoRepositorio;

    @Autowired
    private VentaCantinaRepositorio ventaRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    private User requireUser(String username) {
        return usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));
    }

    public List<ProductoCantina> listarProductos(Long complejoId, String requesterUsername) {
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requireUser(requesterUsername),
                "Acceso denegado a la cantina de este complejo.");
        return productoRepositorio.findByComplejoIdAndActivoTrueOrderByCategoriaAscNombreAsc(complejoId);
    }

    @Transactional
    public ProductoCantina guardarProducto(Long complejoId, ProductoCantina producto, String requesterUsername) {
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requireUser(requesterUsername),
                "No tenés permisos para crear productos en este complejo.");
        producto.setComplejo(complejo);
        if (producto.getActivo() == null) producto.setActivo(true);
        if (producto.getStockActual() == null) producto.setStockActual(0);
        if (producto.getStockMinimo() == null) producto.setStockMinimo(5);
        return productoRepositorio.save(producto);
    }

    @Transactional
    public ProductoCantina actualizarStock(Long productoId, int delta, String requesterUsername) {
        ProductoCantina prod = productoRepositorio.findById(productoId)
                .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado con ID: " + productoId));
        ComplejoAccessUtil.verificarPermisoGestion(prod.getComplejo(), requireUser(requesterUsername),
                "No tenés permisos para modificar stock de este complejo.");
        int nuevo = Math.max(0, prod.getStockActual() + delta);
        prod.setStockActual(nuevo);
        log.info("Stock actualizado para producto '{}': nuevo stock = {}", prod.getNombre(), nuevo);
        return productoRepositorio.save(prod);
    }

    @Transactional
    public void eliminarProducto(Long productoId, String requesterUsername) {
        ProductoCantina prod = productoRepositorio.findById(productoId)
                .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado con ID: " + productoId));
        ComplejoAccessUtil.verificarPermisoGestion(prod.getComplejo(), requireUser(requesterUsername),
                "No tenés permisos para eliminar productos de este complejo.");
        prod.setActivo(false);
        productoRepositorio.save(prod);
        log.info("Producto '{}' desactivado de la cantina.", prod.getNombre());
    }

    @Transactional
    public VentaCantina registrarVenta(Long complejoId, VentaCantinaRequest request, String usuario) {
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requireUser(usuario),
                "No tenés permisos para registrar ventas en este complejo.");

        Reserva reserva = null;
        if (request.getReservaId() != null) {
            reserva = reservaRepositorio.findById(request.getReservaId()).orElse(null);
        }

        VentaCantina venta = VentaCantina.builder()
                .complejo(complejo)
                .reserva(reserva)
                .fechaHora(LocalDateTime.now())
                .total(request.getTotal() != null ? request.getTotal() : BigDecimal.ZERO)
                .metodoPago(request.getMetodoPago() != null ? request.getMetodoPago() : "EFECTIVO")
                .cobradoPor(usuario)
                .items(new ArrayList<>())
                .build();

        if (request.getItems() != null) {
            for (VentaCantinaRequest.ItemVentaRequest itemReq : request.getItems()) {
                int cant = (itemReq.getCantidad() != null && itemReq.getCantidad() > 0) ? itemReq.getCantidad() : 1;
                ProductoCantina prod = null;
                if (itemReq.getProductoId() != null) {
                    prod = productoRepositorio.findById(itemReq.getProductoId()).orElse(null);
                    if (prod != null) {
                        if (!prod.getComplejo().getId().equals(complejoId)) {
                            throw new SecurityException("Producto no pertenece a este complejo.");
                        }
                        int nuevoStock = Math.max(0, prod.getStockActual() - cant);
                        prod.setStockActual(nuevoStock);
                        productoRepositorio.save(prod);
                    }
                }

                ItemVentaCantina item = ItemVentaCantina.builder()
                        .venta(venta)
                        .producto(prod)
                        .nombreProducto(itemReq.getNombreProducto() != null ? itemReq.getNombreProducto() : (prod != null ? prod.getNombre() : "Item"))
                        .cantidad(cant)
                        .precioUnitario(itemReq.getPrecioUnitario() != null ? itemReq.getPrecioUnitario() : BigDecimal.ZERO)
                        .subtotal(itemReq.getSubtotal() != null ? itemReq.getSubtotal() : BigDecimal.ZERO)
                        .build();

                venta.getItems().add(item);
            }
        }

        VentaCantina guardada = ventaRepositorio.save(venta);
        log.info("Venta de cantina ID {} registrada por un total de ${}", guardada.getId(), guardada.getTotal());
        return guardada;
    }

    public List<VentaCantina> listarVentasDelDia(Long complejoId, LocalDate fecha, String requesterUsername) {
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requireUser(requesterUsername),
                "Acceso denegado a ventas de este complejo.");
        LocalDateTime desde = fecha.atStartOfDay();
        LocalDateTime hasta = fecha.atTime(LocalTime.MAX);
        return ventaRepositorio.findByComplejoIdAndFechaHoraBetweenOrderByFechaHoraDesc(complejoId, desde, hasta);
    }
}
