package com.polling.engine.service;

import com.polling.engine.dto.VoteRequest;
import com.polling.engine.dto.VoteResponse;
import com.polling.engine.entity.Poll;
import com.polling.engine.entity.PollOption;
import com.polling.engine.entity.Vote;
import com.polling.engine.exception.InvalidOptionException;
import com.polling.engine.exception.PollClosedException;
import com.polling.engine.exception.PollNotFoundException;
import com.polling.engine.exception.VoteNotFoundException;
import com.polling.engine.repository.PollOptionRepository;
import com.polling.engine.repository.PollRepository;
import com.polling.engine.repository.VoteRepository;
import com.polling.engine.websocket.PollResultsBroadcastService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VoteServiceTest {

    @Mock private VoteRepository voteRepository;
    @Mock private PollRepository pollRepository;
    @Mock private PollOptionRepository pollOptionRepository;
    @Mock private CacheService cacheService;
    @Mock private PollResultsBroadcastService broadcastService;

    @InjectMocks private VoteService voteService;

    private Poll openPoll;
    private PollOption optionA;
    private PollOption optionB;

    @BeforeEach
    void setUp() {
        openPoll = new Poll();
        openPoll.setId("poll_001");
        openPoll.setCode("FT2024");
        openPoll.setQuestion("Test question?");
        openPoll.setStatus("OPEN");
        openPoll.setCreatedAt(Instant.now());

        optionA = new PollOption();
        optionA.setId("opt_001a");
        optionA.setText("Option A");
        optionA.setVoteCount(5);
        optionA.setPoll(openPoll);

        optionB = new PollOption();
        optionB.setId("opt_001b");
        optionB.setText("Option B");
        optionB.setVoteCount(3);
        optionB.setPoll(openPoll);

        openPoll.setOptions(List.of(optionA, optionB));
    }

    @Test
    @DisplayName("Cast new vote increments option count")
    void castNewVote() {
        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));
        when(voteRepository.findByPollIdAndUserIdForUpdate("poll_001", "user1"))
                .thenReturn(Optional.empty());
        when(voteRepository.save(any(Vote.class))).thenAnswer(inv -> inv.getArgument(0));

        VoteRequest request = new VoteRequest("user1", "opt_001a");
        VoteResponse response = voteService.castVote("FT2024", request);

        assertThat(response.getOptionId()).isEqualTo("opt_001a");
        assertThat(response.getUserId()).isEqualTo("user1");
        verify(pollOptionRepository).incrementVoteCount("opt_001a");
        verify(pollOptionRepository, never()).decrementVoteCount(any());
        verify(cacheService).evictPollResults("FT2024");
    }

    @Test
    @DisplayName("Switch vote atomically decrements old and increments new")
    void switchVoteAtomically() {
        Vote existingVote = new Vote();
        existingVote.setId(1L);
        existingVote.setPollId("poll_001");
        existingVote.setUserId("user1");
        existingVote.setOptionId("opt_001a");
        existingVote.setCreatedAt(Instant.now());
        existingVote.setUpdatedAt(Instant.now());

        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));
        when(voteRepository.findByPollIdAndUserIdForUpdate("poll_001", "user1"))
                .thenReturn(Optional.of(existingVote));
        when(voteRepository.save(any(Vote.class))).thenAnswer(inv -> inv.getArgument(0));

        VoteRequest request = new VoteRequest("user1", "opt_001b");
        VoteResponse response = voteService.castVote("FT2024", request);

        assertThat(response.getOptionId()).isEqualTo("opt_001b");
        verify(pollOptionRepository).decrementVoteCount("opt_001a");
        verify(pollOptionRepository).incrementVoteCount("opt_001b");
        verify(cacheService).evictPollResults("FT2024");
    }

    @Test
    @DisplayName("Voting same option is idempotent - no count changes")
    void idempotentVoteSameOption() {
        Vote existingVote = new Vote();
        existingVote.setId(1L);
        existingVote.setPollId("poll_001");
        existingVote.setUserId("user1");
        existingVote.setOptionId("opt_001a");
        existingVote.setCreatedAt(Instant.now());
        existingVote.setUpdatedAt(Instant.now());

        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));
        when(voteRepository.findByPollIdAndUserIdForUpdate("poll_001", "user1"))
                .thenReturn(Optional.of(existingVote));

        VoteRequest request = new VoteRequest("user1", "opt_001a");
        VoteResponse response = voteService.castVote("FT2024", request);

        assertThat(response.getOptionId()).isEqualTo("opt_001a");
        verify(pollOptionRepository, never()).incrementVoteCount(any());
        verify(pollOptionRepository, never()).decrementVoteCount(any());
    }

    @Test
    @DisplayName("Voting on closed poll throws PollClosedException")
    void voteOnClosedPoll() {
        openPoll.setStatus("CLOSED");
        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));

        VoteRequest request = new VoteRequest("user1", "opt_001a");
        assertThatThrownBy(() -> voteService.castVote("FT2024", request))
                .isInstanceOf(PollClosedException.class);
    }

    @Test
    @DisplayName("Voting on expired poll throws PollClosedException")
    void voteOnExpiredPoll() {
        openPoll.setExpiresAt(Instant.now().minusSeconds(3600));
        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));

        VoteRequest request = new VoteRequest("user1", "opt_001a");
        assertThatThrownBy(() -> voteService.castVote("FT2024", request))
                .isInstanceOf(PollClosedException.class);
    }

    @Test
    @DisplayName("Voting on nonexistent poll throws PollNotFoundException")
    void voteOnNonexistentPoll() {
        when(pollRepository.findByCodeWithOptions("NOPE")).thenReturn(Optional.empty());

        VoteRequest request = new VoteRequest("user1", "opt_001a");
        assertThatThrownBy(() -> voteService.castVote("NOPE", request))
                .isInstanceOf(PollNotFoundException.class);
    }

    @Test
    @DisplayName("Voting with invalid option throws InvalidOptionException")
    void voteWithInvalidOption() {
        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));

        VoteRequest request = new VoteRequest("user1", "opt_999");
        assertThatThrownBy(() -> voteService.castVote("FT2024", request))
                .isInstanceOf(InvalidOptionException.class);
    }

    @Test
    @DisplayName("Retract vote decrements count and deletes vote")
    void retractVote() {
        Vote existingVote = new Vote();
        existingVote.setId(1L);
        existingVote.setPollId("poll_001");
        existingVote.setUserId("user1");
        existingVote.setOptionId("opt_001a");
        existingVote.setCreatedAt(Instant.now());
        existingVote.setUpdatedAt(Instant.now());

        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));
        when(voteRepository.findByPollIdAndUserIdForUpdate("poll_001", "user1"))
                .thenReturn(Optional.of(existingVote));

        voteService.retractVote("FT2024", "user1");

        verify(pollOptionRepository).decrementVoteCount("opt_001a");
        verify(voteRepository).delete(existingVote);
        verify(cacheService).evictPollResults("FT2024");
    }

    @Test
    @DisplayName("Retract nonexistent vote throws VoteNotFoundException")
    void retractNonexistentVote() {
        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));
        when(voteRepository.findByPollIdAndUserIdForUpdate("poll_001", "user1"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> voteService.retractVote("FT2024", "user1"))
                .isInstanceOf(VoteNotFoundException.class);
    }

    @Test
    @DisplayName("Get user vote returns current vote")
    void getUserVote() {
        Vote existingVote = new Vote();
        existingVote.setId(1L);
        existingVote.setPollId("poll_001");
        existingVote.setUserId("user1");
        existingVote.setOptionId("opt_001a");
        existingVote.setCreatedAt(Instant.now());
        existingVote.setUpdatedAt(Instant.now());

        when(pollRepository.findByCodeWithOptions("FT2024")).thenReturn(Optional.of(openPoll));
        when(voteRepository.findByPollIdAndUserId("poll_001", "user1"))
                .thenReturn(Optional.of(existingVote));

        VoteResponse response = voteService.getUserVote("FT2024", "user1");

        assertThat(response.getOptionId()).isEqualTo("opt_001a");
        assertThat(response.getOptionText()).isEqualTo("Option A");
    }
}
