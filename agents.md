# agents.md — konpetolin で働くときの約束

親計画: `doc/plan-konpetolin.md`。進捗: `doc/PROGRESS.md`（**進捗はここにしか書かない**）。
知見はトピック別 `doc/kb-*.md`（append-only・出典タスク ID 付き）。計画は機能ごとに
`doc/plan-*.md` へ**実装前**に書く（progress-flow 準拠）。✅ はユーザー確認 OK を受けてから。

## ブランチ運用（2026-12-30 確定 / 2027-01-01 改訂）

- 実装・ドキュメントの変更は**ブランチ経由の PR** で入れる。**main への直接 push は禁止**
- **セッション中はブランチを切り替えない。** 着いた時点で立っているブランチのまま作業を続ける。
  切り替え・新規作成は**ユーザーが明示的に指示したときだけ**行う
- **新しい要望が来て `doc/plan-*.md` を新しく切っても、それをブランチ作成のきっかけにしない。**
  plan の数とブランチの本数は対応させない（同一セッションの複数 plan は同一ブランチに積む）
- 同じセッションで 2 本目のブランチを切ろうとしたら、**切る前にユーザーに確認する**
- 新規ブランチの基点は**必ず main の先端**（`git fetch` してから `git switch -c <name> origin/main`）。
  **機能ブランチの上にさらにブランチを積まない**（差分に前タスクの変更が混ざる積み PR になる）
- 例外はリリース処理自身が出す bump commit（`chore(release): v* [skip ci]`）のみ。
  これは GITHUB_TOKEN が main へ直接 push する（再発火防止の `[skip ci]` 付き）

## コマンド

```sh
./gradlew build                # spotless 検査 + コンパイル + jvmTest
./gradlew spotlessApply        # 整形
./gradlew clean                # **clean と build は分けて打つ**（1 行で繋ぐと spotless が落ちる）
./gradlew audit                # OSV 監査（osv-scanner 必須・check には絡げない）
./gradlew publishToMavenLocal  # ~/.m2 へ配る（読む側は mavenLocal() で引く）
./gradlew -p pwa-gradle build  # convention plugin `app.konpetolin.pwa`（別ビルド）
./gradlew -p serve-gradle build  # convention plugin `app.konpetolin.serve`（別ビルド・P5）
./gradlew -p embed-gradle build  # convention plugin `app.konpetolin.embed`（別ビルド・P8 内蔵配り方）
./gradlew -p release-gradle build  # リリース・ツール `app.konpetolin.release`（P13・別ビルド）
```

## 依存ロックと OSV 監査

- `dependencyLocking` は **STRICT**（「ロックが無い」も落ちる）。生成・更新は 3 本を揃えて打つ
  （**publish 経路の解決は別網**・教訓 B-1 を `doc/kb-build-locking.md` に実測記録）:
  ```sh
  ./gradlew build --write-locks
  ./gradlew dependencies --configuration buildTooling --write-locks   # ルートのビルドツール分
  ./gradlew publishToMavenLocal --write-locks                          # POM 書き換えが解決する runtime 網
  ```
  すべての `gradle.lockfile`（ルートと module）を必ずコミットする。
  **module / 別ビルドを足したら `build.gradle.kts` の `audit` の `lockfiles` 一覧にも足す**
  （一覧は「無いと赤にする」番人。載っていない module のロックが消えると監査が素通りする・教訓 B-3）。
- 脆弱性が出たら 1 件ずつ**konpetolin の使い方で到達するか**を確認し、除外は
  `osv-scanner.toml` に理由 + `effectiveUntil` 付きで書く。

## バージョンの約束（klib 互換）

- **`kotlin` バージョンは Konpetomoide・Konpainter・konpetools と同じ値が命**（現在 2.4.21。
  wasm-dom は 2026-12-29 退役済みで網から外れた・P8-④）。
  klib のメタデータバージョンが合わないと読む側のコンパイラが弾く。機械突合は無い（P7 の宿題）。
  **上げる日は全部同じ日**に。
- 配給の更新手順: ここで `publishToMavenLocal`（**同じバージョンのまま上書き**・2026-12-30 ユーザー決定。
  バージョン番号を増やさない）→ 読む側は `--refresh-dependencies`付きで再ビルド（`libs.versions.toml` は
  触らない）。バージョンを上げるのは区切りを残したいときだけ（gradle.properties の `version`）。

## 配給

- **mavenLocal のみ**（決定 D-U4・2026-12-29）。CI 配給（GitHub Packages）は P7 の宿題。
  座標 `app.konpeto.konpetolin:konpetolin-shell`（target ごとに `-jvm` / `-wasm-js`）。
- **`konpetolin-serve`（P5・dev/prod 配信サーバ）は JVM 1 本**（Ktor CIO・KP `:webServer` の実機証明済み移植。
  JDK 自作は Safari 更新バー回帰で撤回・`doc/kb-serve.md` §3）。coroutines は JVM ツール側の推移依存で klib 網に載らない。
  読む側は `app.konpetolin.serve` プラグイン（`serve-gradle/`）経由で `serveDev` / `serveProd` を使う。
- **内蔵（embed）配り方**（P8・SW なしでホスト同梱）は `app.konpetolin.embed` プラグイン（`embed-gradle/`）。
  契約は `doc/kb-embed-mode.md`（mime/配信はホスト責務・決定的ビルド・SOURCE.txt 来歴）。
  3 プラグインとも **includeBuild 配給**（publish 不要・隣リポジトリ前提の D-U4 前提同じ）。
- **ライブラリは `binaries.executable()` を呼ばない**（呼ぶのは読む側 1 個だけ・wasm-dom 時代からの約束）。

## アプリアイコン（ビルド時焼き込み・`app.konpetolin.icon`）

- **Project Property で登録する**（アプリ内に設定画面は作らない・P13）。読む側の `gradle.properties`:
  ```properties
  konpetolin.icon=app/icon-src.png   # 元画像（相対はプロジェクトディレクトリ基準・EXIF Orientation は焼く前に適用）
  konpetolin.icon.dist=app/dist      # dist ディレクトリ（カンマ区切りで複数指定可・全 dist へ同じ枚を焼く）
  ```
  プロパティが無ければ完全に無動作（焼き置きアイコン維持）。あれば dist 組み立てタスク
  （既定で `syncDist` / `wasmJsBrowserDistribution`）の finalizer で `generateKonpetolinIcon` →
  `installKonpetolinIcons` が走り、**センター クリップ正方形**の 180/192/512 を dist へ焼く
  （SW 焼きの直前に順序を寄せるのでバージョンにも乗る）。短い辺 180px 未満の元画像はビルド失敗。
  出力ディレクトリは描画前に空に再構成し、dist へは `files` 仕様 names だけをコピーする
  （実験残骸が dist・SW precache hash に混入しない契約・P19）
- 出力差分が欲しいアプリ（プレゼン=web icon のみ等）は `konpetolin.icon.files=名前:px,...` と
  `konpetolin.icon.tasks=<dist task 名>` を使う
- 単体ゲート: `./gradlew -p icon-gradle build`（別ビルド。純ロジック `IconNorm` の jvm テスト同梱）。
  **includeBuild 跨ぎでは Gradle API 型が別ローダ由来で `instanceof` が偽になる**ことに注意
  （プラグイン内では型判定をせず finalizer+nio で結んでいる。実測教訓を plan-p13 に記録）
- iOS ホーム画面のアイコンは「追加の瞬間」に取られる。更新は**ホーム画面から削除→再追加**（制約・受容済）

## コードの約束（既存リポジトリの教訓を継承）

- **ライブラリは `kotlinx-coroutines` / `kotlinx-serialization` を引かない**。
  必要な層で必要なとき親計画に判断を残してから。JSON をまたぐときは生 JSON `String` を返す。
- **アプリの型を知らない**のが境界（ドメイン・保存・`.konpe` を呼ばない）。
- package は `app.konpetolin.*`（決定 D-U1=C・rename 前提の新層命名）。
- 純ロジックは `commonMain` に置き **jvmTest で緑を出す**（wasm にテスト実行の口が無い・D-12）。
  wasmJs の browser test は**既定は無効**のまま（build/CI は Chrome 不要）。実ブラウザ挙動
  （`location.hash`/`hashchange`）が射程の部品だけ明示 opt-in で走らせる:
  `./gradlew :konpetolin-ui:wasmJsBrowserTest -Pkonpetolin.browserTests=true`（kb-wasm-bridge §B-20）。
- ktlint ルール値は**ルートの `extra` と `.editorconfig` の 2 箇所**（揃える。編集時の手順:
  ルート `build.gradle.kts` のコメント）。
- **バンドルも minify もしない**（CSS は `<link>` の素ファイル・SW はテンプレ＋生成 1 行差し替え）。

## PWA の殻（アプリ接続・`app.konpetolin.pwa`）

- 統合 SW テンプレは `pwa/sw/sw.js.template`（1 本）。**アプリに SW 焼きコード・テンプレのコピペを復活させない**。
- **アプリ名・ページタイトル焼き（P20）**は Project Property で登録する（`name` が無ければ完全に無動作）:
  ```properties
  konpetolin.pwa.name=Konpetomoide          # dist の <title> + manifest name を書き換える（iOS ホーム画面ラベルは <title> 由来）
  konpetolin.pwa.short-name=konpe           # 任意。省略時 short_name は name に追随
  konpetolin.pwa.name.dist=build/devDist    # 任意。カンマ区切り。**追加** dist（既定は konpetolinPwa.distDir）
  konpetolin.pwa.name.tasks=syncDevDist     # 任意。追加 dist を組むタスク名の finalizer 結線
  ```
  本番 dist は `generateServiceWorker` のハッシュ走査直前に焼く（名前変更は必ず SW バージョンに乗る）。
  書き換えは 1 箇所置換で、該当 0・複数箇所はビルドを落とす（黙って名前なしを配らない・`NameBake`）。
- アプリ配線と焼きの約束は `doc/kb-pwa-shell.md` §4/§6（実装済み実例: Konpainter `feat/konpetolin-pwa-shell`）。
- 触ったら `pwa-gradle` 単体でも緑を確認: `./gradlew -p pwa-gradle build`（別ビルド。konpetolin の `build` では組まれない）。
- ページ側は `pwa/shell/sw-client.js` 1 本。**自動 reload しない**（KP 12-28 実バグ）を崩す変更は禁止。

## 移行の約束

- アプリを壊さない: 各抽出は **Konpainter へ移行 → 実機確認 → Konpetomoide** の順（D-U3）。
- dist を配った実機（iOS ホーム画面追加込み）で SW 挙動を目視できる段階しか進めない。
