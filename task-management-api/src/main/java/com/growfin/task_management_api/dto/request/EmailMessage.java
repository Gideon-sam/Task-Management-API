package com.growfin.task_management_api.dto.request;

// The JSON body sent to the email provider: POST /mock/email.
public record EmailMessage(String to, String subject, String text) {
}
