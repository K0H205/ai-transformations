"""
LLM出力の型・ロジック制約カタログ
==================================

Strands Agents SDK の `structured_output_model` に渡す Pydantic モデル群です。
各モデルが「数字のみ」「桁数固定」「タプル」「範囲」「列挙」といった
異なる種類の出力制約を表しています。
"""

from enum import Enum
from typing import Tuple

from pydantic import BaseModel, Field


class NumericAnswer(BaseModel):
    """数字のみを強制する最小例（文章での説明文などを混在させない）。"""

    value: int = Field(description="質問への回答となる整数値")


class FixedDigitCode(BaseModel):
    """桁数を固定した数字文字列（例: 6桁の確認コード）を強制する例。"""

    code: str = Field(
        pattern=r"^\d{6}$",
        description="ちょうど6桁の数字からなる確認コード",
    )


class Coordinate(BaseModel):
    """固定長のタプルで構造を強制する例（緯度・経度など）。"""

    point: Tuple[float, float] = Field(
        description="(緯度, 経度) の順に並んだ2要素のタプル"
    )


class RatingScore(BaseModel):
    """数値の範囲というロジック制約を課す例。"""

    score: int = Field(
        ge=1,
        le=5,
        description="1以上5以下の整数による評価スコア",
    )


class Sentiment(str, Enum):
    """許可される選択肢を列挙で縛るための Enum。"""

    POSITIVE = "positive"
    NEGATIVE = "negative"
    NEUTRAL = "neutral"


class SentimentClassification(BaseModel):
    """列挙値（あらかじめ定義した選択肢）のみを許可する例。"""

    sentiment: Sentiment = Field(description="テキストの感情分類")
