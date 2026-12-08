package com.nilechainlabs.cell.service;

import com.nilechainlabs.cell.dto.CellScheduleRequest;
import com.nilechainlabs.cell.dto.CellStatusChangeRequest;
import com.nilechainlabs.cell.dto.CellUpdateRequest;
import com.nilechainlabs.cell.exception.ConflictException;
import com.nilechainlabs.cell.exception.ForbiddenException;
import com.nilechainlabs.cell.kafka.EventPublisher;
import com.nilechainlabs.cell.model.cell_leaders;
import com.nilechainlabs.cell.model.cells;
import com.nilechainlabs.cell.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CellServiceTest {

    private cells_repository cellsRepository;
    private cell_locations_repository cellLocationsRepository;
    private cell_schedules_repository cellSchedulesRepository;
    private cell_leaders_repository cellLeadersRepository;
    private cell_status_history_repository cellStatusHistoryRepository;
    private EventPublisher eventPublisher;
    private CellService cellService;

    private final UUID cellId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cellsRepository = mock(cells_repository.class);
        cellLocationsRepository = mock(cell_locations_repository.class);
        cellSchedulesRepository = mock(cell_schedules_repository.class);
        cellLeadersRepository = mock(cell_leaders_repository.class);
        cellStatusHistoryRepository = mock(cell_status_history_repository.class);
        eventPublisher = mock(EventPublisher.class);

        cellService = new CellService(cellsRepository, cellLocationsRepository, cellSchedulesRepository,
                cellLeadersRepository, cellStatusHistoryRepository, eventPublisher);

        when(cellsRepository.save(any(cells.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(UUID userId, List<String> roles, String... authorities) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("actor@example.com")
                .claim("userId", userId.toString())
                .claim("roles", roles);
        Jwt jwt = builder.build();
        List<GrantedAuthority> grantedAuthorities = List.of(authorities).stream()
                .map(SimpleGrantedAuthority::new)
                .map(GrantedAuthority.class::cast)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, grantedAuthorities));
    }

    private cells activeCell() {
        return cells.builder().id(cellId).name("Downtown Cell").status("ACTIVE").capacity(10)
                .acceptingMembers(true).version(0L).build();
    }

    private cells draftCell() {
        return cells.builder().id(cellId).name("Downtown Cell").status("DRAFT").capacity(10)
                .acceptingMembers(true).version(0L).build();
    }

    // ── Status-transition guard ─────────────────────────────────────────────

    @Test
    void activatingAnAlreadyActiveCellThrowsConflict() {
        authenticateAs(UUID.randomUUID(), List.of("ADMIN"), "CELL:ACTIVATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(activeCell()));

        assertThatThrownBy(() -> cellService.activate(cellId, new CellStatusChangeRequest()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deactivatingANonActiveCellThrowsConflict() {
        authenticateAs(UUID.randomUUID(), List.of("ADMIN"), "CELL:DEACTIVATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(draftCell()));

        assertThatThrownBy(() -> cellService.deactivate(cellId, new CellStatusChangeRequest()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deactivatingAnActiveCellRecordsHistoryAndPublishesEvent() {
        authenticateAs(UUID.randomUUID(), List.of("ADMIN"), "CELL:DEACTIVATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(activeCell()));

        cellService.deactivate(cellId, CellStatusChangeRequest.builder().reason("Low attendance").build());

        verify(cellStatusHistoryRepository).save(argThat(h ->
                "ACTIVE".equals(h.getOldStatus()) && "INACTIVE".equals(h.getNewStatus())));
        verify(eventPublisher).publish(eq("church.cell.events"), eq(cellId.toString()), any());
    }

    // ── Schedule time-range validation ──────────────────────────────────────

    @Test
    void addingAScheduleWithEndTimeBeforeStartTimeThrows() {
        authenticateAs(UUID.randomUUID(), List.of("ADMIN"), "CELL:UPDATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(activeCell()));

        CellScheduleRequest request = CellScheduleRequest.builder()
                .dayOfWeek("SUNDAY").startTime(LocalTime.of(18, 0)).endTime(LocalTime.of(17, 0)).build();

        assertThatThrownBy(() -> cellService.addSchedule(cellId, request))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── CELL_LEADER own-cell-only object-level authorization (Document 4 §33) ─

    @Test
    void cellLeaderNotAssignedToThisCellIsDenied() {
        authenticateAs(UUID.randomUUID(), List.of("CELL_LEADER"), "CELL:UPDATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(activeCell()));
        when(cellLeadersRepository.existsByCellIdAndUserIdAndStatus(eq(cellId), any(), eq("ACTIVE")))
                .thenReturn(false);

        CellUpdateRequest request = CellUpdateRequest.builder().name("New Name").build();

        assertThatThrownBy(() -> cellService.update(cellId, request))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void cellLeaderAssignedToThisCellIsAllowed() {
        UUID leaderId = UUID.randomUUID();
        authenticateAs(leaderId, List.of("CELL_LEADER"), "CELL:UPDATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(activeCell()));
        when(cellLeadersRepository.existsByCellIdAndUserIdAndStatus(cellId, leaderId, "ACTIVE"))
                .thenReturn(true);

        CellUpdateRequest request = CellUpdateRequest.builder().name("New Name").build();

        assertThat(cellService.update(cellId, request).getName()).isEqualTo("New Name");
    }

    @Test
    void adminBypassesTheLeaderScopingCheckEntirely() {
        authenticateAs(UUID.randomUUID(), List.of("ADMIN"), "CELL:UPDATE");
        when(cellsRepository.findById(cellId)).thenReturn(Optional.of(activeCell()));

        CellUpdateRequest request = CellUpdateRequest.builder().name("New Name").build();

        assertThat(cellService.update(cellId, request).getName()).isEqualTo("New Name");
        verify(cellLeadersRepository, never()).existsByCellIdAndUserIdAndStatus(any(), any(), any());
    }
}
