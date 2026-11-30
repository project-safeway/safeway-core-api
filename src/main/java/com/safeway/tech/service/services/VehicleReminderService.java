package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.reminder.VehicleReminderRequest;
import com.safeway.tech.api.dto.reminder.VehicleReminderResponse;
import com.safeway.tech.domain.models.Transport;
import com.safeway.tech.domain.models.VehicleReminder;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.repository.VehicleReminderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VehicleReminderService {

    private final VehicleReminderRepository reminderRepository;
    private final TransportService transportService;

    public List<VehicleReminderResponse> list() {
        Transport transport = transportService.getTransport();
        return reminderRepository.findByTransportIdAndActiveTrueOrderByDueDateAsc(transport.getId())
                .stream()
                .sorted(Comparator.comparing(
                        VehicleReminder::getDueDate,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(VehicleReminderService::toResponse)
                .toList();
    }

    @Transactional
    public VehicleReminderResponse create(VehicleReminderRequest request) {
        Transport transport = transportService.getTransport();
        VehicleReminder reminder = new VehicleReminder();
        reminder.setTransport(transport);
        apply(reminder, request);
        return toResponse(reminderRepository.save(reminder));
    }

    @Transactional
    public VehicleReminderResponse update(UUID id, VehicleReminderRequest request) {
        VehicleReminder reminder = findOwned(id);
        apply(reminder, request);
        return toResponse(reminderRepository.save(reminder));
    }

    @Transactional
    public VehicleReminderResponse complete(UUID id) {
        VehicleReminder reminder = findOwned(id);
        LocalDate today = LocalDate.now();
        reminder.setLastCompletedAt(today);
        if (reminder.getRecurrenceMonths() != null && reminder.getRecurrenceMonths() > 0) {
            reminder.setDueDate(today.plusMonths(reminder.getRecurrenceMonths()));
        }
        return toResponse(reminderRepository.save(reminder));
    }

    @Transactional
    public void delete(UUID id) {
        VehicleReminder reminder = findOwned(id);
        reminder.markDeleted();
        reminderRepository.save(reminder);
    }

    private VehicleReminder findOwned(UUID id) {
        Transport transport = transportService.getTransport();
        return reminderRepository.findByIdAndTransportIdAndActiveTrue(id, transport.getId())
                .orElseThrow(() -> new EntityNotFoundException("Vehicle reminder was not found"));
    }

    private void apply(VehicleReminder reminder, VehicleReminderRequest request) {
        reminder.setCategory(request.category());
        reminder.setTitle(request.title().trim());
        reminder.setDueDate(request.dueDate());
        reminder.setDueMileage(request.dueMileage());
        reminder.setRecurrenceMonths(request.recurrenceMonths());
        String notes = request.notes();
        reminder.setNotes(notes == null || notes.isBlank() ? null : notes.trim());
    }

    public static VehicleReminderResponse toResponse(VehicleReminder reminder) {
        return new VehicleReminderResponse(
                reminder.getId(),
                reminder.getCategory(),
                reminder.getTitle(),
                reminder.getDueDate(),
                reminder.getDueMileage(),
                reminder.getRecurrenceMonths(),
                reminder.getLastCompletedAt(),
                reminder.getNotes()
        );
    }
}
