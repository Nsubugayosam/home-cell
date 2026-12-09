package com.nilechainlabs.membership.repository;

import com.nilechainlabs.membership.model.membership_history;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface membership_history_repository extends JpaRepository<membership_history, UUID> {

    List<membership_history> findByMembershipIdOrderByChangedAtDesc(UUID membershipId);
}
