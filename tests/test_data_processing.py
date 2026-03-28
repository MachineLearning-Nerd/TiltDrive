# tests/test_data_processing.py
import pytest
from data_processing import low_pass_filter, apply_dead_zone, normalize_axis, process_steering


class TestLowPassFilter:
    def test_first_value_passes_through(self):
        assert low_pass_filter(current=10.0, previous=None, alpha=0.3) == 10.0

    def test_smooths_sudden_change(self):
        result = low_pass_filter(current=10.0, previous=0.0, alpha=0.3)
        assert result == pytest.approx(3.0)

    def test_alpha_1_means_no_smoothing(self):
        result = low_pass_filter(current=10.0, previous=5.0, alpha=1.0)
        assert result == pytest.approx(10.0)

    def test_alpha_0_means_full_smoothing(self):
        result = low_pass_filter(current=10.0, previous=5.0, alpha=0.0)
        assert result == pytest.approx(5.0)


class TestDeadZone:
    def test_value_inside_dead_zone_returns_zero(self):
        assert apply_dead_zone(0.02, threshold=0.05) == 0.0

    def test_negative_inside_dead_zone_returns_zero(self):
        assert apply_dead_zone(-0.03, threshold=0.05) == 0.0

    def test_value_outside_dead_zone_passes_through(self):
        assert apply_dead_zone(0.5, threshold=0.05) == pytest.approx(0.5)

    def test_value_at_threshold_returns_zero(self):
        assert apply_dead_zone(0.05, threshold=0.05) == 0.0


class TestNormalizeAxis:
    def test_zero_returns_zero(self):
        assert normalize_axis(0.0, max_angle=45.0) == 0.0

    def test_max_angle_returns_one(self):
        assert normalize_axis(45.0, max_angle=45.0) == 1.0

    def test_negative_max_returns_negative_one(self):
        assert normalize_axis(-45.0, max_angle=45.0) == -1.0

    def test_clamps_beyond_max(self):
        assert normalize_axis(90.0, max_angle=45.0) == 1.0

    def test_clamps_beyond_negative_max(self):
        assert normalize_axis(-90.0, max_angle=45.0) == -1.0

    def test_half_angle_returns_half(self):
        assert normalize_axis(22.5, max_angle=45.0) == pytest.approx(0.5)


class TestProcessSteering:
    def test_full_pipeline_with_calibration(self):
        result = process_steering(
            raw_gamma=25.0,
            calibration_offset=5.0,
            previous_filtered=None,
            alpha=1.0,
            dead_zone=0.05,
            max_angle=45.0,
            sensitivity=1.0,
        )
        assert result["axis_value"] == pytest.approx(20.0 / 45.0, abs=0.01)
        assert result["filtered_angle"] == pytest.approx(20.0)

    def test_within_dead_zone_returns_zero(self):
        result = process_steering(
            raw_gamma=5.1,
            calibration_offset=5.0,
            previous_filtered=None,
            alpha=1.0,
            dead_zone=0.05,
            max_angle=45.0,
            sensitivity=1.0,
        )
        assert result["axis_value"] == 0.0

    def test_sensitivity_scales_output(self):
        result = process_steering(
            raw_gamma=25.0,
            calibration_offset=0.0,
            previous_filtered=None,
            alpha=1.0,
            dead_zone=0.0,
            max_angle=45.0,
            sensitivity=0.5,
        )
        assert result["axis_value"] == pytest.approx(25.0 / 45.0 * 0.5, abs=0.01)
