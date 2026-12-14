package com.repository;

import com.model.PaymentEntity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    Optional<PaymentEntity> findByPaymentIntentIdAndUsuario_Id(
            String paymentIntentId, Long usuarioId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "producto")
    List<PaymentEntity> findByUsuarioIdAndStatus(Long usuarioId, String status);

    boolean existsByProducto_Id(Long productoId);
}
