package com.nilechainlabs.membership.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class MembershipTransferRequest {
    @NotNull(message = "targetCellId is required")
    private UUID targetCellId;

    @Size(max = 500)
    private String reason;
}
