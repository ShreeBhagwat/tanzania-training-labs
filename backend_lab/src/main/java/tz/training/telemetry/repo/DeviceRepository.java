package tz.training.telemetry.repo;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import tz.training.telemetry.domain.Device;

public interface DeviceRepository extends JpaRepository<Device, Long> {
    Optional<Device> findByCode(String code);
}
