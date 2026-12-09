package tz.training.telemetry.sim;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** ADMIN only: start/stop the simulator to demonstrate STALE_DATA. */
@RestController
@RequestMapping("/api/sim")
public class SimController {

    private final DataSimulator sim;

    public SimController(DataSimulator sim) {
        this.sim = sim;
    }

    @PostMapping("/start")
    public Map<String, Object> start() {
        sim.start();
        return Map.of("running", true);
    }

    @PostMapping("/stop")
    public Map<String, Object> stop() {
        sim.stop();
        return Map.of("running", false);
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("running", sim.isRunning());
    }
}
