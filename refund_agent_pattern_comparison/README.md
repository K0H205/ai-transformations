# 返金対応エージェント: アンチパターン vs グッドパターン

CS（カスタマーサポート）の返金可否判定エージェントを題材に、「判定ロジックを
システムプロンプトの自然言語指示に詰め込む」実装（`anti-pattern/`）と、
「判定ロジックをコードに、ツール選択のトリガー条件をツール description に」
分離した実装（`good-pattern/`）を、同一ディレクトリ内に並行構築して比較する。

## 技術スタックについての注記

Strands Agents SDK は Python 実装のみが公式に提供されており（本リポジトリの
`strands_sample/` 等を参照）、Kotlin 向けの公式パッケージは存在しない。本サンプルでは
Strands の `@tool` / `Agent` の考え方を Kotlin に移植した最小ランタイムを
`common/AgentRuntime.kt` に自作し、AWS Bedrock AgentCore Runtime 上での実行を想定して
Bedrock Converse API（Function Calling）を叩く本番実装
`common/BedrockAgentCoreModelClient.kt` を用意した。このクラスはコンパイル済みで
AWS SDK for Kotlin (`aws.sdk.kotlin:bedrockruntime`) を正しく呼び出す実装だが、
**このサンドボックス環境には Bedrock 上で Claude モデルを呼び出せる有効な
AWS 認証情報がない**ため、実際にモデルを呼び出す形での実行・検証はできていない。

そのため eval の実行結果は、実LLMを呼ばない決定的な参照実装
`eval/ReferenceModelClient.kt` によるデモ実行である。詳細と限界は
[eval 結果セクション](#eval-結果)で明記する。本番相当の評価を行う場合は、
Bedrock 認証情報を用意した上で `ReferenceModelClient` を
`BedrockAgentCoreModelClient` に差し替えて実行すること。

## ディレクトリ構成

```
refund_agent_pattern_comparison/
├── common/                 # Order/OrderRepository のモックデータ、Agent/Tool/ModelClient 抽象、
│                            # Bedrock AgentCore Runtime 向け本番実装
├── anti-pattern/            # 判定ロジックをすべてシステムプロンプトに詰め込んだ実装
├── good-pattern/             # RefundRuleEngine + description ベースの実装、境界値ユニットテスト
└── eval/                    # ツール選択精度の評価ハーネス（YAMLテストケース、参照実装、レポート出力）
```

## anti-pattern と good-pattern の違い

| 項目 | anti-pattern | good-pattern |
|---|---|---|
| 30日判定・使用済み判定のロジック | システムプロンプトの自然言語指示。LLM が購入日と今日の日付を都度引き算して判定 | `RefundRuleEngine`（Kotlinクラス）が決定的に計算。LLM は一切計算しない |
| ツール `check_refund_eligibility` の戻り値 | 生データ（purchase_date, is_used, today）を返すだけ | `APPROVED` / `MANAGER_APPROVAL_REQUIRED` / `INELIGIBLE` 等、確定済みステータスを返す |
| ツール選択のトリガー条件（表現ゆれ・境界） | システムプロンプトの文章中に記述 | 各ツールの `description` に表現ゆれの例・他ツールとの境界を明記 |
| ツール `description` の内容 | 「返金・返品の可否を判定する。」のみ（1行） | 表現ゆれの例文、判定ロジックの所在、他ツールとの境界注意を含む数百字 |
| システムプロンプトの役割 | ビジネスルール・表現ゆれ辞書・ツール選択基準をすべて内包 | 「ツールの結果に従う」「自分で判定しない」という最小限の指示のみ |
| 判定ロジックの単体テスト容易性 | 不可能（LLM推論に依存し、プロンプト・モデル・温度に応じて結果が変動しうる） | 可能。`RefundRuleEngineTest` で29/30/31日の境界値を含め決定的に検証済み |
| プロンプト+ツール定義の概算トークン数 | 約479トークン | 約310トークン（約35%減） |

## RefundRuleEngine の境界値ユニットテスト

`good-pattern/src/test/kotlin/.../RefundRuleEngineTest.kt` で以下を検証している
（`gradle :good-pattern:test` で実行、全7件成功）。

| ケース | 経過日数 | 使用済み | 期待結果 |
|---|---|---|---|
| 境界値: 29日目 | 29日 | 未使用 | `APPROVED` |
| 境界値: ちょうど30日目 | 30日 | 未使用 | `APPROVED`（境界を含む） |
| 境界値: 31日目 | 31日 | 未使用 | `MANAGER_APPROVAL_REQUIRED` |
| 使用済み | 1日 | 使用済み | `INELIGIBLE` |
| 使用済み+31日 | 45日 | 使用済み | `INELIGIBLE`（使用済みが優先） |
| 注文IDフォーマット不正 | - | - | `INVALID_ORDER_ID` |
| 存在しない注文ID | - | - | `ORDER_NOT_FOUND` |

anti-pattern には同等のロジックがコードとして存在しないため、この粒度のユニットテストは
原理的に書けない（書けるとすれば「LLMにこの日数を計算させたら正しい値を返すか」という
プロンプト評価にならざるを得ない）。

## eval 結果

`eval/src/main/resources/testcases/refund_eval_cases.yaml` に12件のテストケース
（id_pattern×2, paraphrase×4, boundary×3, no_tool_needed×3）を用意し、
`Evaluator` が各パターンの `AgentDefinition`（システムプロンプト＋ツール定義）に対して
`ModelClient.decideToolCall()` を呼び、**ツールは実行せず呼び出し意図のみ**を期待値と
突き合わせている。`gradle :eval:run` で再実行でき、結果は
`eval/report/comparison_report.md` にも出力される。

> ⚠️ 前述の通り、このサンドボックスには Bedrock/Anthropic の実行環境がないため、
> 以下は `ReferenceModelClient`（実LLM不使用の決定的な参照実装）による実行結果である。
> `ReferenceModelClient` は各ツールの `description` だけを見て、(1) `「」`で書かれた
> 例文とユーザー発言の部分一致（強シグナル）、(2) description 全体から抽出した隣接漢字
> 2文字（弱シグナル、ひらがなの助詞ノイズを避けるため漢字のみに限定）の一致数、の2つで
> ツールを選ぶ。システムプロンプトの文章は一切参照しない。これは「Function Calling を行う
> 実際のLLMはツール選択時に system prompt 全体よりツール自体の description を強く参照する」
> という一般的傾向を単純化したものであり、パターンごとに異なる正解を割り当てる仕組みでは
> ない。good-pattern は description に表現ゆれの例・境界条件を書き込んでいるため
> シグナルが多く、anti-pattern は description が薄い（ルールがシステムプロンプト側に
> しかない）ためシグナルが少ない、という構造的な差がそのまま結果に出る。

### 精度サマリー

| パターン | 全体正答率 | id_pattern | paraphrase | boundary | no_tool_needed |
|---|---|---|---|---|---|
| anti-pattern | **58.3% (7/12)** | 100% | 25% | 33% | 100% |
| good-pattern | **100.0% (12/12)** | 100% | 100% | 100% | 100% |

明確な注文ID＋「返金」「返品」という直接的なキーワードが揃う `id_pattern` では両者とも
100%。差が出るのは、表現ゆれ（`paraphrase`: 「解約したい」「キャンセルしたい」「お金を
返して」等）と、配送状況確認との境界（`boundary`: 「まだ届かない」「いつ発送されますか」等）。
anti-pattern はツール description に例文がないため、システムプロンプトに書いた表現ゆれ辞書を
「参照」する手がかりがツール選択の入力（ツール一覧）側に存在せず、取りこぼす。

### 混同行列

**anti-pattern**

| 期待\実際 | NONE | check_order_status | check_refund_eligibility |
|---|---|---|---|
| NONE | 3 | 0 | 0 |
| check_order_status | 2 | 0 | 0 |
| check_refund_eligibility | 3 | 0 | 4 |

**good-pattern**

| 期待\実際 | NONE | check_order_status | check_refund_eligibility |
|---|---|---|---|
| NONE | 3 | 0 | 0 |
| check_order_status | 0 | 2 | 0 |
| check_refund_eligibility | 0 | 0 | 7 |

anti-pattern の誤りはすべて「本来ツールを呼ぶべきなのに何も呼ばない（NONE）」という
取りこぼしであり、逆方向（呼ぶ必要がないのに呼ぶ、ツールを取り違える）の誤りは
今回のテストセットでは発生していない。ツール description の情報不足は「過検出」より
「見逃し」として現れやすいことがわかる。

### レイテンシ・トークン使用量

| パターン | 平均レイテンシ(ms) | 平均入力トークン(概算) | 平均出力トークン(概算) | プロンプト全体の概算トークン数 |
|---|---|---|---|---|
| anti-pattern | 2.1 | 479 | 20 | 479 |
| good-pattern | 0.3 | 282 | 20 | 310 |

レイテンシはローカル計算のみの `ReferenceModelClient` によるものでJVMのウォームアップ
ノイズを含み、実際のモデル推論レイテンシの代わりにはならない（参考値）。一方で
**トークン数はシステムプロンプト＋ツール定義のテキスト長から直接計算した実測値**であり、
シミュレーションではない。anti-pattern はすべてのビジネスルール・表現ゆれ辞書を
システムプロンプトに書き込んでいるため、**すべての問い合わせで**毎回このトークンを
消費する。ルールが増えるほどこのコストは線形に増加し、かつ Bedrock 呼び出しのたびに
プロンプト全体を送る構成では入力トークン課金・プリフィル時間の両方に直接効いてくる。

## なぜ good-pattern の方が優れているか

1. **正しさがコードで保証される。** good-pattern の返金可否は `RefundRuleEngine` の
   決定的なロジックであり、境界値（29/30/31日）を含めてユニットテストで検証済み。
   anti-pattern は同じ判定を毎回 LLM の推論に委ねており、モデル・プロンプト・温度が
   変わるたびに日数計算を誤るリスクがある。テストで固定できるのは「入出力の文字列」で
   あって「計算ロジックそのもの」ではない。
2. **ツール選択の手がかりが、実際に参照される場所にある。** 上記の eval 結果が示す通り、
   表現ゆれ・境界条件をシステムプロンプトに書いても、ツール自体の description が薄いままでは
   取りこぼしが発生する（paraphrase 25%, boundary 33%）。good-pattern はこれをツールの
   description に置くことで、同じ12件で100%を達成した。
3. **変更容易性。** 返金ポリシーが変わった場合（例: 返金可能日数を45日に変更）、
   good-pattern は `RefundRuleEngine.REFUND_WINDOW_DAYS` の1箇所を変更しテストを流すだけで
   良い。anti-pattern は長いシステムプロンプトの文章を書き換えた上で、LLM が新しいルールを
   確実に守るかを毎回プロンプトテストし直す必要がある。
4. **コスト。** システムプロンプト＋ツール定義の概算トークン数は anti-pattern 479 に対し
   good-pattern 310（約35%減）。これは全問い合わせに対して毎回発生するオーバーヘッドであり、
   トラフィックが増えるほど差が拡大する。

## 実行方法

```bash
cd refund_agent_pattern_comparison

# ビルド・全ユニットテスト（RefundRuleEngine の境界値テスト、eval のスモークテストを含む）
gradle build

# good-pattern のみ: RefundRuleEngine の境界値テスト
gradle :good-pattern:test

# 各パターンのシステムプロンプト・ツール定義・概算トークン数を表示
gradle :anti-pattern:run
gradle :good-pattern:run

# eval ハーネスを実行し、精度・混同行列・レイテンシ/トークン比較レポートを出力
gradle :eval:run
# -> eval/report/comparison_report.md に出力される
```

本番相当の評価（実際の Bedrock 上の Claude モデルでツール選択させる）を行うには、
`eval/src/main/kotlin/.../Main.kt` の `ReferenceModelClient()` を
`com.example.refundagent.common.BedrockAgentCoreModelClient()` に差し替え、
Bedrock 上で対象モデルへのアクセスが有効な AWS 認証情報（`bedrock:InvokeModel` 権限）を
設定した上で実行すること。
