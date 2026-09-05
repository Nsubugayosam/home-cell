package com.nilechainlabs.authentication.dto;

import java.util.UUID;

public record PublicSignupResponse(UUID id, String email, String status, String message) {
}