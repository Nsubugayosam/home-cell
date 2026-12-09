package com.nilechainlabs.matching.repository;

import com.nilechainlabs.matching.model.cell_search_projection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface cell_search_projection_repository extends JpaRepository<cell_search_projection, UUID> {

    List<cell_search_projection> findByStatusAndAcceptingMembersTrue(String status);
}
