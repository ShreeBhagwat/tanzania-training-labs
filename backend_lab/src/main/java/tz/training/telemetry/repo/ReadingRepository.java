package tz.training.telemetry.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tz.training.telemetry.domain.Reading;

public interface ReadingRepository extends JpaRepository<Reading, Long> {

    /** Latest stored reading of one tag. Uses index (tag_id, ts). In Postgres, see DISTINCT ON in db/queries.sql. */
    Optional<Reading> findFirstByTagIdOrderByTsDesc(Long tagId);

    List<Reading> findByTagIdAndTsGreaterThanEqualAndTsLessThanOrderByTsAsc(Long tagId, Instant from, Instant to);

    @Query("select r from Reading r where r.tagId = :tagId order by r.ts desc")
    List<Reading> findLatest(@Param("tagId") Long tagId, Pageable page);

    long countByTagId(Long tagId);

    // TODO(trainee): Exercise 4 - retention. Use this from a @Scheduled job (e.g. daily at 02:00)
    //  to delete readings older than 90 days. On Postgres with monthly partitions you would
    //  DROP the old partition instead (instant, no table bloat) - see db/schema.sql.
    @Modifying
    @Query("delete from Reading r where r.ts < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
