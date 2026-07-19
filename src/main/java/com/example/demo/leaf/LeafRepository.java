package com.example.demo.leaf;

import com.example.demo.branch.Branch;
import com.example.demo.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LeafRepository extends JpaRepository<Leaf, Long> {

    boolean existsByCommentaryAndUserAndBranch(String commentary, User user, Branch branch);

    Optional<Leaf> findLeafByCommentaryAndUserAndBranch(String commentary, User user, Branch branch);

    @EntityGraph(attributePaths = {"branch", "user"})
    Page<Leaf> findAllByBranch_IdOrderByCreatedAtAscIdAsc(
            Long branchId,
            Pageable pageable
    );

    boolean existsByBranch_Id(Long branchId);

    boolean existsByUser_Id(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select leaf from Leaf leaf where leaf.id = :leafId")
    Optional<Leaf> findByIdForUpdate(@Param("leafId") Long leafId);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Leaf leaf
            set leaf.rating = leaf.rating + 1
            where leaf.id = :leafId
              and leaf.rating < 2147483647
            """)
    int incrementRating(@Param("leafId") Long leafId);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Leaf leaf
            set leaf.rating = leaf.rating - 1
            where leaf.id = :leafId
              and leaf.rating > 0
            """)
    int decrementRating(@Param("leafId") Long leafId);

    /**
     * Locks every Leaf liked by the account after Branch locks have been taken.
     * Ordering makes concurrent account cleanup deterministic. The outer
     * aggregate returns only the number of locked rows, keeping memory bounded.
     */
    @Query(value = """
            select count(*)
            from (
                select leaf.id
                from leaves leaf
                join leaf_likes leaf_like
                  on leaf_like.leaf_id = leaf.id
                where leaf_like.user_id = :userId
                order by leaf.id
                for update of leaf
            ) locked_leaves
            """, nativeQuery = true)
    long lockLikedLeavesForUpdate(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            update leaves leaf
            set rating = leaf.rating - 1
            from leaf_likes leaf_like
            where leaf_like.user_id = :userId
              and leaf_like.leaf_id = leaf.id
              and leaf.rating > 0
            """, nativeQuery = true)
    int decrementRatingsLikedByUser(@Param("userId") Long userId);
}
