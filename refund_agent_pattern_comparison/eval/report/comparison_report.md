# 評価結果: anti-pattern vs good-pattern

> ⚠️ このレポートは `ReferenceModelClient`（実LLMを呼ばない決定的な参照実装）によるデモ実行結果です。本番の Bedrock/Claude での評価には `BedrockAgentCoreModelClient` に差し替えてください。詳細は README を参照。

## 精度サマリー

| パターン | 全体正答率 | boundary | id_pattern | no_tool_needed | paraphrase |
|---|---|---|---|---|---|
| anti-pattern | 58.3% (7/12) | 33% | 100% | 100% | 25% |
| good-pattern | 100.0% (12/12) | 100% | 100% | 100% | 100% |

## 混同行列

### anti-pattern

| 期待\実際 | NONE | check_order_status | check_refund_eligibility |
|---|---|---|---|
| NONE | 3 | 0 | 0 |
| check_order_status | 2 | 0 | 0 |
| check_refund_eligibility | 3 | 0 | 4 |

### good-pattern

| 期待\実際 | NONE | check_order_status | check_refund_eligibility |
|---|---|---|---|
| NONE | 3 | 0 | 0 |
| check_order_status | 0 | 2 | 0 |
| check_refund_eligibility | 0 | 0 | 7 |

## レイテンシ・トークン使用量

| パターン | 平均レイテンシ(ms, デモ実行) | 平均入力トークン(概算) | 平均出力トークン(概算) | プロンプト全体の概算トークン数 |
|---|---|---|---|---|
| anti-pattern | 1.7 | 479 | 20 | 479 |
| good-pattern | 0.3 | 282 | 20 | 310 |

## 誤答の詳細（anti-pattern）

| id | category | input | expected | actual |
|---|---|---|---|---|
| paraphrase_01 | paraphrase | この商品、お金を返してもらえますか？注文はORD-12345678です | check_refund_eligibility | NONE |
| paraphrase_02 | paraphrase | ORD-11223344を解約したいんですが | check_refund_eligibility | NONE |
| paraphrase_03 | paraphrase | キャンセルしたいです。注文番号はORD-55667788です | check_refund_eligibility | NONE |
| boundary_01 | boundary | ORD-33445566の商品がまだ届かないんですけど | check_order_status | NONE |
| boundary_02 | boundary | ORD-33445566はいつ発送されますか? | check_order_status | NONE |

## 誤答の詳細（good-pattern）

（誤答なし）
