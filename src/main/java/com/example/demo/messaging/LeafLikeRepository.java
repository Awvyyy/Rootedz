package com.example.demo.messaging;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface LeafLikeRepository extends JpaRepository<LeafLike, UUID> {
    boolean existsByLeaf_IdAndUser_Id(Long leafId, Long userId);

    Optional<LeafLike> findByLeaf_IdAndUser_Id(Long leafId, Long userId);

    long countByLeaf_Id(Long leafId);

    @Query("""
            select leafLike.leaf.id
            from LeafLike leafLike
            where leafLike.user.id = :userId
              and leafLike.leaf.id in :leafIds
            """)
    Set<Long> findLikedLeafIds(
            @Param("userId") Long userId,
            @Param("leafIds") Collection<Long> leafIds
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from LeafLike leafLike
            where leafLike.leaf.id = :leafId
              and leafLike.user.id = :userId
            """)
    int deleteLike(
            @Param("leafId") Long leafId,
            @Param("userId") Long userId
    );

    @Modifying(flushAutomatically = true)
    @Query("delete from LeafLike leafLike where leafLike.leaf.id = :leafId")
    int deleteAllByLeafId(@Param("leafId") Long leafId);

    @Modifying(flushAutomatically = true)
    @Query("delete from LeafLike leafLike where leafLike.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
