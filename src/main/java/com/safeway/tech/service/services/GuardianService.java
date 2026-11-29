package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.guardian.GuardianRequest;
import com.safeway.tech.domain.models.Address;
import com.safeway.tech.domain.models.Guardian;
import com.safeway.tech.domain.models.GuardianStudent;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.repository.GuardianRepository;
import com.safeway.tech.repository.GuardianStudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GuardianService {

    private final GuardianRepository guardianRepository;
    private final GuardianStudentRepository guardianStudentRepository;
    private final UserService userService;
    private final AddressService addressService;
    private final CurrentUserService currentUserService;

    public Guardian findById(UUID id) {
        UUID userId = currentUserService.getCurrentUserId();
        UUID transportId = currentUserService.getCurrentTransportId();
        return guardianRepository.findByGuardianIdAndOwnerOrTransport(id, userId, transportId)
                .orElseThrow(() -> new EntityNotFoundException("Guardian with ID " + id + " was not found"));
    }

    public List<Guardian> listGuardians() {
        UUID userId = currentUserService.getCurrentUserId();
        UUID transportId = currentUserService.getCurrentTransportId();
        return guardianRepository.findByOwnerOrTransport(userId, transportId);
    }

    public List<Guardian> listByStudent(UUID studentId) {
        return guardianRepository.findByStudentIdAndTransportId(studentId, currentUserService.getCurrentTransportId());
    }

    public Map<UUID, List<Guardian>> listByStudentIds(Collection<UUID> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) {
            return Map.of();
        }
        return listByStudentIdsForTransport(studentIds, currentUserService.getCurrentTransportId());
    }

    public Map<UUID, List<Guardian>> listByStudentIdsForTransport(Collection<UUID> studentIds, UUID transportId) {
        if (studentIds == null || studentIds.isEmpty()) {
            return Map.of();
        }
        List<GuardianStudent> links = guardianStudentRepository
                .findActiveLinksWithGuardiansByStudentIdsAndTransportId(studentIds, transportId);
        Map<UUID, List<Guardian>> guardiansByStudent = new LinkedHashMap<>();
        for (GuardianStudent link : links) {
            guardiansByStudent
                    .computeIfAbsent(link.getStudent().getId(), ignored -> new ArrayList<>())
                    .add(link.getGuardian());
        }
        return guardiansByStudent;
    }

    @Transactional
    public Guardian createGuardian(GuardianRequest request) {
        return createGuardian(request, true);
    }

    @Transactional
    public Guardian createPreRegistrationGuardian(GuardianRequest request) {
        return createGuardian(request, false);
    }

    private Guardian createGuardian(GuardianRequest request, boolean attachToCurrentUser) {
        Guardian guardian = new Guardian();
        applyData(guardian, request);

        Address address = addressService.create(request.address());
        guardian.setAddress(address);

        if (attachToCurrentUser) {
            UUID userId = currentUserService.getCurrentUserId();
            User user = userService.findById(userId);
            guardian.setUser(user);
        }

        return guardianRepository.save(guardian);
    }

    @Transactional
    public Guardian updateGuardian(GuardianRequest request, UUID guardianId) {
        Guardian guardian = findById(guardianId);
        applyData(guardian, request);

        if (request.address() != null) {
            Address currentAddress = guardian.getAddress();
            Address address = currentAddress != null && currentAddress.getId() != null
                    ? addressService.update(currentAddress.getId(), request.address())
                    : addressService.create(request.address());
            guardian.setAddress(address);
        }

        return guardianRepository.save(guardian);
    }

    @Transactional
    public void deactivate(UUID id) {
        Guardian guardian = findById(id);
        guardian.markDeleted();
        guardianRepository.save(guardian);
    }

    private void applyData(Guardian guardian, GuardianRequest request) {
        guardian.setName(request.name());
        guardian.setPrimaryPhoneNumber(request.primaryPhoneNumber());
        guardian.setSecondaryPhoneNumber(request.secondaryPhoneNumber());
        guardian.setEmail(request.email());
    }
}
