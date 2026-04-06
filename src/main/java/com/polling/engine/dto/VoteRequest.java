package com.polling.engine.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VoteRequest {

    @NotBlank(message = "userId is required")
    private String userId;

    @NotBlank(message = "optionId is required")
    private String optionId;
}
