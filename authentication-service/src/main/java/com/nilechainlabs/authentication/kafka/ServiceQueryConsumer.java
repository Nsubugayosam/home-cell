package com.nilechainlabs.authentication.kafka;

import com.nilechainlabs.authentication.dao.permissions_dao;
import com.nilechainlabs.authentication.dao.users_dao;
import com.nilechainlabs.authentication.model.permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.service.RoleService;
import com.nilechainlabs.authentication.service.UserRoleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Answers identity lookups over Kafka — the mechanism Home Cell's architecture requires other
 * services to use to ask "who is this user" instead of a direct service-to-service REST call
 * (future Cell/Membership/Matching services are the intended callers). Every insurer/agent/branch/
 * license-class/maker-checker query handler that used to live here was bancassurance-only and has
 * been removed along with those domains.
 */
@Slf4j
@Component
public class ServiceQueryConsumer extends AbstractServiceQueryConsumer {

    private final users_dao usersDao;
    private final UserRoleService userRoleService;
    private final RoleService roleService;
    private final permissions_dao permissionsDao;

    public ServiceQueryConsumer(ObjectMapper objectMapper, EventPublisher eventPublisher,
                                 users_dao usersDao, UserRoleService userRoleService,
                                 RoleService roleService, permissions_dao permissionsDao) {
        super(objectMapper, eventPublisher);
        this.usersDao = usersDao;
        this.userRoleService = userRoleService;
        this.roleService = roleService;
        this.permissionsDao = permissionsDao;
    }

    @KafkaListener(
            topics = KafkaTopicConstants.AUTHENTICATION_EVENTS,
            groupId = "${spring.kafka.consumer.group-id}-query",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onQuery(ConsumerRecord<String, String> record, Acknowledgment ack) {
        org.apache.kafka.common.header.Header h = record.headers().lastHeader(KafkaHeaderConstants.EVENT_TYPE);
        String eventType = h != null ? new String(h.value(), java.nio.charset.StandardCharsets.UTF_8) : null;
        if ("ServiceQueryEvent".equals(eventType)) {
            consumeQuery(record);
        }
        ack.acknowledge();
    }

    @Override
    protected Map<String, Object> handleQuery(ServiceQueryEvent query) {
        String queryType = query.getQueryType();
        Map<String, Object> criteria = query.getCriteria();

        log.debug("HANDLING_SERVICE_QUERY queryType={} criteria={}", queryType, criteria);

        if ("USER_BY_ID".equals(queryType)) {
            String idStr = criteria != null ? (String) criteria.get("id") : null;
            if (idStr == null) return null;
            return usersDao.findById(UUID.fromString(idStr))
                    .map(this::userToMap)
                    .orElse(null);
        }

        if ("USERS_BY_ROLE".equals(queryType)) {
            String roleName = criteria != null ? (String) criteria.get("roleName") : null;
            if (roleName == null) return null;
            return roleService.findByRoleName(roleName)
                    .map(role -> {
                        List<com.nilechainlabs.authentication.model.user_roles> urs = userRoleService.findByRoleId(role.getId());
                        List<Map<String, Object>> usersList = urs.stream()
                                .map(ur -> usersDao.findById(ur.getUserId()).orElse(null))
                                .filter(u -> u != null)
                                .map(this::userToMap)
                                .collect(Collectors.toList());
                        Map<String, Object> result = new HashMap<>();
                        result.put("users", usersList);
                        return result;
                    })
                    .orElse(null);
        }

        // Dimension pulls (e.g. a future audit/report service's data providers) — small,
        // date-agnostic tables fetched in full.
        if ("USERS_ALL".equals(queryType)) {
            List<Map<String, Object>> usersList = usersDao.findAll().stream()
                    .map(this::userToMap)
                    .collect(Collectors.toList());
            Map<String, Object> result = new HashMap<>();
            result.put("users", usersList);
            return result;
        }

        if ("ROLES_ALL".equals(queryType)) {
            List<Map<String, Object>> rolesList = roleService.findAll().stream()
                    .map(this::roleToMap)
                    .collect(Collectors.toList());
            Map<String, Object> result = new HashMap<>();
            result.put("roles", rolesList);
            return result;
        }

        if ("PERMISSIONS_ALL".equals(queryType)) {
            List<Map<String, Object>> permissionsList = permissionsDao.findAll().stream()
                    .map(this::permissionToMap)
                    .collect(Collectors.toList());
            Map<String, Object> result = new HashMap<>();
            result.put("permissions", permissionsList);
            return result;
        }

        log.warn("UNKNOWN_SERVICE_QUERY_TYPE queryType={}", queryType);
        return null;
    }

    private Map<String, Object> userToMap(users u) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", u.getId().toString());
        m.put("username", u.getUsername());
        m.put("email", u.getEmail());
        m.put("firstName", u.getFirstName());
        m.put("lastName", u.getLastName());
        m.put("phoneNumber", u.getPhoneNumber());
        m.put("status", u.getStatus());
        m.put("createdAt", u.getCreatedAt() != null ? u.getCreatedAt().toString() : null);
        return m;
    }

    private Map<String, Object> roleToMap(roles r) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", r.getId().toString());
        m.put("roleName", r.getRoleName());
        m.put("description", r.getDescription());
        m.put("status", r.getStatus());
        m.put("createdAt", r.getCreatedAt() != null ? r.getCreatedAt().toString() : null);
        return m;
    }

    private Map<String, Object> permissionToMap(permissions p) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", p.getId().toString());
        m.put("resource", p.getResource());
        m.put("action", p.getAction());
        m.put("description", p.getDescription());
        return m;
    }
}
