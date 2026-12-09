package tz.training.telemetry.repo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import tz.training.telemetry.domain.Tag;

public interface TagRepository extends JpaRepository<Tag, Long> {
    Optional<Tag> findByName(String name);

    List<Tag> findByPlcAlarmCoilIsNotNull();

    List<Tag> findAllByOrderByIdAsc();
}
