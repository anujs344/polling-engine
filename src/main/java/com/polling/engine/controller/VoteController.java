package com.polling.engine.controller;

import com.polling.engine.dto.VoteRequest;
import com.polling.engine.dto.VoteResponse;
import com.polling.engine.service.RateLimiterService;
import com.polling.engine.service.VoteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/polls/{code}/vote")
@RequiredArgsConstructor
public class VoteController {

    private final VoteService voteService;
    private final RateLimiterService rateLimiterService;

    /**
     * Cast or change a vote on a poll.
     * Idempotent: if the user already voted, the previous vote is replaced atomically.
     */
    @PostMapping
    public ResponseEntity<VoteResponse> castVote(
            @PathVariable String code,
            @Valid @RequestBody VoteRequest request) {
        rateLimiterService.checkRateLimit(request.getUserId());
        VoteResponse response = voteService.castVote(code, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Retract (remove) a vote entirely.
     */
    @DeleteMapping
    public ResponseEntity<Void> retractVote(
            @PathVariable String code,
            @RequestHeader("X-User-Id") String userId) {
        rateLimiterService.checkRateLimit(userId);
        voteService.retractVote(code, userId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Get the current user's vote on a poll.
     */
    @GetMapping
    public ResponseEntity<VoteResponse> getUserVote(
            @PathVariable String code,
            @RequestHeader("X-User-Id") String userId) {
        return ResponseEntity.ok(voteService.getUserVote(code, userId));
    }
}
