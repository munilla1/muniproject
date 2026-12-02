package com.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.DTOs.AgendaTareaCreateDTO;
import com.DTOs.AgendaTareaUpdateDTO;
import com.model.AgendaTarea;
import com.model.Usuario;
import com.repository.AgendaTareaRepository;
import com.repository.UsuarioRepository;

@Service
public class AgendaTareaService {

    private final AgendaTareaRepository agendaTareaRepository;
    private final UsuarioRepository usuarioRepository;
    private final EmailService emailService;

    @Value("${agenda.timezone:Europe/Madrid}")
    private String agendaTimezone;

    public AgendaTareaService(AgendaTareaRepository agendaTareaRepository,
                              UsuarioRepository usuarioRepository,
                              EmailService emailService) {
        this.agendaTareaRepository = agendaTareaRepository;
        this.usuarioRepository = usuarioRepository;
        this.emailService = emailService;
    }

    @Transactional
    public AgendaTarea crearTarea(AgendaTareaCreateDTO dto, String usernameCreador) {
        Usuario creador = usuarioRepository.findByUsername(usernameCreador)
                .orElseThrow(() -> new IllegalArgumentException("Usuario creador no encontrado"));

        AgendaTarea tarea = new AgendaTarea();
        tarea.setTitulo(dto.getTitulo());
        tarea.setDescripcion(dto.getDescripcion());
        tarea.setFecha(dto.getFecha());
        tarea.setHora(dto.getHora());
        tarea.setCorreoAlumno(dto.getCorreoAlumno());
        tarea.setCorreoProfesor(dto.getCorreoProfesor());
        tarea.setCreador(creador);

        AgendaTarea guardada = agendaTareaRepository.save(tarea);
        enviarNotificacionInmediataAlumno(guardada);
        return guardada;
    }

    @Transactional
    public AgendaTarea actualizarTarea(Long id, AgendaTareaUpdateDTO dto) {
        AgendaTarea tarea = agendaTareaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Tarea no encontrada"));

        tarea.setTitulo(dto.getTitulo());
        tarea.setDescripcion(dto.getDescripcion());
        tarea.setFecha(dto.getFecha());
        tarea.setHora(dto.getHora());
        tarea.setCorreoAlumno(dto.getCorreoAlumno());
        tarea.setCorreoProfesor(dto.getCorreoProfesor());

        return agendaTareaRepository.save(tarea);
    }

    @Transactional
    public void eliminarTarea(Long id) {
        if (!agendaTareaRepository.existsById(id)) {
            throw new IllegalArgumentException("Tarea no encontrada");
        }
        agendaTareaRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public AgendaTarea obtenerPorId(Long id) {
        return agendaTareaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Tarea no encontrada"));
    }

    @Transactional(readOnly = true)
    public List<AgendaTarea> listarPorVista(String view, LocalDate baseDate, String correoAlumno) {
        LocalDate fechaReferencia = baseDate != null
                ? baseDate
                : LocalDate.now(ZoneId.of(agendaTimezone));

        String vista = view == null ? "day" : view.toLowerCase();
        LocalDate startDate;
        LocalDate endDate;

        switch (vista) {
            case "week":
                startDate = fechaReferencia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                endDate = startDate.plusDays(6);
                break;
            case "month":
                startDate = fechaReferencia.withDayOfMonth(1);
                endDate = fechaReferencia.with(TemporalAdjusters.lastDayOfMonth());
                break;
            case "day":
            default:
                startDate = fechaReferencia;
                endDate = fechaReferencia;
                break;
        }

        if (correoAlumno != null && !correoAlumno.isBlank()) {
            return agendaTareaRepository.findByFechaBetweenAndCorreoAlumnoIgnoreCaseOrderByFechaAscHoraAsc(
                    startDate, endDate, correoAlumno.trim());
        }

        return agendaTareaRepository.findByFechaBetweenOrderByFechaAscHoraAsc(startDate, endDate);
    }

    @Transactional(readOnly = true)
    public List<AgendaTarea> obtenerTareasParaRecordatorio(LocalDate fechaObjetivo) {
        return agendaTareaRepository.findByFechaAndReminderSentAtIsNull(fechaObjetivo);
    }

    @Transactional
    public void enviarRecordatoriosDiaAnterior(LocalDate fechaObjetivo) {
        List<AgendaTarea> tareas = obtenerTareasParaRecordatorio(fechaObjetivo);
        LocalDateTime ahora = LocalDateTime.now(ZoneId.of(agendaTimezone));

        for (AgendaTarea tarea : tareas) {
            boolean enviadoAlumno = false;
            boolean enviadoProfesor = false;

            try {
                enviarRecordatorioAlumno(tarea);
                enviadoAlumno = true;
            } catch (Exception e) {
                System.out.println(">>> Fallo recordatorio alumno para tarea " + tarea.getId() + ": " + e.getMessage());
            }

            try {
                enviarRecordatorioProfesor(tarea);
                enviadoProfesor = true;
            } catch (Exception e) {
                System.out.println(">>> Fallo recordatorio profesor para tarea " + tarea.getId() + ": " + e.getMessage());
            }

            if (enviadoAlumno && enviadoProfesor) {
                tarea.setReminderSentAt(ahora);
            }
        }

        if (!tareas.isEmpty()) {
            agendaTareaRepository.saveAll(tareas);
        }
    }

    private void enviarNotificacionInmediataAlumno(AgendaTarea tarea) {
        String asunto = "Nueva tarea asignada: " + tarea.getTitulo();
        String html = construirMensajeHtml(
                "Se te ha asignado una nueva tarea.",
                tarea,
                "Revisa tu agenda y prepara la sesion."
        );
        emailService.enviarCorreo(tarea.getCorreoAlumno(), asunto, html);
    }

    private void enviarRecordatorioAlumno(AgendaTarea tarea) {
        String asunto = "Recordatorio: manana tienes una tarea - " + tarea.getTitulo();
        String html = construirMensajeHtml(
                "Recordatorio para el alumno (tarea de manana).",
                tarea,
                "No olvides completarla en el horario indicado."
        );
        emailService.enviarCorreo(tarea.getCorreoAlumno(), asunto, html);
    }

    private void enviarRecordatorioProfesor(AgendaTarea tarea) {
        String asunto = "Recordatorio profesor: tarea de manana - " + tarea.getTitulo();
        String html = construirMensajeHtml(
                "Recordatorio para el profesor/entrenador (tarea de manana).",
                tarea,
                "Revisa seguimiento y estado del alumno."
        );
        emailService.enviarCorreo(tarea.getCorreoProfesor(), asunto, html);
    }

    private String construirMensajeHtml(String encabezado, AgendaTarea tarea, String cierre) {
        DateTimeFormatter formatterHora = DateTimeFormatter.ofPattern("HH:mm");
        String hora = tarea.getHora() != null ? tarea.getHora().format(formatterHora) : "--:--";
        return """
                <p>%s</p>
                <p><strong>Titulo:</strong> %s</p>
                <p><strong>Descripcion:</strong> %s</p>
                <p><strong>Fecha:</strong> %s</p>
                <p><strong>Hora:</strong> %s</p>
                <p>%s</p>
                """.formatted(encabezado, tarea.getTitulo(), tarea.getDescripcion(), tarea.getFecha(), hora, cierre);
    }
}