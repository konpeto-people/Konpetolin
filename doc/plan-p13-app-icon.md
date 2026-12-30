# plan P13: アプリアイコン導入（gradle プロパティ→ビルド時に正方形正規化して dist 焼き）

起票 2026-12-30（ユーザー依頼）。**方針転換記録**: 当初案はアプリ内設定画面+アップロード+サーバ API だったが
ユーザー最終指示で「**アプリアイコンを登録できる仕組み**として採用したいだけで、アプリ上に設定項目を
表示したいわけではない。**gradle プラグインとして、Project Properties に登録しておくとアイコンとして
登録できる**、みたいな使い勝手」に確定。UI・アップロード・`POST /icon` は全部辞退（ビルド時生成に置き換え）。

## 1. 使い勝手（狙い）

- アプリ側は `gradle.properties` に 1 行: `konpetolin.icon=<画像パス>`（`-Pkonpetolin.icon=...` も可）
- dist 組み立て時に正規化アイコンを生成し、dist の既存アイコン 3 枚を**上書き**（決定④）
- プロパティ無し = 何もしない（従来の焼き置きアイコン維持）
- SW を読むアプリは dist のハッシュが動くので**バージョンが自動更新**される（ランタイム機構が消えたので
  SW キャッシュ問題も構造的に消滅）

## 2. よしな正規化（ビルド時・JVM）

- 元画像の**短い辺が 180px 未満ならビルド失敗**（「画像が小さすぎます（短い辺 Npx < 180px）」・決定③）
- **センター クリップで正方形化**（縦横比が違う画像は短い辺基準で中央切り出し。「若干」も「大きく」も同一規則）
- **180（apple-touch-icon）/ 192 / 512** の PNG 書き出し（Java2D の smooth scaling。拡大は「よしな」で
  許容——512 より小さい元画像は補間拡大。実機見た目を見て縮小専用なら弾くか再判断）
- 角丸は焼かない（iOS が自動マスク）。透過は保持
- プレゼンだけ **web ページ icon のみ**（favicon 用 192+manifest 参照・apple-touch-icon 出さない・決定②）。
  実装は flag（`konpetolin.icon.appleTouch=false` 想定）

## 3. 実装先

- konpetolin に convention plugin **`app.konpetolin.icon`**（pwa とは別建て: プレゼンは SW を焼かないので
  pwa プラグインに紐づかない。pwa と同じ includeBuild・mavenLocal 配給の流儀）
- クリップ矩形・縮寸法計算は純関数にして **jvmTest**（正方形/横長/縦長/1px 丸/下限拒否/境界 180px）
- 結線: KM=`syncDist` の直後（finalizedBy）、KP=`wasmJsBrowserDistribution` の直後、
  プレゼン=`Resources/PresentationWeb` への 1 タスク（実装時確認）

## 4. 決定記録（2026-12-30 ユーザー回答・⑤は消滅）

1. iOS 制約受容: アイコン更新はビルド→再配信→**ホーム画面から削除→再追加**。アプリ内ガイド文言は不要（UI が無いので）
2. 対象 3 本。プレゼンは web icon のみ。KM/KP は apple-touch-icon 含む 3 枚
3. 短い辺 180px 未満は弾く
4. 配信中 dist の PNG を直接上書き（元は git 管理）
5. ~~入口の場所~~ → **アプリ内 UI 無しに方針転換のため消滅**

## 5. 実施順

B1: konpetolin（`app.konpetolin.icon` プラグイン+unit+AGENTS.md に使い方 1 行）→
B2: KM（`gradle.properties` に 1 行+ビルド+`sips` で寸法検証+iOS 実機再追加でホーム画面目視）→
B3: KP → B4: プレゼン（favicon/manifest）。
ゲート: jvmTest 緑・各アプリ build 緑・dist アイコン寸法（`sips -g pixelWidth -g pixelHeight`）・KM 実機

## 6. 実施記録（2026-12-30）

- **B1 済（緑）**: `konpetolin/icon-gradle`（`app.konpetolin.icon`）新設。`IconNorm`（センター クリップ/
  下限 180 拒否/`files` 解析）のテスト 10 件緑。`generateKonpetolinIcon`（ImageIO+Graphics2D bicubic）と
  `installKonpetolinIcons`（dist へ nio 上書き）を dist タスクの finalizer で結ぶ。`./gradlew -p icon-gradle build` 緑・
  ルート spotless 緑・STRICT ロック整える
- **実測の落とし穴**: `includeBuild` 跨ぎだと `Sync_Decorated is Copy == false`（Gradle API 型が
  クラスローダ違いで別物）。`from()` 後勝ち差し込みも `configureEach` の結線順が怪しかったため、
  **型判定・型キャスト不要の「finalizer + nio コピー」に設計change**。`generateServiceWorker` には
  `mustRunAfter(installIcons)` で「アイコン→SW 焼き」の順を明示
- **B2 KM 検証済（結線のみコミット・プロパティ未登録）**: settings に `includeBuild(icon-gradle)`、
  webapp の plugins に `id("app.konpetolin.icon")`。`-Pkonpetolin.icon=app/icon-512.png
  -Pkonpetolin.icon.dist=app/dist` で 180/192/512 が dist に焼き替わり（md5 突合）、`files` 上書きで
  `favicon-192.png` 等も生成、90px 画像では「小さすぎ」で BUILD FAILED、プロパティ無しは完全 no-op
  （dist の焼き置き復帰）を確認。**実際のマイ アイコン画像の登録（gradle.properties 1 行）はユーザー**
- **B3（KP・別セッション向け手順）**: `settings.gradle.kts` の pluginManagement に
  `includeBuild("../konpetolin/icon-gradle")`、`webDom/build.gradle.kts` plugins に
  `id("app.konpetolin.icon")`、`gradle.properties` に `konpetolin.icon=<画像>` と
  `konpetolin.icon.dist=build/dist/wasmJs/productionExecutable`（`wasmJsBrowserDistribution` は既定で自動結線）
- **B4 プレゼン（未）**: konpetools/Kmp settings に includeBuild 追加、embed 組み立ての dist タスク名を
  `konpetolin.icon.tasks` で指定、`konpetolin.icon.files=icon-192.png:192,icon-512.png:512`
  （apple-touch なし・決定②）。`Resources/PresentationWeb` への焼き先の `konpetolin.icon.dist` 確認から
