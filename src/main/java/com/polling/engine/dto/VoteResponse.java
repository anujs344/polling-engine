package com.polling.engine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VoteResponse {
    private String pollId;
    private String pollCode;
    private String userId;
    private String optionId;
    private String optionText;
    private Instant votedAt;
}
