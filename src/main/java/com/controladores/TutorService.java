package com.controladores;

public interface TutorService {
    String consultar(String texto, String pregunta);

    default boolean externo() {
        return false;
    }

    class Limite extends RuntimeException {}

    class NoDisponible extends RuntimeException {}
}
