package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.reminder.VehicleReminderRequest;
import com.safeway.tech.api.dto.reminder.VehicleReminderResponse;
import com.safeway.tech.domain.enums.VehicleReminderCategory;
import com.safeway.tech.domain.models.Transport;
import com.safeway.tech.domain.models.VehicleReminder;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.repository.VehicleReminderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleReminderServiceTest {

    @Mock
    private VehicleReminderRepository reminderRepository;
    @Mock
    private TransportService transportService;
    @InjectMocks
    private VehicleReminderService service;

    @Test
    void createsReminderBoundToCurrentTransportAndOrdersNullDueDatesLast() {
        Transport transport = transportWithId(UUID.randomUUID());
        when(transportService.getTransport()).thenReturn(transport);
        when(reminderRepository.save(any(VehicleReminder.class))).thenAnswer(inv -> {
            VehicleReminder r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        VehicleReminderResponse created = service.create(new VehicleReminderRequest(
                VehicleReminderCategory.SCHOOL_INSPECTION,
                "  Vistoria Semestral DETRAN  ",
                LocalDate.of(2026, 12, 15),
                null,
                6,
                "Levar tacógrafo aferido"));

        assertEquals("Vistoria Semestral DETRAN", created.title());
        assertEquals(6, created.recurrenceMonths());

        VehicleReminder withoutDate = new VehicleReminder();
        withoutDate.setId(UUID.randomUUID());
        withoutDate.setCategory(VehicleReminderCategory.OIL_CHANGE);
        withoutDate.setTitle("Troca de óleo");
        withoutDate.setDueMileage(120000);

        VehicleReminder withDate = new VehicleReminder();
        withDate.setId(UUID.randomUUID());
        withDate.setCategory(VehicleReminderCategory.DRIVER_LICENSE);
        withDate.setTitle("Renovar CNH D");
        withDate.setDueDate(LocalDate.of(2026, 12, 10));

        when(reminderRepository.findByTransportIdAndActiveTrueOrderByDueDateAsc(transport.getId()))
                .thenReturn(List.of(withoutDate, withDate));

        List<VehicleReminderResponse> listed = service.list();
        assertEquals("Renovar CNH D", listed.get(0).title());
        assertEquals("Troca de óleo", listed.get(1).title());
    }

    @Test
    void completingRecurringReminderAdvancesDueDateAndSoftDeleteMarksDeleted() {
        Transport transport = transportWithId(UUID.randomUUID());
        UUID reminderId = UUID.randomUUID();
        VehicleReminder reminder = new VehicleReminder();
        reminder.setId(reminderId);
        reminder.setTransport(transport);
        reminder.setCategory(VehicleReminderCategory.OIL_CHANGE);
        reminder.setTitle("Troca de óleo");
        reminder.setDueDate(LocalDate.of(2026, 11, 25));
        reminder.setRecurrenceMonths(6);

        when(transportService.getTransport()).thenReturn(transport);
        when(reminderRepository.findByIdAndTransportIdAndActiveTrue(reminderId, transport.getId()))
                .thenReturn(Optional.of(reminder));
        when(reminderRepository.save(any(VehicleReminder.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleReminderResponse completed = service.complete(reminderId);
        LocalDate today = LocalDate.now();
        assertEquals(today, completed.lastCompletedAt());
        assertEquals(today.plusMonths(6), completed.dueDate());

        service.delete(reminderId);
        assertFalse(reminder.isActive());
        assertNotNull(reminder.getDeletedAt());
    }

    @Test
    void rejectsAccessToReminderOfAnotherTransport() {
        Transport transport = transportWithId(UUID.randomUUID());
        UUID otherId = UUID.randomUUID();
        when(transportService.getTransport()).thenReturn(transport);
        when(reminderRepository.findByIdAndTransportIdAndActiveTrue(otherId, transport.getId()))
                .thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.complete(otherId));
    }

    private Transport transportWithId(UUID id) {
        Transport t = new Transport();
        t.setId(id);
        t.setLicensePlate("ABC1D23");
        return t;
    }
}
