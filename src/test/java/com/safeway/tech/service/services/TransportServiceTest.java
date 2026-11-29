package com.safeway.tech.service.services;

import com.safeway.tech.domain.models.Transport;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.repository.TransportRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransportServiceTest {

    @Mock
    private TransportRepository transportRepository;

    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private TransportService transportService;

    @Test
    void deletePerformsSoftDeleteSettingDeletedAtInsteadOfHardDelete() {
        UUID userId = UUID.randomUUID();
        Transport transport = new Transport();
        transport.setId(UUID.randomUUID());
        transport.setLicensePlate("ABC1D23");
        transport.setActive(true);

        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(transportRepository.findByUserId(userId)).thenReturn(transport);

        transportService.delete();

        assertThat(transport.isActive()).isFalse();
        assertThat(transport.getDeletedAt()).isNotNull();
        verify(transportRepository).save(transport);
        verify(transportRepository, never()).delete(any());
    }

    @Test
    void getTransportThrowsWhenActiveTransportNotFound() {
        UUID userId = UUID.randomUUID();
        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(transportRepository.findByUserId(userId)).thenReturn(null);

        assertThatThrownBy(() -> transportService.getTransport())
                .isInstanceOf(EntityNotFoundException.class);
    }
}
