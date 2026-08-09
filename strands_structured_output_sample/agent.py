"""
Strands Agents 構造化出力サンプル
==================================

LLM の出力を Pydantic モデルの型・ロジックで縛る例です。
`structured_output_model` に Pydantic の `BaseModel` を渡すと、
Strands がそれを LLM 向けのツール仕様（JSON Schema）に変換し、
LLM にそのスキーマに沿ったツール呼び出しを行わせます。
戻り値は Pydantic でバリデーション済みの `result.structured_output` として取得できます。

セットアップ:
    pip install -r requirements.txt

    # Anthropic API キーを環境変数にセット
    export ANTHROPIC_API_KEY="your-api-key"

実行:
    python agent.py

Strands Agents について:
    https://github.com/strands-agents/sdk-python
"""

import os

from strands import Agent
from strands.models.anthropic import AnthropicModel
from strands.types.exceptions import StructuredOutputException

from models import (
    Coordinate,
    FixedDigitCode,
    NumericAnswer,
    RatingScore,
    SentimentClassification,
)

# ---------------------------------------------------------------------------
# モデル設定
# ---------------------------------------------------------------------------
# AnthropicModel を使う場合は ANTHROPIC_API_KEY 環境変数が必要です。
# AWS Bedrock を使う場合は BedrockModel に切り替えてください:
#   from strands.models import BedrockModel
#   model = BedrockModel(model_id="anthropic.claude-3-5-sonnet-20241022-v2:0")
# ---------------------------------------------------------------------------

model = AnthropicModel(
    client_args={"api_key": os.environ.get("ANTHROPIC_API_KEY")},
    model_id="claude-sonnet-4-6",
    max_tokens=4096,
)

agent = Agent(
    model=model,
    system_prompt=(
        "あなたは指定されたスキーマに厳密に従って回答するアシスタントです。"
    ),
)


# ---------------------------------------------------------------------------
# 制約パターンごとのデモ関数
# ---------------------------------------------------------------------------


def _run(label: str, prompt: str, output_model) -> None:
    """1つの制約パターンを実行し、結果またはバリデーションエラーを表示する。"""
    print(f"\n[{label}]")
    print(f"プロンプト: {prompt}")
    try:
        result = agent(prompt, structured_output_model=output_model)
        print(f"構造化出力: {result.structured_output!r}")
    except StructuredOutputException as e:
        # LLM の応答がスキーマ（型・パターン・範囲・列挙など）を満たせなかった場合に送出される。
        print(f"制約違反によりエラー: {e}")


def run_numeric_demo() -> None:
    """数字のみを強制する例。"""
    _run(
        "数字のみ",
        "地球から月までの平均距離はおよそ何キロメートルですか？整数で答えてください。",
        NumericAnswer,
    )


def run_fixed_digit_demo() -> None:
    """桁数を固定した数字文字列を強制する例。"""
    _run(
        "6桁固定の数字コード",
        "6桁の確認コードを1つ発行してください。",
        FixedDigitCode,
    )


def run_coordinate_demo() -> None:
    """タプルによる構造を強制する例。"""
    _run(
        "タプル（緯度・経度）",
        "東京タワーの緯度と経度を教えてください。",
        Coordinate,
    )


def run_rating_demo() -> None:
    """数値範囲というロジック制約を課す例。"""
    _run(
        "1〜5の範囲制約",
        "次のレビュー文を1〜5点で評価してください: "
        "「対応は丁寧でしたが、配送がとても遅かったです」",
        RatingScore,
    )


def run_sentiment_demo() -> None:
    """列挙値のみを許可する例。"""
    _run(
        "列挙（Enum）による選択肢制約",
        "次の文章の感情を分類してください: 「今日は最高の一日だった！」",
        SentimentClassification,
    )


def run_demo() -> None:
    """すべての制約パターンを順番に実行する。"""
    print("=" * 60)
    print("Strands Agents 構造化出力サンプル")
    print("=" * 60)

    run_numeric_demo()
    run_fixed_digit_demo()
    run_coordinate_demo()
    run_rating_demo()
    run_sentiment_demo()


# ---------------------------------------------------------------------------
# エントリーポイント
# ---------------------------------------------------------------------------

if __name__ == "__main__":
    run_demo()
