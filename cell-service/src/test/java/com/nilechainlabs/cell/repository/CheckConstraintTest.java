package com.nilechainlabs.cell.repository;

import com.nilechainlabs.cell.model.cell_locations;
import com.nilechainlabs.cell.model.cells;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The database, not just bean validation, refuses an invalid capacity/status/coordinate — the
 *  last line of defense if a caller ever bypasses the DTO-level {@code @Valid} checks. Mirrors
 *  authentication-service's {@code StatusCheckConstraintTest} pattern. */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class CheckConstraintTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private cells_repository cellsRepository;

    @Autowired
    private cell_locations_repository cellLocationsRepository;

    @Test
    void nonPositiveCapacity_isRefusedByTheDatabase() {
        cells cell = cells.builder().name("Test Cell").status("DRAFT").capacity(0).build();

        assertThatThrownBy(() -> cellsRepository.saveAndFlush(cell))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_cells_capacity");
    }

    @Test
    void invalidStatus_isRefusedByTheDatabase() {
        cells cell = cells.builder().name("Test Cell").status("DELETED").capacity(10).build();

        assertThatThrownBy(() -> cellsRepository.saveAndFlush(cell))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_cells_status");
    }

    @Test
    void validCell_isAccepted() {
        cells cell = cells.builder().name("Test Cell").status("DRAFT").capacity(10).build();

        cells saved = cellsRepository.saveAndFlush(cell);

        assertThat(saved.getId()).isNotNull();
    }

    @Test
    void outOfRangeLatitude_isRefusedByTheDatabase() {
        cells cell = cellsRepository.saveAndFlush(cells.builder().name("Test Cell").status("DRAFT").capacity(10).build());
        cell_locations location = cell_locations.builder()
                .cellId(cell.getId())
                .latitude(new BigDecimal("120.000000"))
                .longitude(new BigDecimal("30.000000"))
                .locationType("PRIVATE")
                .build();

        assertThatThrownBy(() -> cellLocationsRepository.saveAndFlush(location))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_cell_locations_latitude");
    }
}
