package com.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "valoraciones_iniciales")
public class ValoracionInicial {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "valoracion_inicial_seq_gen")
    @SequenceGenerator(name = "valoracion_inicial_seq_gen", sequenceName = "valoracion_inicial_seq", allocationSize = 1)
    private Long id;

    private String nombre;

    private String lesion;

    private LocalDate fechaLesion;

    private String nivelDolor;

    private String deporte;

    private String objetivo;

    @Column(length = 2000)
    private String observaciones;

    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private Usuario usuario;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}