package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.transport.TransportRequest;
import com.safeway.tech.domain.models.Transport;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.repository.TransportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransportService {

    private final TransportRepository transportRepository;
    private final CurrentUserService currentUserService;

    public Transport getTransport() {
        UUID userId = currentUserService.getCurrentUserId();
        Transport transport = transportRepository.findByUserId(userId);
        if (transport == null) {
            throw new EntityNotFoundException("Transport was not found");
        }
        return transport;
    }

    @Transactional
    public Transport update(TransportRequest request) {
        Transport transport = getTransport();

        applyData(transport, request);

        return transportRepository.save(transport);
    }

    @Transactional
    public void delete() {
        Transport transport = getTransport();
        transport.markDeleted();
        transportRepository.save(transport);
    }

    private void applyData(Transport transport, TransportRequest request) {
        transport.setLicensePlate(request.licensePlate());
        transport.setModel(request.model());
        transport.setCapacity(request.capacity());
    }
}
