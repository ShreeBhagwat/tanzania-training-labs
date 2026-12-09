package tz.training.telemetry.ingest;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Pure unit tests - no Spring, run in milliseconds. */
class ScalingTest {

    @Test
    void s7RawCountsToPercent() {
        assertThat(Scaling.linear(13824, 0, 27648, 0, 100)).isCloseTo(50.0, within(1e-9));
        assertThat(Scaling.linear(27648, 0, 27648, 0, 100)).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void fourTo20mAToBar() {
        assertThat(Scaling.linear(12, 4, 20, 0, 10)).isCloseTo(5.0, within(1e-9));
        assertThat(Scaling.linear(4, 4, 20, 0, 10)).isCloseTo(0.0, within(1e-9));
    }

    @Test
    void overRangeIsNotClamped() {
        assertThat(Scaling.linear(22, 4, 20, 0, 10)).isCloseTo(11.25, within(1e-9));
    }

    @Test
    void zeroRawSpanIsRejected() {
        assertThatThrownBy(() -> Scaling.linear(1, 5, 5, 0, 10)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deadband() {
        assertThat(Scaling.passesDeadband(null, 1.0, 0.5)).as("first value always stored").isTrue();
        assertThat(Scaling.passesDeadband(50.0, 50.3, 0.5)).isFalse();
        assertThat(Scaling.passesDeadband(50.0, 49.6, 0.5)).isFalse();
        assertThat(Scaling.passesDeadband(50.0, 50.5, 0.5)).isTrue();
        assertThat(Scaling.passesDeadband(50.0, 50.0, 0.0)).as("deadband 0 stores everything").isTrue();
    }
}
