package com.polling.engine.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "votes", uniqueConstraints = {
    @UniqueConstraint(name = "uq_votes_poll_user", columnNames = {"poll_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
public class Vote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "poll_id", length = 50, nullable = false)
    private String pollId;

    @Column(name = "user_id", length = 100, nullable = false)
    private String userId;

    @Column(name = "option_id", length = 50, nullable = false)
    private String optionId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
