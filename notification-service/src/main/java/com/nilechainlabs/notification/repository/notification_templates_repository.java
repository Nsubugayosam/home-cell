package com.nilechainlabs.notification.repository;

import com.nilechainlabs.notification.model.notification_templates;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface notification_templates_repository extends JpaRepository<notification_templates, UUID> {

    Optional<notification_templates> findByTemplateKeyAndActiveTrue(String templateKey);
}
