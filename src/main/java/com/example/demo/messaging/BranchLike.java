package com.example.demo.messaging;

import com.example.demo.branch.Branch;
import com.example.demo.user.User;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "branch_likes",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_branch_likes_branch_user",
                columnNames = {"branch_id", "user_id"}
        ),
        indexes = {
                @Index(name = "idx_branch_likes_branch_id", columnList = "branch_id"),
                @Index(name = "idx_branch_likes_user_id", columnList = "user_id")
        }
)
public class BranchLike {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "branch_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_branch_likes_branch")
    )
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_branch_likes_user")
    )
    private User user;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BranchLike() {
    }

    public BranchLike(Branch branch, User user) {
        this.branch = branch;
        this.user = user;
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public Branch getBranch() {
        return branch;
    }

    public User getUser() {
        return user;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
