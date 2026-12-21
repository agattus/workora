package com.workora.clients.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ClientDtos {

    private ClientDtos() {
    }

    public record SaveClientRequest(
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 200) String contactName,
            @Size(max = 320) String email,
            @Size(max = 50) String phone,
            @Size(max = 200) String billingLine1,
            @Size(max = 200) String billingLine2,
            @Size(max = 100) String billingCity,
            @Size(max = 100) String billingState,
            @Size(max = 32) String billingPostalCode,
            @Size(max = 100) String billingCountry,
            String status,
            Long version
    ) {
    }

    public record ClientResponse(
            UUID id,
            String displayName,
            String contactName,
            String email,
            String phone,
            String billingLine1,
            String billingLine2,
            String billingCity,
            String billingState,
            String billingPostalCode,
            String billingCountry,
            String status,
            Instant updatedAt,
            long version
    ) {
    }
}
