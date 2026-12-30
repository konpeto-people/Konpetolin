# kb-present-bridge-parity — wasm-dom `feature/present-bridge-apis` は konpetolin-dom に吸収済み（P8-②・2026-12-29）

wasm-dom のブランチ `feature/present-bridge-apis`（プレゼン橋・ローカルリリース 0.3.0）の
追加/変更ファイルは、**konpetolin-dom（package `app.konpetolin.*`）とコメント/package 名を
除きバイト一致**。移植作業ゼロの確認を、再突合できる方法つきで記録する。

## 突合結果（機械・2026-12-29）

`git diff --name-only main feature/present-bridge-apis` の `.kt` 全 9 ファイルを、package 名置換 +
コメント/空行除去の正規化で比較（差分 0 行 = SAME）:

| wasm-dom ファイル | konpetolin-dom 対応 | 実効行 | 判定 |
|---|---|---|---|
| js/ClipboardGlue.kt | `app.konpetolin.js.ClipboardGlue` | 101 | SAME |
| js/FetchGlue.kt | `app.konpetolin.js.FetchGlue` | 101 | SAME |
| js/JsValueGlue.kt | `app.konpetolin.js.JsValueGlue` | 73 | SAME |
| js/LocalStorageGlue.kt | `app.konpetolin.js.LocalStorageGlue` | 17 | SAME |
| js/MediaGlue.kt | `app.konpetolin.js.MediaGlue` | 60 | SAME |
| js/MediaQueryGlue.kt | `app.konpetolin.js.MediaQueryGlue` | 28 | SAME |
| js/RtcGlue.kt | `app.konpetolin.js.RtcGlue` | 166 | SAME |
| js/SpeechGlue.kt | `app.konpetolin.js.SpeechGlue` | 96 | SAME |
| js/SseGlue.kt | `app.konpetolin.js.SseGlue` | 41 | SAME |

**宣言: `feature/present-bridge-apis` は吸収済み。** wasm-dom 退役（P6.7）の「最終利用者が
まだブランチを使っている」障害は、konpetools が konpetolin-dom 座標へ切り替えた時点で完全に閉じる
（P8-③ のゲート）。

## 再突合の手順（wasm-dom を触る用事が残っている日のため）

```sh
cd ~/github/wasm-dom && git diff --name-only main feature/present-bridge-apis | grep '\.kt$'
# 各ファイルを `app.konpeto.konpetomoide.webapp` → `app.konpetolin` に置換し、コメント・空行を
# 除いて konpetolin-dom の同名ファイルと比較（コメント差分は無視してよい・実体一致が確認目的）
```

- 橋の**振る舞い**の実測は konpetools 側が担う（M26 P1 でブラウザ実走・F-KJS §5-5 実機 10 項目
  通過済）。wasm-dom 教訓の系譜は同リポジトリ `docs/kb-wasm-bridge.md`（B-n）にあり、
  konpetolin 側の文脈は `doc/kb-embed-mode.md`（内蔵配り方）に接続する
- `konpetolin-dom 0.2.4` に全部入っている（P6 で吸収した際に取り込み済み・バージョン追加不要）
