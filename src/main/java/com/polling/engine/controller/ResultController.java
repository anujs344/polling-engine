package com.polling.engine.controller;

import com.polling.engine.dto.PollResultsResponse;
import com.polling.engine.service.ResultService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/polls/{code}/results")
@RequiredArgsConstructor
public class ResultController {

    private final ResultService resultService;

    /**
     * Get current results snapshot for a poll.
     * Returns each option with vote count and percentage.
     */
    @GetMapping
    public ResponseEntity<PollResultsResponse> getPollResults(@PathVariable String code) {
        return ResponseEntity.ok(resultService.getPollResults(code));
    }
}
