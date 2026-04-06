package com.polling.engine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PollResultsResponse {
    private String pollId;
    private String code;
    private String question;
    private String status;
    private int totalVotes;
    private List<OptionResult> options;
    private Instant updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OptionResult {
        private String id;
        private String text;
        private int votes;
        private double pct;
    }
}
