package com.polling.engine.repository;

import com.polling.engine.entity.PollOption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PollOptionRepository extends JpaRepository<PollOption, String> {

    List<PollOption> findByPollIdOrderByIdAsc(String pollId);

    @Modifying
    @Query("UPDATE PollOption o SET o.voteCount = o.voteCount + 1 WHERE o.id = :optionId")
    int incrementVoteCount(String optionId);

    @Modifying
    @Query("UPDATE PollOption o SET o.voteCount = o.voteCount - 1 WHERE o.id = :optionId AND o.voteCount > 0")
    int decrementVoteCount(String optionId);
}
