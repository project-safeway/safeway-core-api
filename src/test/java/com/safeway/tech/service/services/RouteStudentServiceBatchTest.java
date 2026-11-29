package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.route.RouteStopResponse;
import com.safeway.tech.domain.models.Address;
import com.safeway.tech.domain.models.Guardian;
import com.safeway.tech.domain.models.RouteStudent;
import com.safeway.tech.domain.models.School;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.repository.GuardianRepository;
import com.safeway.tech.repository.RouteRepository;
import com.safeway.tech.repository.RouteStudentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RouteStudentServiceBatchTest {

    @Mock
    private RouteStudentRepository routeStudentRepository;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private StudentService studentService;
    @Mock
    private GuardianRepository guardianRepository;
    @Mock
    private GuardianService guardianService;
    @Mock
    private CurrentUserService currentUserService;
    @InjectMocks
    private RouteStudentService routeStudentService;

    @Test
    void findStopsLoadsGuardiansInSingleBatchAndMatchesGuardianByAddress() {
        UUID routeId = UUID.randomUUID();
        UUID transportId = UUID.randomUUID();
        UUID student1Id = UUID.randomUUID();
        UUID student2Id = UUID.randomUUID();

        Address addr1 = addressWithId(UUID.randomUUID());
        Address addr2 = addressWithId(UUID.randomUUID());
        Address otherAddr = addressWithId(UUID.randomUUID());

        Guardian g1Wrong = guardian("Outro", otherAddr);
        Guardian g1Match = guardian("Mãe do Enzo", addr1);
        Guardian g2Fallback = guardian("Pai da Valentina", otherAddr);

        RouteStudent rs1 = routeStudent(student1Id, "Enzo", addr1, 1);
        RouteStudent rs2 = routeStudent(student2Id, "Valentina", addr2, 2);

        when(currentUserService.getCurrentTransportId()).thenReturn(transportId);
        when(routeStudentRepository.findByRouteId(routeId)).thenReturn(List.of(rs1, rs2));
        when(guardianService.listByStudentIdsForTransport(List.of(student1Id, student2Id), transportId))
                .thenReturn(Map.of(
                        student1Id, List.of(g1Wrong, g1Match),
                        student2Id, List.of(g2Fallback)
                ));

        List<RouteStopResponse> stops = routeStudentService.findStops(routeId);

        assertEquals(2, stops.size());
        assertEquals("Mãe do Enzo", stops.get(0).guardianName());
        assertEquals("Pai da Valentina", stops.get(1).guardianName());

        verify(guardianService).listByStudentIdsForTransport(List.of(student1Id, student2Id), transportId);
        verify(guardianRepository, never()).findByStudentIdAndTransportId(any(), any());
    }

    private Address addressWithId(UUID id) {
        Address address = new Address();
        address.setId(id);
        address.setStreet("Rua A");
        address.setNumber("10");
        address.setNeighborhood("Centro");
        address.setCity("São Paulo");
        address.setFederalUnit("SP");
        address.setZipCode("01000-000");
        return address;
    }

    private Guardian guardian(String name, Address address) {
        Guardian guardian = new Guardian();
        guardian.setId(UUID.randomUUID());
        guardian.setName(name);
        guardian.setAddress(address);
        return guardian;
    }

    private RouteStudent routeStudent(UUID studentId, String name, Address address, int order) {
        School school = new School();
        school.setId(UUID.randomUUID());
        school.setName("Colégio Central");

        Student student = new Student();
        student.setId(studentId);
        student.setName(name);
        student.setSchool(school);
        student.setActive(true);

        RouteStudent rs = new RouteStudent();
        rs.setId(UUID.randomUUID());
        rs.setActive(true);
        rs.setStudent(student);
        rs.setAddress(address);
        rs.setBoardingOrder(order);
        rs.setGeneralOrder(order);
        return rs;
    }
}
