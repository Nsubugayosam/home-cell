package com.nilechainlabs.membership.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MembershipDecisionRequest {
    @Size(max = 500)
    private String reason;
}
