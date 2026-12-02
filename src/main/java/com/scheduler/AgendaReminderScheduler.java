package com.scheduler;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.service.AgendaTareaService;

@Component
public class AgendaReminderScheduler {

    private final AgendaTareaService agendaTareaService;

    @Value("${agenda.timezone:Europe/Madrid}")
    private String agendaTimezone;

    public AgendaReminderScheduler(AgendaTareaService agendaTareaService) {
        this.agendaTareaService = agendaTareaService;
    }

    @Scheduled(cron = "${agenda.reminder.cron:0 0 9 * * *}", zone = "${agenda.timezone:Europe/Madrid}")
    public void ejecutarRecordatoriosDiaAnterior() {
        LocalDate manana = LocalDate.now(ZoneId.of(agendaTimezone)).plusDays(1);
        agendaTareaService.enviarRecordatoriosDiaAnterior(manana);
    }
}