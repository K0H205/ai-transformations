# Strands 構造化出力サンプル（LLM出力の型・ロジック制約）

「LLM アプリケーションが返す情報を型やロジックで縛ることは可能か？（数字のみ、桁数固定、タプルなど）」
という問いに対する実装例です。

**結論: 可能です。** [Strands Agents SDK](https://github.com/strands-agents) は
`Agent` 呼び出し時に Pydantic の `BaseModel` を `structured_output_model` として渡すと、
それを LLM 向けのツール仕様（JSON Schema）に変換し、LLM にそのスキーマに沿ったツール呼び出しを
行わせます。返ってきた値は Pydantic でバリデーションされ、`result.structured_output` として
型安全に取得できます。バリデーションに失敗すると `StructuredOutputException` が送出されるため、
「スキーマに合わない出力はそもそもエラーとして弾く」という形で制約を強制できます。

## 制約パターンと対応する Pydantic 定義

| やりたいこと | 実装方法 | `models.py` での例 |
| --- | --- | --- |
| 数字のみ | フィールドの型を `int` / `float` にする | `NumericAnswer.value: int` |
| 桁数を固定した数字文字列 | `Field(pattern=r"^\d{6}$")` で正規表現制約 | `FixedDigitCode.code` |
| タプル（固定長の構造） | `Tuple[float, float]` などの型注釈 | `Coordinate.point` |
| 数値の範囲（ロジック制約） | `Field(ge=..., le=...)` | `RatingScore.score` |
| あらかじめ決めた選択肢のみ | `Enum` を継承したフィールド型 | `SentimentClassification.sentiment` |

## 内部動作の概要

```
Pydantic BaseModel
      │  (convert_pydantic_to_tool_spec 相当の変換)
      ▼
ツール仕様（JSON Schema）
      │  agent(prompt, structured_output_model=Model)
      ▼
LLM がスキーマに沿ったツール呼び出しとして応答
      │  Pydantic でバリデーション
      ▼
result.structured_output（型安全なオブジェクト）
      │  バリデーション失敗時
      ▼
StructuredOutputException
```

これは「生成後の出力をバリデーションして縛る」方式であり、生成過程そのものを文法的に制約する
constrained decoding とは異なります。100% の保証ではないため、実運用では
`StructuredOutputException` 発生時のリトライ処理なども検討してください。

## ファイル構成

```
strands_structured_output_sample/
├── agent.py         # Agent 定義・制約パターンごとのデモ関数
├── models.py         # 制約パターンのカタログ（Pydantic モデル）
├── requirements.txt  # 依存パッケージ
├── tests/
│   └── test_models.py  # モデルのバリデーション単体テスト（API 呼び出しなし）
└── README.md          # 本ファイル
```

## セットアップと実行

```bash
pip install -r requirements.txt
export ANTHROPIC_API_KEY="your-api-key"

python agent.py
```

## テスト

Anthropic API を呼び出さずに、各モデルの制約（型・パターン・範囲・列挙）が
期待どおりに機能するかを検証できます。

```bash
python -m pytest tests/ -v
```
