package com.polling.engine.repository;

import com.polling.engine.entity.Poll;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PollRepository extends JpaRepository<Poll, String> {

    @Query("SELECT p FROM Poll p LEFT JOIN FETCH p.options WHERE p.code = :code")
    Optional<Poll> findByCodeWithOptions(String code);

    Optional<Poll> findByCode(String code);

    @Query("SELECT p FROM Poll p WHERE p.status = 'OPEN' AND (p.expiresAt IS NULL OR p.expiresAt > CURRENT_TIMESTAMP)")
    Page<Poll> findOpenPolls(Pageable pageable);
}
