package com.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.model.ValoracionInicial;

@Repository
public interface ValoracionInicialRepository extends JpaRepository<ValoracionInicial, Long> {
}