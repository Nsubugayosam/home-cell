package com.nilechainlabs.matching.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "cell_search_projection", schema = "matching_schema")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class cell_search_projection {

    @Id
    @Column(name = "cell_id")
    private UUID cellId;

    @Column(name = "cell_name", nullable = false)
    private String cellName;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "location_type", nullable = false, length = 20)
    @Builder.Default
    private String locationType = "PRIVATE";

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "DRAFT";

    @Column(name = "accepting_members", nullable = false)
    @Builder.Default
    private boolean acceptingMembers = true;

    @Column(nullable = false)
    @Builder.Default
    private Integer capacity = 1;

    @Column(name = "current_member_count", nullable = false)
    @Builder.Default
    private Integer currentMemberCount = 0;

    @Column(name = "meeting_day", length = 10)
    private String meetingDay;

    @Column(name = "meeting_start_time")
    private LocalTime meetingStartTime;

    @Column(name = "meeting_end_time")
    private LocalTime meetingEndTime;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
