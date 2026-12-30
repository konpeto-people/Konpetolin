# plan-p2-pwa-shell — PWA の殻の抽出と Konpainter 移行（P2）

作成: 2026-12-29。親計画: `doc/plan-konpetolin.md`。進捗: `doc/PROGRESS.md` P2。
重複の根拠: `doc/kb-inventory-3repos.md` D1/D2/D3/D5。

## 1. 目的

両アプリに重複する「Service Worker の殻」を konpetolin の 1 組に集約し、**Konpainter を最初の
移行先**（D-U3）として配線し直す。アプリの build.gradle.kts から SW 焼きコピペを消す。

抽出物:

1. **`pwa/sw/sw.js.template`**（統合 1 本）— cache 接頭辞と skipWaiting を `BUILD` 経由のパラメータに。
2. **`pwa-gradle/`**（別ビルドの convention プラグイン `app.konpetolin.pwa`）—
   `generateServiceWorker`（SHA-256 バージョン焼き + `sw-client.js` の dist への同梱コピー）。
3. **`pwa/shell/sw-client.js`**（ページ側 1 本）— SW 登録 + 更新バー。様式は `--kl-*` 変数 +
   inline style フォールバック（konpetolin CSS を読めばテーマに追随、無ければ自己完結）。

## 2. 統合の判断（実測した 2 本の差の扱い）

| 論点 | KM | KP | 統合 |
|---|---|---|---|
| install 時 skipWaiting | なし（D-144） | あり | `BUILD.skipWaiting` のパラメータ（既定 false） |
| 画面応答の shell 書き戻し | なし | あり（iOS「Cache のみ消去」実事故 2026-12-23） | **KP 版を採用**（上位互換） |
| fetch / precache / activate | 同一 | 同一 | そのまま |
| 更新の伝え方（ページ側） | waiting バ― + `SKIP_WAITING` | controllerchange → dialog・**自動 reload 禁止**（12-28 実バグ修正） | sw-client.js が両経路を吸収（下表） |

sw-client.js の更新フロー（自動 reload はどこにもない・ユーザーのタップのみが reload する）:

- `skipWaiting=false`（KM 型）: `registration.waiting` が生えたらバー表示 → ボタンは
  `SKIP_WAITING` を送り `controllerchange` で **1 回だけ** reload（D-144/D-168 継承）。
- `skipWaiting=true`（KP 型）: `controllerchange`（登録前から controller が在ったときだけ）で
  バー表示 → ボタンは通常 reload。「あとで」でバーを閉じられる（KP 12-28 教訓）。

## 3. 手順

1. konpetolin に上記 3 点を置く。プラグイン設定 `konpetolinPwa { swTemplate / distDir / cachePrefix / skipWaiting / swClient }`。
   焼きは現行ロジックのまま（`// __PRECACHE__` → `const BUILD = { version, cachePrefix, skipWaiting, assets }`・
   12 桁バージョン・`index.html` 存在 check・黙ってバージョンなしを配らない）。
2. ルート spotless の target に `pwa-gradle` を足す。`audit` のロック網に `pwa-gradle/gradle.lockfile` を足す。
3. **Konpainter 移行**: settings に `includeBuild("../konpetolin/pwa-gradle")`、webDom は
   inline の `generateServiceWorker` と `sw/sw.js.template` を削除してプラグイン適用に置換、
   `cachePrefix="konpainter-dom"` / `skipWaiting=true`（現挙動維持）。index.html の inline 登録スクリプトを
   `<script src="./sw-client.js" defer>` 1 行に置換。
4. 検証: konpetolin `build`/`audit` 緑、KP `:webDom:wasmJsBrowserDistribution` で dist に
   `sw.js`（BUILD 焼き込み・`node --check` 通る）と `sw-client.js` が出る。

## 4. 完了条件

- KP の build.gradle.kts から SW 焼きコードとテンプレが消え、プラグイン設定数行になる。
- dist の `sw.js` が現行テンプレと同等の意味（precache/世代捨て/skipWaiting 挙動）で焼けること。
- **実機確認はユーザー**（dist 配信 → ホーム画面追加済み iOS で更新フロー目視）— ここが通るまで P2 は 🚧。

## 5. リスク

- **`includeBuild` の相対パス**（`../konpetolin/pwa-gradle`）: konpetolin の場所が壊れるとアプリが
  立たない。CI 配給が来るまでの許容範囲（D-U4 と同じ前提）。
- **KP の更新 UX が dialog → 下バーに変わる**（統一の第一段）。動作（自動 reload 禁止・タップのみ反映）は不変。
- konpetolin テンプレの shell 書き戻しは navigation を無条件 shell 扱い（KP の ponytail 注記そのまま・
  マルチページ化したら content-type で絞る）。
