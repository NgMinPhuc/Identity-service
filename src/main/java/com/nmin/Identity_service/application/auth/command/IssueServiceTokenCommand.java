package com.nmin.Identity_service.application.auth.command;

public record IssueServiceTokenCommand(
        String clientId,
        String clientSecret
) {}
