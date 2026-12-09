package com.nilechainlabs.membership.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class MembershipRequestCreateRequest {
    @NotNull(message = "cellId is required")
    private UUID cellId;

    @Size(max = 500)
    private String reason;
}
