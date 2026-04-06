package com.polling.engine.service;

import com.polling.engine.dto.PollResponse;
import com.polling.engine.entity.Poll;
import com.polling.engine.exception.PollNotFoundException;
import com.polling.engine.repository.PollRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PollService {

    private final PollRepository pollRepository;
    private final CacheService cacheService;

    @Transactional(readOnly = true)
    public PollResponse getPollByCode(String code) {
        // Check cache first
        return cacheService.getPollMetadata(code)
                .orElseGet(() -> {
                    Poll poll = pollRepository.findByCodeWithOptions(code)
                            .orElseThrow(() -> new PollNotFoundException(code));
                    PollResponse response = mapToResponse(poll);
                    cacheService.cachePollMetadata(code, response);
                    return response;
                });
    }

    @Transactional(readOnly = true)
    public Poll getPollEntityByCode(String code) {
        return pollRepository.findByCodeWithOptions(code)
                .orElseThrow(() -> new PollNotFoundException(code));
    }

    @Transactional(readOnly = true)
    public Page<PollResponse> getOpenPolls(int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return pollRepository.findOpenPolls(pageRequest).map(this::mapToResponse);
    }

    private PollResponse mapToResponse(Poll poll) {
        return PollResponse.builder()
                .id(poll.getId())
                .code(poll.getCode())
                .question(poll.getQuestion())
                .status(poll.isOpen() ? "OPEN" : "CLOSED")
                .expiresAt(poll.getExpiresAt())
                .createdAt(poll.getCreatedAt())
                .options(poll.getOptions().stream()
                        .map(o -> PollResponse.OptionDto.builder()
                                .id(o.getId())
                                .text(o.getText())
                                .build())
                        .toList())
                .build();
    }
}
