package com.example.demo.user;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository <User, Long> {

    Optional<User> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    boolean existsById(Long id);

    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("""
            select case when count(u) > 0 then true else false end
            from User u
            where lower(u.email) = lower(:email)
            """)
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    @Query("select u from User u where lower(u.username) = lower(:username)")
    Optional<User> findByUsernameIgnoreCase(@Param("username") String username);

    @Query("""
            select case when count(u) > 0 then true else false end
            from User u
            where lower(u.username) = lower(:username)
            """)
    boolean existsByUsernameIgnoreCase(@Param("username") String username);

    @Modifying(flushAutomatically = true)
    @Query("""
            update User u
            set u.messages = u.messages + :delta
            where u.id = :userId
              and u.messages + :delta >= 0
            """)
    int adjustMessages(
            @Param("userId") Long userId,
            @Param("delta") long delta
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update User u
            set u.commends = u.commends + :delta
            where u.id = :userId
              and u.commends + :delta >= 0
            """)
    int adjustCommends(
            @Param("userId") Long userId,
            @Param("delta") long delta
    );

    /**
     * Locks all authors affected by removal of an account's cast likes. Branch
     * and Leaf recipients are combined before ordering so user rows always use
     * one global lock order.
     */
    @Query(value = """
            select count(*)
            from (
                select recipient.id
                from users recipient
                where recipient.id in (
                    select branch.author_id
                    from branch_likes branch_like
                    join branches branch
                      on branch.id = branch_like.branch_id
                    where branch_like.user_id = :userId
                    union
                    select leaf.author_id
                    from leaf_likes leaf_like
                    join leaves leaf
                      on leaf.id = leaf_like.leaf_id
                    where leaf_like.user_id = :userId
                )
                order by recipient.id
                for update of recipient
            ) locked_recipients
            """, nativeQuery = true)
    long lockLikeRecipientsForUpdate(@Param("userId") Long userId);

    /**
     * Removes all helpful marks contributed by one account in a single grouped
     * update. The non-negative predicate turns stale counters into an explicit
     * affected-row invariant failure instead of silently underflowing them.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            with recipient_deltas as (
                select likes.author_id, sum(likes.like_count) as like_count
                from (
                    select branch.author_id, count(*)::bigint as like_count
                    from branch_likes branch_like
                    join branches branch
                      on branch.id = branch_like.branch_id
                    where branch_like.user_id = :userId
                    group by branch.author_id
                    union all
                    select leaf.author_id, count(*)::bigint as like_count
                    from leaf_likes leaf_like
                    join leaves leaf
                      on leaf.id = leaf_like.leaf_id
                    where leaf_like.user_id = :userId
                    group by leaf.author_id
                ) likes
                group by likes.author_id
            )
            update users recipient
            set commends = recipient.commends - recipient_deltas.like_count
            from recipient_deltas
            where recipient.id = recipient_deltas.author_id
              and recipient.commends >= recipient_deltas.like_count
            """, nativeQuery = true)
    int decrementHelpfulMarksFromLikesCastByUser(@Param("userId") Long userId);

}
