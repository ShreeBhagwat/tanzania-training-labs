package tz.training.telemetry.alarm;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tz.training.telemetry.IntegrationTestBase;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.AlarmPriority;
import tz.training.telemetry.domain.AlarmState;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.repo.AlarmRepository;
import tz.training.telemetry.repo.DeviceRepository;
import tz.training.telemetry.repo.TagRepository;
import tz.training.telemetry.sim.DataSeeder;
import tz.training.telemetry.web.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** On-delay / off-delay and the ack lifecycle, driven by a fake clock (no Thread.sleep!). */
class AlarmEngineTest extends IntegrationTestBase {

    @Autowired AlarmEngine engine;
    @Autowired AlarmService alarmService;
    @Autowired AlarmRepository alarms;
    @Autowired TagRepository tags;
    @Autowired DeviceRepository devices;

    Tag coil;

    @BeforeEach
    void newCoil() {
        Long deviceId = devices.findByCode(DataSeeder.DEVICE_CODE).orElseThrow().getId();
        String code = "TEST_HH_" + UUID.randomUUID().toString().substring(0, 8);
        coil = tags.save(new Tag(deviceId, code, "bool", 0, 1, 0, 1, 0)
                .asAlarmCoil(code, AlarmPriority.HIGH, "test high-high", 5, 10));
    }

    private List<Alarm> alarmsOfCoil() {
        return alarms.findByTagIdOrderByRaisedAtDesc(coil.getId());
    }

    @Test
    void onDelay_alarmRaisedOnlyAfterCoilStaysTrueFor5s() {
        engine.onCoilSample(coil, true);
        engine.evaluate();
        assertThat(alarmsOfCoil()).isEmpty();

        clock.advanceSeconds(4);
        engine.onCoilSample(coil, true); // still true, timer must NOT restart
        engine.evaluate();
        assertThat(alarmsOfCoil()).as("4 s < on-delay").isEmpty();

        clock.advanceSeconds(1);
        engine.evaluate();
        assertThat(alarmsOfCoil()).hasSize(1);
        assertThat(alarmsOfCoil().get(0).getState()).isEqualTo(AlarmState.ACTIVE_UNACKED);
        assertThat(alarmsOfCoil().get(0).getPriority()).isEqualTo(AlarmPriority.HIGH);
    }

    @Test
    void onDelay_chatteringCoilNeverRaises() {
        for (int i = 0; i < 10; i++) { // true 3 s, false 1 s, true 3 s ...
            engine.onCoilSample(coil, true);
            clock.advanceSeconds(3);
            engine.evaluate();
            engine.onCoilSample(coil, false);
            clock.advanceSeconds(1);
            engine.evaluate();
        }
        assertThat(alarmsOfCoil()).isEmpty();
    }

    @Test
    void offDelay_unackedAlarmClearsToClearedUnackedAfter10s_thenAckMakesItCleared() {
        raiseAlarm();

        engine.onCoilSample(coil, false);
        clock.advanceSeconds(9);
        engine.evaluate();
        assertThat(alarmsOfCoil().get(0).getState()).as("9 s < off-delay").isEqualTo(AlarmState.ACTIVE_UNACKED);

        clock.advanceSeconds(1);
        engine.evaluate();
        Alarm a = alarmsOfCoil().get(0);
        assertThat(a.getState()).isEqualTo(AlarmState.CLEARED_UNACKED);
        assertThat(a.getClearedAt()).isNotNull();

        Alarm acked = alarmService.ack(a.getId(), "operator", clock.instant());
        assertThat(acked.getState()).isEqualTo(AlarmState.CLEARED);
        assertThat(acked.getAckedBy()).isEqualTo("operator");
    }

    @Test
    void offDelay_briefDropDoesNotClear() {
        raiseAlarm();
        engine.onCoilSample(coil, false);
        clock.advanceSeconds(6);
        engine.evaluate();
        engine.onCoilSample(coil, true); // back before the off-delay expired
        clock.advanceSeconds(20);
        engine.evaluate();
        assertThat(alarmsOfCoil()).hasSize(1);
        assertThat(alarmsOfCoil().get(0).getState()).isEqualTo(AlarmState.ACTIVE_UNACKED);
    }

    @Test
    void lifecycle_ackWhileActive_thenClearGoesStraightToCleared() {
        Alarm a = raiseAlarm();
        Alarm acked = alarmService.ack(a.getId(), "operator", clock.instant());
        assertThat(acked.getState()).isEqualTo(AlarmState.ACTIVE_ACKED);
        assertThat(acked.getAckedAt()).isNotNull();

        engine.onCoilSample(coil, false);
        clock.advanceSeconds(10);
        engine.evaluate();
        assertThat(alarmsOfCoil().get(0).getState()).isEqualTo(AlarmState.CLEARED);

        assertThatThrownBy(() -> alarmService.ack(a.getId(), "operator", clock.instant()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("cannot be acknowledged");
    }

    @Test
    void lifecycle_conditionReturnsBeforeAck_reactivatesSameAlarm() {
        raiseAlarm();
        engine.onCoilSample(coil, false);
        clock.advanceSeconds(10);
        engine.evaluate();
        assertThat(alarmsOfCoil().get(0).getState()).isEqualTo(AlarmState.CLEARED_UNACKED);

        engine.onCoilSample(coil, true);
        clock.advanceSeconds(5);
        engine.evaluate();
        assertThat(alarmsOfCoil()).as("no duplicate row").hasSize(1);
        assertThat(alarmsOfCoil().get(0).getState()).isEqualTo(AlarmState.ACTIVE_UNACKED);
    }

    private Alarm raiseAlarm() {
        engine.onCoilSample(coil, true);
        clock.advanceSeconds(5);
        engine.evaluate();
        assertThat(alarmsOfCoil()).hasSize(1);
        return alarmsOfCoil().get(0);
    }
}
