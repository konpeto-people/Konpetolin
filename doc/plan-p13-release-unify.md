# P13 plan — リリース管理の共通化（リリース・ツールをプラグイン化し、バージョン同期をタスク化する）

起票 2026-12-30。ユーザー発案「KP/KM/Konpetools は同じ GitHub Actions リリース管理をコピーしている。
全リポジトリに置くのはあれなのでプラグイン化して共通化したい。バージョン同期方法を設計したい」。
**状態: 🚧 実装着手**（2026-12-30 ユーザー「全部推奨で」→ **決定①〜⑦ 全推奨で確定**。4 リポに同名 `feat/p13-release-unify` ブランチ作成・B1 から着工）。

## 0. 一行の目標

「採番の**政策**（PR ラベル→MAJOR/MINOR/PATCH）は release-drafter に残し、
バージョンの**読み書き・審査・突合のロジック」を konpetolin の 1 本のツールに集約して、
3 リポジトリの release.yml は 25 行の呼び出し側にし、バージョンのつじつま（4 軸）は
**同期ジョブではなくチェックタスクの赤**で守る」。

## 1. 現状の事実（2026-12-30 実測）

- リリース仕組みは 3 リポジトリに**ほぼ同一の release.yml（各 ~100 行 bash）+ release-drafter.yml**：
  main push → release-drafter dry-run で採番解決 → ゲート（semver・現値比較）→
  バージョン源を sed で書き換えて main push → ドラフト Release 更新（commitish で bump commit を指す）。
  Publish は人が手動（タグ）。**GitHub Release に成果物は載せない**（3 リポ共通の約束）。
- **バージョン源だけが違う**（=共通化の入力になる部分）:
  | リポジトリ | バージョン源 | 現在値 |
  |---|---|---|
  | Konpetomoide | `gradle.properties` の `version=` | 1.0.0 |
  | Konpainter | `gradle.properties` の `konpainter.app.version=` | 3.0.0 |
  | Konpetools | `KonpeTools.xcodeproj/project.pbxproj` の `MARKETING_VERSION`（2 箇所） | 0.8.2 |
- **コピーはすでに分裂し始めている**（共通化の根拠そのもの）:
  大小比較が KM は `sort -V`（1.10.0 を許すと明言）、KP は `10000*M+100*m+p` の key 演算
  （**各パート 2 桁前提。1.0.150 や 1.10.x で誤判定する潜在バグ**）。コメント・ゲート詳細も逐次漂移。
- 実行環境の最適化が明示されている: 「採番は GitHub API があれば足りる。macOS ランナーは使わない」
  （ubuntu-slim・timeout 5 min・JDK 無し・fetch-depth 1）。**この安さを守ったまま**共通化する制約がある。
- convention プラグインの配給は**隣接 includeBuild が実運用**（KM/KP settings.gradle.kts が
  `includeBuild("../konpetolin/{pwa,serve,icon}-gradle")`）。mavenLocal は**実行時 klib 用**。
  → CI でツールを動かすには「konpetolin を CI にチェックアウトする」道が既に思想として存在する。
- P7 の宿題で「**kotlin バージョン突合は機械的に無い**（上げる日は全部同じ日に、は口約束）」と記録済み。
  消費側 pin（`libs.versions.toml` の `konpetolin = "0.2.5"`）の更新も手作業。

## 2. バージョン同期のモデル（この plan の中心）

バージョンは 1 本ではない。**4 軸**があり、「同期」とは各軸の**単一の正**を決め、
軸のつじつまが壊れた瞬間に**ローカル/CI のタスクが赤くなる**こと。値を送る同期ジョブは作らない
（同期ジョブは「今どの値が正しいか」を判定できない場所に値を配る事故の源になる）。

- **軸 1: アプリ自身のバージョン**（KM 1.0.0 / KP 3.0.0 / KT 0.8.2）
  - 正: 各リポジトリのバージョン源（上表。位置はアプリの所有物として**移動させない**）
  - 書き手: **唯一 release ツール**（`releaseBump`）。sed を各リポに置かない
  - 採番（いつ何を上げるか）: release-drafter のまま（ラベル語彙はアプリ固有の政策）
- **軸 2: konpetolin klib のバージョン**（0.2.5）
  - 正: `../konpetolin/gradle.properties` の `version=`（隣接リポジトリが文字通りの live 正・
    mavenLocal 配給の現実）
  - 消費側 pin（libs.versions.toml）: `konpetolinPinCheck` が「pin < 隣接の正」を**赤**にする。
    更新は `konpetolinPinSync`（ローカルのみ・toml を書く・`--write-locks` のリマインダを出す）
- **軸 3: kotlin バージョン**（2.4.21・klib メタデータの制約・agents.md「上げる日は全部同じ日」）
  - `kotlinVersionCheck`: 自リポ libs.versions.toml の kotlin と `../konpetolin` の kotlin を突合、
    違いは**赤**（P7 宿題の機械化）。同一日の運用は人がやるが、忘れが機械にバレる
- **軸 4: リリース・ツール自身のバージョン**（新軸）
  - 正: konpetolin の `release-v*` タグ。各リポの release.yml は `konpetolin-ref` を**明示ピン**。
    「konpetolin の HEAD で全リポのリリース挙動が浮く」を構造で防ぐ。更新は各リポが自分の判断で ref を上げる

## 3. 形（決定①の推奨）

**A. ロジック本体**（新モジュール 2 本・konpetolin 家風どおり純ロジック+jvmTest）:
- `konpetolin-release/`（**純ロジックライブラリ**）: semver パーサ/比較（`sort -V` と key 演算の
  分裂を正しく 1 本に統合。各パートは無制限・先頭ゼロ reject）、ゲート判定
  （skip/same/bump/downgrade/非semver）、バージョン源の read/write（`VersionSource` =
  `GradleProperty(key)` / `PbxprojMarketing`。pbxproj は 2 箇所全置換+パース崩れ防止の golden test）、
  toml pin 読取。`KonpetolinReleaseTest` で golden ファイル突合
- `release-gradle/`（**単体で動く Gradle ビルド（tool build）**・pwa-gradle/serve-gradle と同格）:
  タスク `releaseGate --repo=<path> --source=<spec> --resolved=<ver>` /
  `releaseBump --repo --source --set <ver>` / `releaseCheck --repo --source [--konpetolin <path>]`
  （=軸 2/3 の突合）/ `konpetolinPinCheck` / `konpetolinPinSync`
- **consumers にプラグイン適用は強制しない**（CI が consumer の KMP ビルドを configure しない＝
  「API だけで足りる」の安さを保つ）。ただしローカル便利用の薄いプラグイン
  `app.konpetolin.release`（`releaseCheck` 等の wrapper タスク登録・includeBuild）は置く

**B. CI 側**（各リポ release.yml が ~25 行の呼び出しになる）:
<!-- 2026-12-30 注: この「隣接チェックアウト」は §9-3 の composite action 配布（PAT 不要）に置換した。
     骨格（gate→bump→git dance→drafter の分工）はそのまま -->
```yaml
# 前提 steps: checkout(自リポ) + checkout(konpetolin, ref: inputs.konpetolin-ref 例 "release-v1", path: _tools/konpetolin)
#           + setup-java(temurin 17)
- run: ./_tools/konpetolin/release-gradle/gradlew -p _tools/konpetolin/release-gradle
       releaseGate --repo "$GITHUB_WORKSPACE" --source "gradleProperty:version" --resolved "$RESOLVED"
- run: … releaseBump …（gate が bump を命じたときだけ）→ git commit/push（git 操作は yaml に残す）
- uses: release-drafter/release-drafter@v7（ドラフト更新・API のみ。commitish は bump SHA）
```
- **採番は release-drafter のまま**（PR ラベルの政策を自前実装しない。GitHub API ページングを
  Kotlin で書くのは過剰）。ツールは drafter が解決した値の**審査と書き込み**だけ持つ
- git 操作（commit/push）と drafter 呼び出しは yaml に残す: 権限・secrets・再発火防止（`[skip ci]`）の
  所在が変わると事故るので「**bash に残すべきは YAML の側**」の分工
- リリース実行コスト: ubuntu-slim・小規模 Gradle ビルド 1 個（consumer の KMP は触らない）。
  現状 +1〜2 分程度（JDK セットアップ分）。macOS ランナー不変の約束は守る

## 4. 決定点

> **2026-12-30 確定**: ①〜⑦ **全推奨が採決**（ユーザー「全部推奨で」）。⑥ の public 化は同日実行済。

- **決定①（形）**: **A+B（推奨）**= tool build + 薄い wrapper プラグイン /
  案2=consumer にプラグイン適用して `./gradlew releaseBump`（CI が KMP を configure して高く・遅くなる）/
  案3=reusable workflow（bash を konpetolin に集約。JUnit でロジックを守れない・private 同士の
  workflow_call の権限検証が要る）
- **決定②（採番の所在）**: **release-drafter 維持（推奨）** / 採番までツールに寄せる（非推奨・§3B 理由）
- **決定③（突合の強さ）**: **チェック赤 + pinSync はローカルのみ（推奨）** / pin 自動書き込みまで CI で
  （`--write-locks` と組になる作業なので自動化しない方が安全）
- **決定④（KT の pbxproj）**: **ツールの VersionSource に入れる（推奨。**「sed で pbxproj を書く」は
  テストすべき部分の筆頭。golden test で守る）/ KT だけ現状 bash のまま**
- **決定⑤（アプリバージョンの wasmJs 参照・§8-2）**: **採用して B7 で実装（推奨）** / やらない
  （BuildInfo 生成プラグイン。バージョンの単一の正をそのままビルド成果物に流す）

## 5. 工程（承認後）

- **B1**: `konpetolin-release` 純ロジック + jvmTest（semver 統合・gate・GradleProperty/Pbxproj
  read/write golden・toml pin 読取）。`./gradlew build` 緑
- **B2**: `release-gradle` tool build + タスク 5 本。konpetolin 自身のバージョンでドッグフード
  （releaseCheck が自 repo を緑にできる）。`release-v1` タグ起案
- **B3**: **KM 移植**（バージョン源が一番単純。release.yml 25 行化・`workflow_dispatch` の dry-run 口を
  付けてから本番 trigger）。移行順は「単純→複雑」（D-U3 の壊さない原則Same）
- **B4**: KP 移植（key 演算ゲート→統合 semver に置換で潜在バグも消える）
- **B5**: KT 移植（PbxprojMarketing。ローカル bump dry-run→実 bump を 1 回実演してから main trigger）
- **B6**: 突合タスク（軸 2/3）を 3 リポの `releaseCheck` に組み込み、P7 宿題「kotlin 突合の機械化」を
  完了として閉じる。doc 更新（各 agents.md「リリース」→ konpetolin 参照 1 行・kb-release.md に
  教訓、release-drafter の落とし穴（正規表現リテラルの罠）も集約）
- **B7（決定⑤承認時）**: `buildinfo-gradle`（プラグイン `app.konpetolin.buildinfo`）— ビルド時に
  VersionSource（軸 1 の正）からバージョンを読み `BuildInfo.kt`（`const val APP_VERSION`）を
  `build/generated` に生成して wasmJs source set に接続。 consumers は `buildinfo { source.set("gradleProperty:…") }` だけ書く
- 旧 release.yml の bash ゲートは移植先から**削除**（置換。併存させない）

## 6. 検証ゲート

- `konpetolin-release` jvmTest 緑（golden: 両形式のバージョン源 bump 前後ファイル突合、
  1.10.0/1.0.150/先頭ゼロ/ダウングレードの境界）
- 各リポ `releaseCheck` 緑（軸 1〜3 が自リポで通る）
- **CI は workflow_dispatch の dry-run 口**（`--dry-run` で書き込みなし）で再現テスト後、
  次回の実リリース（PR マージ→ドラフト）で本番確認→OK で旧 bash 削除を確定
- プラグイン配給（mavenLocal・includeBuild・D-U4）と CI 配給（GitHub Packages）の**P7 宿題は
  この plan の前提にしない**（tool build の隣接チェックアウトで足りる）

## 7. 射程外

- 成果物の CI ビルド/配布（KT 署名ビルドは login 鍵束前提で非 CI・KM/KP は dist 自前配り。不変）
- release-drafter のラベル語彙の統一（アプリ固有政策として各リポに残す）
- Maven Central / Plugin Portal 配給（P7 のまま）
- タグ名の統一（`v*` は drafter 側設定・各リポの現状維持）
- `CURRENT_PROJECT_VERSION`（build number・KT pbxproj に 2 箇所・現在 1 固定）— 採番対象外。
  上げる運用が始まったら VersionSource のキー追加で対応（設計変更なしで入る）

## 8. ユーザー質問への回答（2026-12-30）

### 8-1. gradle.properties のプロパティ名は統一するのか → **名前は統一しない（しない方が正しい）**

- ツールの入力が `--source "gradleProperty:<key>"` なので**仕組みとして統一は不要**（差は入力で吸収）。
  そして統一しないことには**積極的な理由**がある: KM の `version=` は裸の Gradle `project.version`
  （KM はアプリ単体なので「プロジェクトバージョン=アプリバージョン」で意味が一致）。KP の
  `konpainter.app.version` は「**アプリバージョン ≠ ライブラリバージョン**」の意図的な分離（KP は klib を publish する
  側で、裸 `version=` にすると自 library の配給バージョンまでアプリバージョンを名乗ってしまう）。
  KT は `MARKETING_VERSION`（Xcode の語彙）。= 3 リポで**キー名の違いは意味の違い**であり、
  語彙の統一は意味の破壊になる。
- 本 plan が統一するのは**挙動**（単一の正 1 個・厳密 semver・書き手はツールのみ・ゲート同一ロジック）で、
  名前ではない。「 VersionSource spec（`gradleProperty:key` / `pbxprojMarketing`）」そのものが
  「リポの_DIFF を吸収する共通の口_」= プラグイン化の本体。

### 8-2. アプリバージョンの wasmJs 参照（BuildInfo 生成・決定⑤）

**生成ソース方式**（ランタイム読み込みは作らない）:
- `app.konpetolin.release` プラグインに `buildinfo` 拡張を追加（B7）。ビルド時タスクが
  **§2 の VersionSource と同じ読み取りコード**（`konpetolin-release` ライブラリ）でバージョンを-read し、
  `commonMain` 向け生成ソースディレクトリに `BuildInfo.kt`（例:
  `package <アプリの package>` `public object BuildInfo { public const val APP_VERSION: String = "3.0.0" }`）を
  生成して kotlin source set に接続。consumer の設定は 3 行:
  ```kotlin
  buildinfo { packageName.set("com.konpainter.webdom"); versionSource.set("gradleProperty:konpainter.app.version") }
  ```
- この配置の根拠:
  - `const val` なので実行時コストゼロ・**jvmTest からも読める**（`BuildInfo.APP_VERSION` が
    厳密 semver 形式であることのテストが全リポで書ける=軸 1 のゲートとテストが同じ正を見る）
  - **konpetolin のバージョンは入れない**（ユーザー言及どおり不要。境界は「アプリのバージョンだけ」）
  - バージョン bump → wasm のバイトが変わる → SW precache が通常どおり更新される。これは**望ましい挙動**
    （バージョンが変わったファイルが実際に変わる）。task input をバージョン文字列+package 名にするのは、bump 時以外に再コンパイルさせないため
  - dev ビルドは gradle.properties の作業現値が入る（ローカル版の判別に使える）
  - KT も `--source pbxproj` で同じ BuildInfo（プレゼン web の about 表示などが単一の正から来る）
- YAGNI 記録: git hash / build time の注入は**要求が出るまで作らない**
  （入れると task input が毎回変わり全再ビルドの元凶になる。入れるなら dev only に限定）

### 8-3. Konpetools の xcodeproj 同期は「同期」ではなく「単一の正の唯一の書き手」

- まず現状の事実: pbxproj の `MARKETING_VERSION = 0.8.2` は **2 箇所**（Debug/Release の
  buildSettings）。**既に単一の正として運用されている** — Xcode の archive と
  `scripts/kn-release.sh` が同じ行を読む（スクリプト自身が「pbxproj を単一ソースに読む・
  散在リテラル禁止・タグ/zip 名と一致させる」と明記）。**双方向の同期機構は元から不要**。
  必要なのは「書き手の品質」だけ（現状は release.yml の sed が全 occurrences を置換）。
- `VersionSource.PbxprojMarketing` の実装（テストすべき部分の筆頭なので golden test 付き）:
  - **read**: 行頭anchored 正規表現 `^\s*MARKETING_VERSION = ([^;]+);$` の**全 occurrences** を収集。
    値が 1 つでも違う値と混在していれば**エラー**（現 bash の `head -n1` は不一致を黙って隠す。
    実測 2 箇所一致=0.8.2 なので移行は円滑）
  - **write**: 全該当行の値部分だけを置換（インデント・`;`・それ以外のバイトは不変）。
    保存前に「差分が該当行数と一致するか」を検証して書く
  - **plist パーサで parse しない**（設計判断・教訓候補）: project.pbxproj は OpenStep plist で、
    ライブラリで parse→serialize すると**ファイル全体の書式が再構成**され、巨大 diff と
    UUID 並べ替えで Xcode プロジェクトが壊れるリスク源になる。行アンカー置換が最小 diff（2 行）で安全
  - golden fixture: pbxproj の該当 20 行を抜いた fixture で「bump 前後の diff は 2 行のみ」を assert、
    不一致 fixture で read がエラーになることを assert
- 移行後のKT流れ: `releaseGate/releaseBump`（tool build・隣接チェックアウト）→ git commit/push（yaml 側）
  → Xcode archive と `kn-release.sh` は**今までどおり pbxproj を読むだけ**（変更ゼロ）。
  さらに B7 の BuildInfo で wasm 側も同じ正を読む、という**1 書き手・多読者**の完結形。

## 9. YAML 統一の可能性（ユーザー質問「yml を konpetolin-release から生成できるようにしたい」への回答・2026-12-30 実測）

**できる。ただし「統一」には 2 経路あり、可視性の事実が形を決める。**

### 9-1. 実測事実

- リモートは組織 **`konpeto-people`**（個人アカウントでなかったことが決定的に重要）
- 可視性: **Konpetolin = public（2026-12-30 決定⑥で public 化・API 実測 200)**、
  Konpetomoide / Konpainter = private、Konpetools = public（決定⑥前の実測では Konpetolin も private だった）
- GitHub公式ルール（Reusing workflows / Actions settings）:
  1. **同一組織内なら private リポジトリの reusable workflow（`workflow_call`）も composite action も
     他リポジトリから利用できる**（呼び出し側 GITHUB_TOKEN とは別に、GitHub が内部トークンで解決する）。
     ただし**呼び出される側（Konpetolin）の Settings→Actions のアクセス許可を
     「konpeto-people 組織内のリポジトリからアクセス可能」に設定**するのが前提
  2. **private リポジトリの workflow/action は public リポジトリの workflow から参照できない**。
     → **public の Konpetools にはこの経路が構造的に使えない**（Konpetolin を public にしない限り）

### 9-2. 3 経路の比較

| 経路 | 中身 | 長所 | 短所 |
|---|---|---|---|
| A1 reusable workflow（`workflow_call`） | Konpetolin に正体 1 本。各リポ yml は ~15 行の呼び出し | コピー真（0 個）。ロジック修正=1 ファイル | private 間アクセス許可の設定・検証。main に push する job の挙動がリポ外ファイルで決まり PR 差分に見えない。tool 取得の PAT 問題（↓9-3 で解消可） |
| A2 composite action | Konpetolin に action 1 個。各リポ job 内で 1 step として呼ぶ | 同上の配布利。job 骨格は各リポ可視 | yml は各リポに残る（薄い） |
| B 生成（ユーザー発案） | `releaseYmlRender` が各リポへ yml を書き出す。`releaseYmlCheck`（再生成 diff ゼロ）で漂移検出 | 全リポ可視・PR でレビュー可・リポジトリ毎にピン更新（浮かない）・**public/PRIVATE を問わない**・CI が Konpetolin を読みに行かない | 実行時点のコピーは存在する（生成物）。手動再生成を忘れると旧 yml が動く（チェックタスクで検出） |

### 9-3. 推奨スタック（A と B は競合でなく**重ねる**もの）

- **tool 配布は composite action 化**（`Konpetolin/.github/actions/release-tool/` に
  release-gradle を束ね、`github.action_path` 経由で `-p "$ACTION_PATH/release-gradle"` を実行）。
  → runner が action 配布機構で Konpetolin を取得するので **CI からの cross-repo チェックアウトが不要
  = PAT secret を作らない**（§3B の「隣接チェックアウト」をこれで置換）。tag（`release-vN`）でバージョン固定
- **business logic は reusable workflow に 1 本**（checkout→gate→bump→git dance→drafter の配線全体）
- **yml 生成はその呼び出し側の rendering**: `releaseYmlRender --repo` が
  各リポの**リリース設定ファイル 1 個**（`konpetolin-release.yml`: source spec / pin 対象 / tool ref ピン）から
  `.github/workflows/release.yml`（thin caller ~15 行）を生成。設定が正本で、yml は派生物。
  `releaseYmlCheck` は再生成 diff ゼロ（ローカル+任意で PR CI の 6 行ワークフロー）
- **升级の作法**: tool/action を上げたいリポだけ ref を 1 行更新（PR に丸見え）→ 全リポ同時更新にはならない
- **KT（public）の分岐**: ~~Konpetolin が private のままなら Konpetools の yml は生成の自包含版~~
  → **解消（決定⑥実行・2026-12-30)**: Konpetolin public により KT も KM/KP と同一スタック
  （thin caller 15 行）。自包含 bash テンプレという第二実装は**作らない**

### 9-4. 追加決定点

- **決定⑥（Konpetolin を public にするか）**: ✅ **決定済（2026-12-30・ユーザー実行）**。
  API 実測 `200`（public 反映済）。これにより §9-3 の「KT だけ自包含 bash」という
  **第二実装は作らない**（全リポ同一スタックが成立）。付随する運用上の注意は §9-6 に整理
- **決定⑦（yml の最終形）**: **生成 thin caller + reusable workflow + composite action の重ね技（推奨）** /
  生成のみ（全リポ self-contained・bash テンプレ残る）/ workflow_call 手書き維持（生成しない）

### 9-6. Konpetolin public 化に伴う運用規則（2026-12-30・決定⑥の実行受け）

public 化で構造的分裂は消えたが、**定義ファイルが誰でも読める/PR できる**ことの規則が 1 組増える:

1. **ref は必ず konpetolin の **Release タグ（`v<x.y.z>`）ピン（`@main` 引用禁止)**: 誰かの PR が
   Konpetolin の reusable workflow を改変しても、呼び出し側が ref を上げるまで callers は無傷。
   軸④のピンが「Good 運用」から「**セキュリティ前提**」に昇格。published タグは不変（GitHub
   Release が作るタグは動かさない）。**番号体系は本体版本と一致させる**（2026-12-30 改訂:
   `release-vN` という平行な手動タグ体系は廃止 — 「wiring の正=konpetolin 本体」なのだから
   ピン先も本体 `v0.2.x` が自然。bump→Publish で自動生成されるタグがそのままピン候補になり、
   手動起票も不要）。迁移: `release-v1`（legacy・不変のまま残す）を使っている callers は
   `v0.2.8` 以降へ 1 行 PR + `releaseYmlRender` 再生成で移行する。`tool-ref` 入力は
   `v0.2.8` のツリー以降に存在するので、それより古いタグに `tool-ref` は渡さない（unknown input で失敗）
2. **secrets は名前明示で渡す（`secrets: inherit` 禁止)**: 定義が公開にある以上、
   「渡された secret を workflow が何に使うか」も公開・変更可。明示受け渡しで表面積を最小化。
   （release 機構自体は caller の GITHUB_TOKEN で足りるので、事実上 secret 受け渡しは無い想定）
3. **Konpetolin 自身の `pull_request` trigger ワークフローに secrets を渡さない**（ビルド・
   jvmTest のみ・fork PR はトークン read-only）。`push`（main 限定）でしか秘密を使う job を書かない
4. 実測済: **全 git 履歴（81 commits）を秘密スキャン済み**（トークン/秘密鍵/LAN IP/ts.net
   ホスト名なし）。doc 内の tailscale/ポート番号の記述は主机名の露出なしで運用上無害と判定
5. 副次効果: public 化で P7 の CI 配給宿題（GitHub Packages/Maven Central/Plugin Portal）が
   「公開リポジトリからの配布」として自然に接続できる（本 plan の射程外・将来接続点として記録）

### 9-5. 実験ゲート（縮小・2026-12-30 決定⑥受け）

- ①③（private 間 call・KT→private call）は public 化で消滅。残る smoke test 1 本のみ:
  **B3 で初めて caller が `uses: konpeto-people/Konpetolin/…@release-v1` を貼るとき、
  reusable workflow の疎通と composite action の `action_path` 解決を dry-run で確認**

## 10. B1 完了記録（2026-12-30・`feat/p13-release-unify`）

- **形が確定した**: 純ロジックは独立モジュール `konpetolin-release/` に**分離しない** —
  `release-gradle/`（単独 Gradle ビルド・kotlin-dsl・pwa/serve-gradle と同格）に
  package `app.konpetolin.release` で同居させる。理由: tool build からルート KMP ビルドを
  includeBuild で引き込むと CI が重くなり「API だけで足りる」の安さ（§1）を壊す。
  論理の分離は package で達成、B2 の tool タスク・composite action、B7 のプラグインも同じビルドに同居
- 実装（`release-gradle/src/{main,test}/kotlin/app/konpetolin/release/`）:
  - `Semver`（統合比較。`1.1.0 > 1.0.150` の回帰テスト=KP key 演算バグの消滅を固定）
  - `GateOutcome`（NoTarget / Unchanged / Bump / Rejected の sealed — bash ゲートの政策を集約した唯一の正）
  - `VersionSource`（spec `gradleProperty:<key>` / `pbxprojMarketing:<path>`。ルート外 escape 防止）
  - `GradlePropertySource`（重複キー failure・CRLF 保持・「差分 1 行」検証）
  - `PbxprojSource`（全 occurrences 一致必須・混在 failure=現 bash `head -n1` の隠し事故対策・
    TAB インデント保持・「差分=MARKETING_VERSION 行数」検証・plist パーサ不採用 §8-3）
  - `versionsTomlVersion`（`[versions]` 浅い走査・TOML パーサ不採用=YAGNI）
- ビルド網: `./gradlew -p release-gradle build`（STRICT ロック・`gradle.lockfile` コミット済）。
  ルート spotless / audit の対象とコマンド一覧（agents.md）に release-gradle を追加
- テスト 21 本緑（6 クラス）。**B1 完了**
- **次 B2**: tool タスク（`releaseGate` / `releaseBump` / `releaseCheck` / `releaseYmlRender` /
  `releaseYmlCheck`）+ composite action 同梱 + `release-v1` タグ + konpetolin 自身でドッグフード。
  **B2 完了時に本 plan へ「契約凍結節」を追記する**（タスク署名・生成 yml の書式・spec 表記の実値 —
  KM/KP/KT の並列セッション作業者がこれ 1 本で作業できる状態にする）

## 11. 契約凍結節（B2 完了・2026-12-30）— KM/KP/KT の作業者は**この節だけ**見れば実装できる

konpetolin 側に実体はもう存在する（この節はその実値の写し）。変更は必ず本節を先に更新してから実装。

### 11-1. 配置（実在ファイル）

| 配置 | 内容 |
|---|---|
| `release-gradle/` | 単独ビルド。core（`app.konpetolin.release`）+ プラグイン `app.konpetolin.release` |
| `.github/actions/release-tool/host/` | tool 実行用 mini host。**CI は `inputs.tool-ref` で konpetolin 全体を checkout してこの host を叩く**（composite action は廃止・step `uses:` が式を受け取れない公式仕様のため・§11-8） |
| `.github/workflows/release-lib.yml` | reusable workflow（配線の正 1 本・callers は konpetolin の Release タグ `v<x.y.z>` で参照・§9-6） |
| `konpetolin-release.yml` | konpetolin 自身のリリース設定（ドッグフード済） |
| `.github/workflows/release.yml` | **生成物**（`releaseYmlRender` の出力・実物サンプルとして参照可） |

### 11-2. tool の叩き方（tool mode・CI とローカル同一経路）

```sh
<konpetolin>/gradlew -p <konpetolin>/.github/actions/release-tool/host \
  -PkonpetolinRelease.repo=<対象リポ> [以下 -P] <task>
```

| task | 追加 -P | 挙動 |
|---|---|---|
| `releaseGate` | `resolved=<drafter解決値>` `outputsFile=<env path>` | `skip/bump/version` を env に追記。Rejected は失敗で落ちる |
| `releaseBump` | `setVersion=x.y.z` | バージョン源を書き換え（唯一の書き手・版以外 1 バイト動かさない） |
| `releaseCheck` | `konpetolin=<隣接 path>`（既定 `<repo>/../konpetolin`) | 軸 1 バージョン源 / 軸 2 pin / 軸 3 kotlin / 軸 4 BuildInfo 一致（yml に `buildinfoDir` があるときだけ）。対象無しの軸はスキップ宣言、失敗は exit 1 |
| `releaseYmlRender` | `config=<yml名>`（既定 `konpetolin-release.yml`) `dryRun=true` | `<repo>/.github/workflows/release.yml` を生成 |
| `releaseYmlCheck` | — | 再生成 diff ゼロで緑（PR CI に推奨） |
| `generateBuildInfo` | `buildinfoDir=<src ルート>` `buildinfoPackage=<pkg>` `className=<既定 BuildInfo>`（省略時は yml から） | `<repo>/<dir>/<pkg path>/<Class>.kt` に `APP_VERSION` const を生成/更新（チェックイン生成物） |

共通: `source=<spec>`（省略可 — 省略時は `konpetolin-release.yml` の `versionSource`）。
パラメータは `-P` > `konpetolin-release.yml` の順で解決する。
`-Prepo` 無しで host を叩くと盛大に失敗する（事故防止の標識検査）。

### 11-3. 各リポ側の接続（これが増える全部）

1. `konpetolin-release.yml`（新設・正）:
   ```yaml
   versionSource: gradleProperty:version        # KM
   # versionSource: gradleProperty:konpainter.app.version   # KP
   # versionSource: pbxprojMarketing:KonpeTools.xcodeproj/project.pbxproj  # KT
   konpetolinRef: release-v1                    # ピン先=konpetolin の Release タグ（§9-6 改訂）。
                                                # 迁移完了後は v0.2.8 等（tool-ref も同値になる）
   # BuildInfo を使うアプリ（KP 必須・KM は要相談）だけ 2 行追加（KT は iOS なので無し）:
   buildinfoDir: shared/src/commonMain/kotlin   # 生成先ソースルート（repo 相対）
   buildinfoPackage: com.konpainter.webdom      # アプリが BuildInfo.APP_VERSION を読む package
   ```
2. `release.yml` を **`releaseYmlRender` で生成**（旧 bash 版は上書き削除される。~30 行の
   thin caller: 発火(`push:main` + `workflow_dispatch.dry-run`)・permissions・concurrency・
   `uses: konpeto-people/Konpetolin/.github/workflows/release-lib.yml@<konpetolinRef>` のみ）
3. BuildInfo を使うアプリのみ初回 1 回: `generateBuildInfo` を実行して生成された
   `BuildInfo.kt` を**そのままチェックイン**（以後 CI の bump 直後に自動再生成され、
   同じ bump commit に入る。ズレは `releaseCheck` 軸 4 が赤くする）。
   **アプリの `settings.gradle.kts` に `pluginManagement { includeBuild(...) }` はしない**（§11-7）
4. `release-drafter.yml`（ラベル政策）は**そのまま**。`gradle.properties` 等のバージョン源の位置もそのまま

### 11-4. reusable workflow の入出力（呼び出し側が触る契約）

- inputs: `version-source: string`（必須）・`dry-run: boolean`（既定 false）・
  `buildinfo-dir`/`buildinfo-package: string`（既定 "" = 生成ステップ無し）・
  `tool-ref: string`（既定 `release-v1`・**`v0.2.8` ツリー以降に存在** — tool ツリーの
  checkout ref。**呼び出し側は reusable ピン（`konpetolinRef`）と同値を渡す**のが原則・§9-6）
- job `bump-and-draft`: checkout → **tool checkout（`konpeto-people/Konpetolin` を
  `inputs.tool-ref` で `konpetolin-tool/` に・同一組織 private も読める・PAT 不要）** →
  drafter dry-run（解決）→ setup-java(temurin 21) →
  tool gate（outputs env）→ bump(tool) → **BuildInfo 再生成（tool・設定時）** →
  git commit/push（`chore(release): v<x> [skip ci]`・`git add -u` + buildinfo dir）→
  drafter draft（`commitish` = bump SHA）。dry-run=true で書き込み系を全部スキップ
- 権限は呼び出し側の `permissions`（`contents: write` + `pull-requests: read`）に継承される
- tool 呼び出し（CI 内の実体）: `konpetolin-tool/gradlew -p konpetolin-tool/.github/actions/release-tool/host --no-daemon <task> -PkonpetolinRelease.repo=$GITHUB_WORKSPACE [追加 -P]`
  — ローカル §11-2 と同一タスク・同一引数体系（composite action は廃止・§11-8）

### 11-5. タグ・ピン状態（2026-12-30 時点）

- **初回 bootstrap（必須・published Release が 0 個のリポジトリで 1 回だけ）**:
  GitHub Release を**版本源の現値で**手動 Publish する（例 konpetolin: tag `v0.2.5`・
  KM: `v1.0.0`・KP: `v3.0.0`・KT: `v0.9.0`）。無いと release-drafter が前回タグを見つけられず
  `0.0.1` から採番を始め、**ゲートが正当に赤くする**（2026-12-30 konpetolin スモーク実測:
  `releaseGate rejected: 解決値 0.0.1 は現値 0.2.5 より古い`）。ゲートを緩めるのは禁止 —
  「タグと版本源のズレ」こそゲートが守るもの（§2 軸 1）
- `release-v1` タグは **feat の main マージ後に作成**（B2 コードが main に載らないと
  `@release-v1` は解決できない）。スモーク: konpetolin 自身の `workflow_dispatch`(dry-run) →
  各リポ dry-run → 実マージ 1 件
- **タグを動かしたら callers は追随 PR（1 行）を出すまで旧版で動き続ける**（意図した挙動・§9-6）

### 11-6. 実測済（B2+B7 ドッグフード）

- konpetolin 自身: `releaseCheck` 緑（0.2.5・軸 2/3 は「自リポに pin キー無し」でスキップ宣言）、
  `releaseYmlRender`/`releaseYmlCheck` 緑
- 模擬 consumer リポ E2E: pin 0.2.4 ≠ 0.2.5 で軸 2 赤（文言に直し方）/ gate bump=true+env 出力 /
  現状維持 / ダウングレード失敗 / render→bump→check-yml 緑 / `-Prepo` 無し host は失敗
- B7: `generateBuildInfo` で `konpetolin-shell/src/commonMain/kotlin/.../BuildInfo.kt` を生成し
  チェックイン → 手動で APP_VERSION を 0.2.4 にズラすと `releaseCheck` 軸 4 赤 → 再生成で緑（実測）。
  `BuildInfoTest`（commonTest）が jvmTest で緑。bump→再生成→同一 commit は CI 配線（要スモーク）
- jvm テスト 27 緑（config 解析・yml 生成の決定的性・置換漏れ・buildinfo 既定値を含む）
- **実マージ本試験（konpetolin・2026-12-30）**: PR #2（branch `fix/…`）→ pr-labels が
  `semver:patch` 自動付与 → マージ → Release run 緑 → bump commit `283407c`
  （`gradle.properties` と `BuildInfo.kt` が同一 commit）→ ドラフト `v0.2.6` 実在。
  書き込み経路（bump・buildinfo 再生成・push・drafter commitish）全経路実証済

### 11-7. 実測教訓 — アプリビルドにツールプラグインを適用しない（§11-3-3 の理由）

`pluginManagement { includeBuild("…/release-gradle") }` でアプリビルドに
`app.konpetolin.release` を適用する形は**実装したが壊れた**（konpetolin-shell 実測・2026-12-30）:

- `kotlin("jvm")` で組んだ plugin build を includeBuild → 「The Kotlin Gradle plugin was
  loaded multiple times」で KMP/wasm が死ぬ（版本を 2.4.21 に揃えても同じ）
- `kotlin-dsl` で組んでも composite では `kotlinWasmNodeJs` 拡張の二重登録で死ぬ
- 結論: **プラグインの realm 結合をアプリ側に持ち込まない**。ツールは mini host
  （`.github/actions/release-tool/host`・空プロジェクト）でのみ適用し、生成物（BuildInfo.kt）は
  チェックイン + `releaseCheck` 軸 4 の漂移検査で守る。アプリの `build.gradle.kts` は
  素の KMP DSL のまま、追加 0 行で済む（薄い caller 家風と同じ哲学）

### 11-8. 実測教訓 — step の `uses:` は式を受け取れない（composite action 廃止の理由・2026-12-31）

「tool 配布=composite action」から「tool ツリーの checkout + host 直呼び」へ変えた理由:

- step の `uses: owner/repo/path@${{ inputs.tool-ref }}` は**公式仕様で不可**。
  `jobs.<job_id>.steps[*].uses` は expression が使えない（使ってもコンテキストは無い）。
  actionlint v1.7.7 で実証: `context "inputs" is not allowed here. no context is available here`
- つまり composite action の ref は**リテラル固定**しかなく、「wire（reusable）の版本と
  tool（action）の版本」を呼び出し側の 1 ピンで同期できない。固定 `@release-v1` のままだと
  konpetolin のコードが進んでも CI は古い生成器を実行し続ける（EOF 修正の実際の問題）
- `actions/checkout` の `with.ref` は `inputs` を使える（公式許可表に `inputs` あり）ので、
  **checkout で tool ツリーを呼び出し側ピンと同じ ref から取り、host を直呼び**する形にした。
  副次効果: `uses:` リテラルが 1 本減り、pin 対象が「konpetolin の Release タグ 1 個」に収束
- 教訓: **仕様は推測せず actionlint/公式許可表で確かめてから本番配線に置く**
  （今回これを怠れば「全リポの全リリースが壊れる」変更をそのまま merge するところだった）

### 11-9. 実施記録 — ピンを固定 Release タグへ切替 + tool-ref 実描画 + EOF 正規化（2027-01-02・ブランチ `feat/issue-17-dom-append-select`）

CH-1 の計画中ステップ「抜本策=修正済タグへのピン切替」をここで実施。v0.5.0 の bump commit が
また `BuildInfo.kt` に EOF 空行を再導入したことが引き金。

**根本原因（実測）**: konpetolin 自身の caller は `uses: …@release-v1` + `tool-ref` 未描画
（reusable 既定の legacy `release-v1`）。`release-v1` タグ（918110a 固定・P13 当時）の
`buildInfoSource()` テンプレは raw 文字列の `}` の後に空行を含んでいて、`trimIndent()` が
それを残すため生成物末尾が `}\n\n` になり → bump ごとに EOF 空行が復活していた。
main / v0.5.0 のツリーのテンプレは修正済（9cfd215 系）だが、ピンが動かない限り CI は
旧生成器を実行し続ける（§11-8 の予言どおり）。

**実施 3 点**:

1. **生成器ハードニング**（release-gradle）: `buildInfoSource()` の末尾を
   `.trimEnd() + "\n"` の正規化に変更 — テンプレに再び空行が混入しても EOF 空行は出ない。
   回帰テスト: `BuildInfoSourceTest` に末尾 1 改行のみ（`}\n` の後に空行なし）を検査する 1 件
2. **テンプレ実描画**（release-gradle）: `caller-release.yml.tmpl` の `with:` に
   `tool-ref: "{{konpetolinRef}}"` を追加（§11-4 の原則「reusable ピンと同値」の配線漏れを塞ぐ）。
   reusable workflow の `tool-ref` 既定 `release-v1` は legacy callers 互換のため温存。
   テンプレ変更は**ピンを上げて再生成した caller から**効く（他リポの committed yml は無変更・
   `releaseYmlCheck` は CI 配線無いので誤検知なし）
3. **konpetolin 自身のピン切替**: `konpetolin-release.yml` の `konpetolinRef:
   release-v1 → v0.5.0`（修正済テンプレを含む最も新しい Release タグ）。
   `releaseYmlRender` で `release.yml` 再生成（`@v0.5.0` + `tool-ref: "v0.5.0"` の 2 行になる）

**ゲート**: `./gradlew -p release-gradle build` 緑（新テスト含む）/ `releaseYmlRender`→
`releaseYmlCheck` diff ゼロ / ルート `build` 緑。**実機観察点**: この PR マージ後の次回 bump
（v0.5.1）が `chore(release): v* [skip ci]` に EOF 空行を**入れない**こと。

**やらないこと**: `release-v1` タグ自体の張り直し（公開済み ref の書き換えは禁止・§4）。
legacy タグは不変のまま残す（§11-5）。
