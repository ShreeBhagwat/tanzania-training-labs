package tz.training.telemetry.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.AlarmState;

public interface AlarmRepository extends JpaRepository<Alarm, Long> {

    /** The one "open" (not fully CLEARED) alarm for a tag+code, if any. */
    Optional<Alarm> findFirstByTagIdAndCodeAndStateInOrderByRaisedAtDesc(Long tagId, String code, Collection<AlarmState> states);

    Optional<Alarm> findFirstByDeviceIdAndCodeAndStateInOrderByRaisedAtDesc(Long deviceId, String code, Collection<AlarmState> states);

    List<Alarm> findByStateInOrderByRaisedAtDesc(Collection<AlarmState> states);

    List<Alarm> findAllByOrderByRaisedAtDesc();

    List<Alarm> findByTagIdOrderByRaisedAtDesc(Long tagId);
}
