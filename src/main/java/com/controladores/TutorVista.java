package com.controladores;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Optional;

@ControllerAdvice
public class TutorVista {
    private final Optional<TutorService> tutor;

    public TutorVista(Optional<TutorService> tutor) {
        this.tutor = tutor;
    }

    @ModelAttribute("iaExterna")
    public boolean externa() {
        return tutor.map(TutorService::externo).orElse(false);
    }

    @ModelAttribute("tutorActivo")
    public boolean activo() {
        return tutor.isPresent();
    }
}
