package com.example.demo.root;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RootRepository extends JpaRepository<Root, Long> {

    Optional<Root> findById(Long id);

    boolean existsById(Long id);

    Optional<Root> findByTitle(String title);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select root from Root root where root.title = :title")
    Optional<Root> findByTitleForUpdate(@Param("title") String title);

    boolean existsByTitle(String title);

    Optional<Root> findByDescription(String description);

    boolean existsByDescription(String description);

    boolean existsByUser_Id(Long userId);

    @EntityGraph(attributePaths = "user")
    Page<Root> findAllByOrderByActivityRatingDescTitleAscIdAsc(Pageable pageable);
}
