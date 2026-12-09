package com.nilechainlabs.notification.repository;

import com.nilechainlabs.notification.model.notification_deliveries;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface notification_deliveries_repository extends JpaRepository<notification_deliveries, UUID> {
}
