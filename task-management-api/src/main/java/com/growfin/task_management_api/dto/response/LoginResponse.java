package com.growfin.task_management_api.dto.response;

// Send the token back on every request as "Authorization: Bearer <accessToken>".
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
}
