package com.example.demo.branch;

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
public interface BranchRepository extends JpaRepository<Branch, Long> {

    @EntityGraph(attributePaths = {"root", "user"})
    Optional<Branch> findBranchById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select branch from Branch branch where branch.id = :id")
    Optional<Branch> findBranchByIdForUpdate(@Param("id") Long id);

    Optional<Branch> findBranchByTitle(String title);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select branch from Branch branch where branch.title = :title")
    Optional<Branch> findBranchByTitleForUpdate(@Param("title") String title);

    Optional<Branch> findBranchByTitleAndDescription(String title, String Description);

    boolean existsBranchByTitle(String title);

    boolean existsBranchByDescription(String description);

    boolean existsBranchByTitleAndDescription(String title, String description);

    @EntityGraph(attributePaths = {"root", "user"})
    Page<Branch> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"root", "user"})
    Page<Branch> findAllByRoot_TitleOrderByCreatedAtDescIdDesc(
            String rootTitle,
            Pageable pageable
    );

    boolean existsByUser_Id(Long userId);

    boolean existsByRoot_Id(Long rootId);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Branch branch
            set branch.rating = branch.rating + 1
            where branch.id = :branchId
              and branch.rating < 2147483647
            """)
    int incrementRating(@Param("branchId") Long branchId);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Branch branch
            set branch.rating = branch.rating - 1
            where branch.id = :branchId
              and branch.rating > 0
            """)
    int decrementRating(@Param("branchId") Long branchId);

    /**
     * Locks every Branch liked by the account in a deterministic order.
     *
     * The outer aggregate consumes every locked row but returns only a scalar
     * count, keeping application memory constant regardless of like volume.
     */
    @Query(value = """
            select count(*)
            from (
                select branch.id
                from branches branch
                join branch_likes branch_like
                  on branch_like.branch_id = branch.id
                where branch_like.user_id = :userId
                order by branch.id
                for update of branch
            ) locked_branches
            """, nativeQuery = true)
    long lockLikedBranchesForUpdate(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            update branches branch
            set rating = branch.rating - 1
            from branch_likes branch_like
            where branch_like.user_id = :userId
              and branch_like.branch_id = branch.id
              and branch.rating > 0
            """, nativeQuery = true)
    int decrementRatingsLikedByUser(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Branch branch
            set branch.commentsCount = branch.commentsCount + :delta
            where branch.id = :branchId
              and branch.commentsCount + :delta >= 0
              and branch.commentsCount + :delta <= 2147483647
            """)
    int adjustCommentsCount(
            @Param("branchId") Long branchId,
            @Param("delta") int delta
    );

}
