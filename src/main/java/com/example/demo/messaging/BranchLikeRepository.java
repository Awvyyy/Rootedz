package com.example.demo.messaging;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface BranchLikeRepository extends JpaRepository<BranchLike, UUID> {

    boolean existsByBranch_IdAndUser_Id(Long branchId, Long userId);

    @Query("""
            select branchLike.branch.id
            from BranchLike branchLike
            where branchLike.user.id = :userId
              and branchLike.branch.id in :branchIds
            """)
    Set<Long> findLikedBranchIds(
            @Param("userId") Long userId,
            @Param("branchIds") Collection<Long> branchIds
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from BranchLike branchLike
            where branchLike.branch.id = :branchId
              and branchLike.user.id = :userId
            """)
    int deleteLike(
            @Param("branchId") Long branchId,
            @Param("userId") Long userId
    );

    @Modifying(flushAutomatically = true)
    @Query("delete from BranchLike branchLike where branchLike.branch.id = :branchId")
    int deleteAllByBranchId(@Param("branchId") Long branchId);

    @Modifying(flushAutomatically = true)
    @Query("delete from BranchLike branchLike where branchLike.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
