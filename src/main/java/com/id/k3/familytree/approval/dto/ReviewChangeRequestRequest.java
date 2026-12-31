package com.id.k3.familytree.approval.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional review payload when an administrator approves or rejects a change request.
 */
public record ReviewChangeRequestRequest(
        @Size(max = 1000, message = "Comment must not exceed 1000 characters") String comment) {}
