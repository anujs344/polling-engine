package com.polling.engine.service;

import com.polling.engine.dto.VoteRequest;
import com.polling.engine.dto.VoteResponse;
import com.polling.engine.dto.WebSocketMessage;
import com.polling.engine.entity.Poll;
import com.polling.engine.entity.PollOption;
import com.polling.engine.entity.Vote;
import com.polling.engine.exception.*;
import com.polling.engine.repository.PollOptionRepository;
import com.polling.engine.repository.PollRepository;
import com.polling.engine.repository.VoteRepository;
import com.polling.engine.websocket.PollResultsBroadcastService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Core voting service implementing atomic vote-switch operations.
 *
 * Concurrency Strategy:
 * - Uses database-level pessimistic locking (SELECT FOR UPDATE) on the vote row
 *   to serialize concurrent vote operations from the same user on the same poll.
 * - Option vote_count updates use atomic SQL UPDATE statements (increment/decrement)
 *   which are safe under concurrent access from different users.
 * - The entire vote-switch (decrement old + increment new + upsert vote) runs in
 *   a single database transaction, ensuring atomicity.
 * - A CHECK constraint on vote_count >= 0 prevents negative counts even under races.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoteService {

    private final VoteRepository voteRepository;
    private final PollRepository pollRepository;
    private final PollOptionRepository pollOptionRepository;
    private final CacheService cacheService;
    private final PollResultsBroadcastService broadcastService;

    /**
     * Cast or change a vote. This is the core atomic operation.
     *
     * Within a single transaction:
     * 1. Validate the poll is open and the option belongs to it
     * 2. Lock the existing vote row (if any) with SELECT FOR UPDATE
     * 3. If switching: decrement old option count, increment new option count
     * 4. If new vote: just increment new option count
     * 5. Upsert the vote record
     * 6. Invalidate cache and broadcast update
     */
    @Transactional
    public VoteResponse castVote(String pollCode, VoteRequest request) {
        // 1. Validate poll
        Poll poll = pollRepository.findByCodeWithOptions(pollCode)
                .orElseThrow(() -> new PollNotFoundException(pollCode));

        if (!poll.isOpen()) {
            throw new PollClosedException(pollCode);
        }

        // 2. Validate option belongs to this poll
        PollOption targetOption = poll.getOptions().stream()
                .filter(o -> o.getId().equals(request.getOptionId()))
                .findFirst()
                .orElseThrow(() -> new InvalidOptionException(request.getOptionId(), pollCode));

        // 3. Lock existing vote (if any) to prevent concurrent modifications
        Optional<Vote> existingVote = voteRepository.findByPollIdAndUserIdForUpdate(
                poll.getId(), request.getUserId());

        List<WebSocketMessage.OptionChange> changes = new ArrayList<>();

        if (existingVote.isPresent()) {
            Vote vote = existingVote.get();
            final String previousOptionId = vote.getOptionId();

            if (previousOptionId.equals(request.getOptionId())) {
                // Same option - idempotent, no changes needed
                return buildVoteResponse(poll, vote, targetOption);
            }

            // 4. Atomic switch: decrement old, increment new
            pollOptionRepository.decrementVoteCount(previousOptionId);
            pollOptionRepository.incrementVoteCount(request.getOptionId());

            // Update vote record
            vote.setOptionId(request.getOptionId());
            vote.setUpdatedAt(Instant.now());
            voteRepository.save(vote);

            // Build change delta for WebSocket
            PollOption oldOption = poll.getOptions().stream()
                    .filter(o -> o.getId().equals(previousOptionId))
                    .findFirst().orElse(null);
            if (oldOption != null) {
                changes.add(WebSocketMessage.OptionChange.builder()
                        .optionId(previousOptionId)
                        .votes(oldOption.getVoteCount() - 1)
                        .delta(-1)
                        .build());
            }
            changes.add(WebSocketMessage.OptionChange.builder()
                    .optionId(request.getOptionId())
                    .votes(targetOption.getVoteCount() + 1)
                    .delta(1)
                    .build());

        } else {
            // 5. New vote: just increment
            pollOptionRepository.incrementVoteCount(request.getOptionId());

            Vote vote = new Vote();
            vote.setPollId(poll.getId());
            vote.setUserId(request.getUserId());
            vote.setOptionId(request.getOptionId());
            vote.setCreatedAt(Instant.now());
            vote.setUpdatedAt(Instant.now());
            voteRepository.save(vote);

            changes.add(WebSocketMessage.OptionChange.builder()
                    .optionId(request.getOptionId())
                    .votes(targetOption.getVoteCount() + 1)
                    .delta(1)
                    .build());

            existingVote = Optional.of(vote);
        }

        // 6. Invalidate cached results so next fetch gets fresh data
        cacheService.evictPollResults(pollCode);

        // 7. Broadcast real-time update via WebSocket (after transaction commits)
        broadcastService.broadcastVoteUpdate(pollCode, changes);

        return buildVoteResponse(poll, existingVote.get(), targetOption);
    }

    /**
     * Retract (remove) a vote entirely.
     */
    @Transactional
    public void retractVote(String pollCode, String userId) {
        Poll poll = pollRepository.findByCodeWithOptions(pollCode)
                .orElseThrow(() -> new PollNotFoundException(pollCode));

        if (!poll.isOpen()) {
            throw new PollClosedException(pollCode);
        }

        Vote vote = voteRepository.findByPollIdAndUserIdForUpdate(poll.getId(), userId)
                .orElseThrow(() -> new VoteNotFoundException(pollCode, userId));

        // Decrement the option count
        pollOptionRepository.decrementVoteCount(vote.getOptionId());

        // Delete the vote
        voteRepository.delete(vote);

        // Invalidate cache
        cacheService.evictPollResults(pollCode);

        // Broadcast update
        PollOption option = poll.getOptions().stream()
                .filter(o -> o.getId().equals(vote.getOptionId()))
                .findFirst().orElse(null);

        List<WebSocketMessage.OptionChange> changes = new ArrayList<>();
        if (option != null) {
            changes.add(WebSocketMessage.OptionChange.builder()
                    .optionId(vote.getOptionId())
                    .votes(option.getVoteCount() - 1)
                    .delta(-1)
                    .build());
        }
        broadcastService.broadcastVoteUpdate(pollCode, changes);
    }

    /**
     * Get the current vote of a user on a poll.
     */
    @Transactional(readOnly = true)
    public VoteResponse getUserVote(String pollCode, String userId) {
        Poll poll = pollRepository.findByCodeWithOptions(pollCode)
                .orElseThrow(() -> new PollNotFoundException(pollCode));

        Vote vote = voteRepository.findByPollIdAndUserId(poll.getId(), userId)
                .orElseThrow(() -> new VoteNotFoundException(pollCode, userId));

        PollOption option = poll.getOptions().stream()
                .filter(o -> o.getId().equals(vote.getOptionId()))
                .findFirst().orElse(null);

        return buildVoteResponse(poll, vote, option);
    }

    private VoteResponse buildVoteResponse(Poll poll, Vote vote, PollOption option) {
        return VoteResponse.builder()
                .pollId(poll.getId())
                .pollCode(poll.getCode())
                .userId(vote.getUserId())
                .optionId(vote.getOptionId())
                .optionText(option != null ? option.getText() : null)
                .votedAt(vote.getUpdatedAt())
                .build();
    }
}
