package com.polling.engine.controller;

import com.polling.engine.dto.PollResponse;
import com.polling.engine.service.PollService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/polls")
@RequiredArgsConstructor
public class PollController {

    private final PollService pollService;

    /**
     * Get poll details by its shareable code.
     */
    @GetMapping("/{code}")
    public ResponseEntity<PollResponse> getPollByCode(@PathVariable String code) {
        return ResponseEntity.ok(pollService.getPollByCode(code));
    }

    /**
     * List open polls with pagination.
     */
    @GetMapping
    public ResponseEntity<Page<PollResponse>> listPolls(
            @RequestParam(defaultValue = "open") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(pollService.getOpenPolls(page, size));
    }
}
