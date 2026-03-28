"""Signal processing for steering input: filter, dead zone, normalization."""


def low_pass_filter(current: float, previous: float | None, alpha: float) -> float:
    """Exponential moving average filter.

    Args:
        current: Raw sensor value.
        previous: Previous filtered value (None on first call).
        alpha: Smoothing factor 0..1. Higher = less smoothing.
    """
    if previous is None:
        return current
    return alpha * current + (1.0 - alpha) * previous


def apply_dead_zone(value: float, threshold: float) -> float:
    """Zero out values within the dead zone threshold."""
    if abs(value) <= threshold:
        return 0.0
    return value


def normalize_axis(angle: float, max_angle: float) -> float:
    """Map an angle in degrees to the -1.0..+1.0 gamepad axis range."""
    normalized = angle / max_angle
    return max(-1.0, min(1.0, normalized))


def process_steering(
    raw_gamma: float,
    calibration_offset: float,
    previous_filtered: float | None,
    alpha: float = 0.3,
    dead_zone: float = 0.05,
    max_angle: float = 45.0,
    sensitivity: float = 1.0,
) -> dict:
    """Full processing pipeline: calibrate -> filter -> normalize -> dead zone -> scale.

    Returns dict with 'axis_value' (-1..+1) and 'filtered_angle' (degrees).
    """
    calibrated = raw_gamma - calibration_offset
    filtered = low_pass_filter(calibrated, previous_filtered, alpha)
    normalized = normalize_axis(filtered, max_angle)
    after_dead_zone = apply_dead_zone(normalized, dead_zone)
    scaled = max(-1.0, min(1.0, after_dead_zone * sensitivity))

    return {
        "axis_value": scaled,
        "filtered_angle": filtered,
    }
