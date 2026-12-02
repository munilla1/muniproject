package com.controladores;

import java.time.LocalDate;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.DTOs.AgendaTareaCreateDTO;
import com.DTOs.AgendaTareaUpdateDTO;
import com.model.AgendaTarea;
import com.service.AgendaTareaService;
import com.service.CustomUserDetails;

import jakarta.validation.Valid;

@Controller
@RequestMapping("/agenda")
public class AgendaController {

    private final AgendaTareaService agendaTareaService;

    public AgendaController(AgendaTareaService agendaTareaService) {
        this.agendaTareaService = agendaTareaService;
    }

    @GetMapping
    public String verAgenda(@RequestParam(defaultValue = "day") String view,
                            @RequestParam(required = false) String date,
                            @RequestParam(required = false) String alumno,
                            @AuthenticationPrincipal CustomUserDetails userDetails,
                            Model model) {

        LocalDate fechaBase = (date != null && !date.isBlank())
                ? LocalDate.parse(date)
                : LocalDate.now();

        List<AgendaTarea> tareas = agendaTareaService.listarPorVista(view, fechaBase, alumno);

        model.addAttribute("usuarioNombre", userDetails != null ? userDetails.getUsername() : null);
        model.addAttribute("tareas", tareas);
        model.addAttribute("view", view);
        model.addAttribute("selectedDate", fechaBase);
        model.addAttribute("alumno", alumno == null ? "" : alumno);

        return "agenda";
    }

    @GetMapping("/nueva")
    public String nuevaTarea(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        model.addAttribute("usuarioNombre", userDetails != null ? userDetails.getUsername() : null);
        model.addAttribute("tarea", new AgendaTareaCreateDTO());
        model.addAttribute("modo", "crear");
        return "agenda-form";
    }

    @PostMapping
    public String crearTarea(@Valid @ModelAttribute("tarea") AgendaTareaCreateDTO tarea,
                             BindingResult bindingResult,
                             @AuthenticationPrincipal CustomUserDetails userDetails,
                             Model model,
                             RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            model.addAttribute("usuarioNombre", userDetails != null ? userDetails.getUsername() : null);
            model.addAttribute("modo", "crear");
            return "agenda-form";
        }

        try {
            agendaTareaService.crearTarea(tarea, userDetails.getUsername());
        } catch (IllegalStateException ex) {
            model.addAttribute("usuarioNombre", userDetails != null ? userDetails.getUsername() : null);
            model.addAttribute("modo", "crear");
            model.addAttribute("mensajeError", ex.getMessage());
            return "agenda-form";
        }

        redirectAttributes.addFlashAttribute("mensajeExito", "Tarea creada y notificada correctamente.");
        return "redirect:/agenda?view=day&date=" + tarea.getFecha();
    }

    @GetMapping("/{id}/editar")
    public String editarTarea(@PathVariable Long id,
                              @AuthenticationPrincipal CustomUserDetails userDetails,
                              Model model) {
        AgendaTarea actual = agendaTareaService.obtenerPorId(id);

        AgendaTareaUpdateDTO dto = new AgendaTareaUpdateDTO();
        dto.setTitulo(actual.getTitulo());
        dto.setDescripcion(actual.getDescripcion());
        dto.setFecha(actual.getFecha());
        dto.setHora(actual.getHora());
        dto.setCorreoAlumno(actual.getCorreoAlumno());
        dto.setCorreoProfesor(actual.getCorreoProfesor());

        model.addAttribute("usuarioNombre", userDetails != null ? userDetails.getUsername() : null);
        model.addAttribute("tarea", dto);
        model.addAttribute("tareaId", id);
        model.addAttribute("modo", "editar");
        return "agenda-form";
    }

    @PostMapping("/{id}/editar")
    public String actualizarTarea(@PathVariable Long id,
                                  @Valid @ModelAttribute("tarea") AgendaTareaUpdateDTO tarea,
                                  BindingResult bindingResult,
                                  @AuthenticationPrincipal CustomUserDetails userDetails,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            model.addAttribute("usuarioNombre", userDetails != null ? userDetails.getUsername() : null);
            model.addAttribute("tareaId", id);
            model.addAttribute("modo", "editar");
            return "agenda-form";
        }

        agendaTareaService.actualizarTarea(id, tarea);
        redirectAttributes.addFlashAttribute("mensajeExito", "Tarea actualizada correctamente.");
        return "redirect:/agenda?view=day&date=" + tarea.getFecha();
    }

    @PostMapping("/{id}/eliminar")
    public String eliminarTarea(@PathVariable Long id,
                                RedirectAttributes redirectAttributes) {
        agendaTareaService.eliminarTarea(id);
        redirectAttributes.addFlashAttribute("mensajeExito", "Tarea eliminada correctamente.");
        return "redirect:/agenda";
    }
}