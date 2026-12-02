package com.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.model.AgendaTarea;

@Repository
public interface AgendaTareaRepository extends JpaRepository<AgendaTarea, Long> {

    List<AgendaTarea> findByFechaBetweenOrderByFechaAscHoraAsc(LocalDate startDate, LocalDate endDate);

    List<AgendaTarea> findByFechaBetweenAndCorreoAlumnoIgnoreCaseOrderByFechaAscHoraAsc(
            LocalDate startDate, LocalDate endDate, String correoAlumno);

    List<AgendaTarea> findByFechaAndReminderSentAtIsNull(LocalDate fecha);
}