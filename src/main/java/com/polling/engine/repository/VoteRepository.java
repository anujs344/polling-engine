package com.polling.engine.repository;

import com.polling.engine.entity.Vote;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface VoteRepository extends JpaRepository<Vote, Long> {

    Optional<Vote> findByPollIdAndUserId(String pollId, String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vote v WHERE v.pollId = :pollId AND v.userId = :userId")
    Optional<Vote> findByPollIdAndUserIdForUpdate(String pollId, String userId);
}
