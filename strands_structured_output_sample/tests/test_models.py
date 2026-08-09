"""Pydantic モデルの制約バリデーションのユニットテスト（Anthropic API 呼び出しなし）。"""

import pytest
from pydantic import ValidationError

from models import (
    Coordinate,
    FixedDigitCode,
    NumericAnswer,
    RatingScore,
    Sentiment,
    SentimentClassification,
)


# ---------------------------------------------------------------------------
# NumericAnswer
# ---------------------------------------------------------------------------


class TestNumericAnswer:
    def test_accepts_integer(self):
        answer = NumericAnswer(value=42)
        assert answer.value == 42

    def test_rejects_non_numeric_string(self):
        with pytest.raises(ValidationError):
            NumericAnswer(value="forty-two")


# ---------------------------------------------------------------------------
# FixedDigitCode
# ---------------------------------------------------------------------------


class TestFixedDigitCode:
    def test_accepts_six_digit_code(self):
        code = FixedDigitCode(code="123456")
        assert code.code == "123456"

    def test_rejects_too_few_digits(self):
        with pytest.raises(ValidationError):
            FixedDigitCode(code="12345")

    def test_rejects_too_many_digits(self):
        with pytest.raises(ValidationError):
            FixedDigitCode(code="1234567")

    def test_rejects_non_digit_characters(self):
        with pytest.raises(ValidationError):
            FixedDigitCode(code="12a456")


# ---------------------------------------------------------------------------
# Coordinate
# ---------------------------------------------------------------------------


class TestCoordinate:
    def test_accepts_two_element_tuple(self):
        coord = Coordinate(point=(35.6586, 139.7454))
        assert coord.point == (35.6586, 139.7454)

    def test_coerces_list_to_tuple(self):
        coord = Coordinate(point=[35.6586, 139.7454])
        assert coord.point == (35.6586, 139.7454)

    def test_rejects_wrong_length(self):
        with pytest.raises(ValidationError):
            Coordinate(point=(35.6586, 139.7454, 0.0))


# ---------------------------------------------------------------------------
# RatingScore
# ---------------------------------------------------------------------------


class TestRatingScore:
    def test_accepts_value_within_range(self):
        rating = RatingScore(score=3)
        assert rating.score == 3

    def test_rejects_value_below_minimum(self):
        with pytest.raises(ValidationError):
            RatingScore(score=0)

    def test_rejects_value_above_maximum(self):
        with pytest.raises(ValidationError):
            RatingScore(score=6)


# ---------------------------------------------------------------------------
# SentimentClassification
# ---------------------------------------------------------------------------


class TestSentimentClassification:
    def test_accepts_allowed_value(self):
        result = SentimentClassification(sentiment=Sentiment.POSITIVE)
        assert result.sentiment == Sentiment.POSITIVE

    def test_accepts_raw_string_matching_enum(self):
        result = SentimentClassification(sentiment="negative")
        assert result.sentiment == Sentiment.NEGATIVE

    def test_rejects_value_outside_enum(self):
        with pytest.raises(ValidationError):
            SentimentClassification(sentiment="ecstatic")
