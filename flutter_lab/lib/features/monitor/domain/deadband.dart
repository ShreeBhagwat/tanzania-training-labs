/// Report-by-exception with a deadband.
///
/// A sensor that jitters 41.02 -> 41.03 -> 41.01 should not wake the radio
/// or rebuild the UI every time. We only publish when the change is at least
/// [deadband], OR when [maxSilence] has passed (an "integrity" update so the
/// receiver can tell "unchanged" apart from "dead").
bool shouldPublish({
  required double? lastPublished,
  required double next,
  required double deadband,
  required Duration sinceLastPublish,
  Duration maxSilence = const Duration(seconds: 10),
}) {
  if (lastPublished == null) return true; // first value always goes out
  if ((next - lastPublished).abs() >= deadband) return true;
  return sinceLastPublish >= maxSilence;
}
