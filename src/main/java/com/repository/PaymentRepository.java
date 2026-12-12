package com.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.model.PaymentEntity;
import com.model.Usuario;

public interface PaymentRepository
        extends JpaRepository<PaymentEntity, Long> {

    Optional<PaymentEntity> findByPaymentIntentId(
            String paymentIntentId
    );

    Optional<PaymentEntity> findByPaymentIntentIdAndUsuario_Id(
            String paymentIntentId,
            Long usuarioId
    );

    List<PaymentEntity> findByUsuarioIdAndStatus(
            Long usuarioId,
            String status
    );

    List<PaymentEntity> findByUsuario(
            Usuario usuario
    );

    boolean existsByUsuario_IdAndProducto_IdAndStatus(
            Long usuarioId,
            Long productoId,
            String status
    );
}