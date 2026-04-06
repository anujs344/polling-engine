package com.polling.engine.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.polling.engine.dto.PollResponse;
import com.polling.engine.dto.PollResultsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CacheService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String POLL_METADATA_KEY = "poll:metadata:";
    private static final String POLL_RESULTS_KEY = "poll:results:";

    @Value("${polling.cache.poll-metadata-ttl-seconds:300}")
    private long metadataTtlSeconds;

    @Value("${polling.cache.results-ttl-seconds:10}")
    private long resultsTtlSeconds;

    // --- Poll Metadata Cache ---

    public Optional<PollResponse> getPollMetadata(String code) {
        try {
            String json = redisTemplate.opsForValue().get(POLL_METADATA_KEY + code);
            if (json != null) {
                return Optional.of(objectMapper.readValue(json, PollResponse.class));
            }
        } catch (Exception e) {
            log.warn("Failed to read poll metadata from cache for code={}", code, e);
        }
        return Optional.empty();
    }

    public void cachePollMetadata(String code, PollResponse poll) {
        try {
            String json = objectMapper.writeValueAsString(poll);
            redisTemplate.opsForValue().set(
                    POLL_METADATA_KEY + code, json, Duration.ofSeconds(metadataTtlSeconds));
        } catch (JsonProcessingException e) {
            log.warn("Failed to cache poll metadata for code={}", code, e);
        }
    }

    public void evictPollMetadata(String code) {
        redisTemplate.delete(POLL_METADATA_KEY + code);
    }

    // --- Poll Results Cache ---

    public Optional<PollResultsResponse> getPollResults(String code) {
        try {
            String json = redisTemplate.opsForValue().get(POLL_RESULTS_KEY + code);
            if (json != null) {
                return Optional.of(objectMapper.readValue(json, PollResultsResponse.class));
            }
        } catch (Exception e) {
            log.warn("Failed to read poll results from cache for code={}", code, e);
        }
        return Optional.empty();
    }

    public void cachePollResults(String code, PollResultsResponse results) {
        try {
            String json = objectMapper.writeValueAsString(results);
            redisTemplate.opsForValue().set(
                    POLL_RESULTS_KEY + code, json, Duration.ofSeconds(resultsTtlSeconds));
        } catch (JsonProcessingException e) {
            log.warn("Failed to cache poll results for code={}", code, e);
        }
    }

    public void evictPollResults(String code) {
        redisTemplate.delete(POLL_RESULTS_KEY + code);
    }
}
