package com.polling.engine.service;

import com.polling.engine.dto.PollResultsResponse;
import com.polling.engine.entity.Poll;
import com.polling.engine.entity.PollOption;
import com.polling.engine.exception.PollNotFoundException;
import com.polling.engine.repository.PollOptionRepository;
import com.polling.engine.repository.PollRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ResultService {

    private final PollRepository pollRepository;
    private final PollOptionRepository pollOptionRepository;
    private final CacheService cacheService;

    @Transactional(readOnly = true)
    public PollResultsResponse getPollResults(String code) {
        // Check cache first
        return cacheService.getPollResults(code)
                .orElseGet(() -> {
                    PollResultsResponse results = fetchResultsFromDb(code);
                    cacheService.cachePollResults(code, results);
                    return results;
                });
    }

    private PollResultsResponse fetchResultsFromDb(String code) {
        Poll poll = pollRepository.findByCodeWithOptions(code)
                .orElseThrow(() -> new PollNotFoundException(code));

        List<PollOption> options = pollOptionRepository.findByPollIdOrderByIdAsc(poll.getId());

        int totalVotes = options.stream().mapToInt(PollOption::getVoteCount).sum();

        List<PollResultsResponse.OptionResult> optionResults = options.stream()
                .map(o -> PollResultsResponse.OptionResult.builder()
                        .id(o.getId())
                        .text(o.getText())
                        .votes(o.getVoteCount())
                        .pct(totalVotes > 0
                                ? Math.round(((double) o.getVoteCount() / totalVotes) * 1000.0) / 10.0
                                : 0.0)
                        .build())
                .toList();

        return PollResultsResponse.builder()
                .pollId(poll.getId())
                .code(poll.getCode())
                .question(poll.getQuestion())
                .status(poll.isOpen() ? "OPEN" : "CLOSED")
                .totalVotes(totalVotes)
                .options(optionResults)
                .updatedAt(Instant.now())
                .build();
    }
}
