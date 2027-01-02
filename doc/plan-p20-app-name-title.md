# plan: P20 PWA アプリ名・ページタイトルの gradle プロパティ化（2027-01-02 起票→着手）

要望: PWA のアプリ名（manifest `name`/`short_name`）と web ページタイトル（`<title>`）を
gradle プロパティで指定できるようにする。現状は両方とも各アプリの
`index.html` / `manifest.webmanifest` にハードコードで、gradle から渡す経路が無い（2027-01-02 調査）。

置き所は **`app.konpetolin.pwa` プラグイン（`pwa-gradle/`）への project property 追加**。
ユーザー確認済の決定:

- manifest を持つのは KM/KP の 2 本だけで、2 本とも pwa プラグイン適用済み → 新プラグイン・新ビルドは作らない。
  **プレゼン（embed・manifest 無し）は射程外**
- **`name` 1 本で `<title>` + manifest `name` を駆動**（3 アプリとも title=name。
  title 単独 property は作らない。分けたくなったらそのとき足す）
- iOS ホーム画面のラベルは `<title>` から取られる（`apple-mobile-web-app-title` meta は無い）ため、
  `name` 1 本で manifest・ブラウザタブ・iOS ラベルがそろう

## 1. 目的と方針

### プロパティ（icon プラグインと同じ作法・`name` が無ければ完全無動作）

```properties
konpetolin.pwa.name=Konpetomoide    # 必須（設定時のみ）。manifest name + <title> を書き換える
konpetolin.pwa.short-name=konpe     # 任意。manifest short_name。省略時 name に追随
konpetolin.pwa.name.dist=build/devDist          # 任意。カンマ区切り。**追加** dist（既定の distDir に足される）
konpetolin.pwa.name.tasks=syncDevDist           # 任意。追加 dist を組むタスク名（finalizer 結線のかさ増し）
```

- 既定の焼き先は `konpetolinPwa.distDir`（本番 dist）。`name.dist` はそこに**追加**される
  （KM の dev dist `build/devDist` が主な用途。アイコンの `konpetolin.icon.dist` 複数指定の前例に従う）
- `name` 指定時に `distDir` 未設定ならビルド失敗（黙って名前なしを配らない）。
  `index.html` / `manifest.webmanifest`（ファイル名固定・両アプリ実測の正書）が焼き先に無いのも失敗

### 焼き位置: `generateServiceWorker` のハッシュ走査の直前（順序の構造保証）

- `bake()` の冒頭（sw-client 同梱の後・dist ハッシュ走査の前）で `bakeNames(distDir)` を呼ぶ。
  **ハッシュが見る dist は常に名前を焼いた後** — `mustRunAfter` を増やさず順序が決まる。
  Sync で dist が張り替わって `generateServiceWorker` 単独で再走しても名前は必ず焼き戻る
- 追加 dist（devDist など、SW を焼かない流路）用にタスク `bakeKonpetolinNames` を 1 本置き、
  `syncDist`/`wasmJsBrowserDistribution` + `name.tasks` の finalizer として結ぶ（icon と同じ手）。
  書き換えは冪等なので本番 dist で二重に走っても無害（bytes 変化なし）

### 書き換えはバイトレベル置換・該当 1 箇店でないと赤

- 純ロジック `NameBake`（`pwa-gradle` 内・テスト可能に分離）:
  - タイトル: `<title>([^<]*)</title>` が**ちょうど 1 箇所**のファイルだけ置換（0・2 箇所以上は赤）
  - manifest: `"name"` / `"short_name"` の文字列値をキーごと置換。`short-name` 指定時に
    `short_name` キーが無ければ赤（両アプリに有るキーなので挿入はしない・YAGNI）
- **名前の検証**（信頼境界・JSON/HTML を書く前に）: `"` `<` `>` `&` を含む名前はビルド失敗。
  改行・空白のみの名前も失敗
- JSON ライブラリ・HTML パーサは引かない（kotlin-dsl ビルドは gradleApi + 組込み kotlin のみ・
  置換 1 箇所制限が実質の検査になる）

## 2. 手順

1. `pwa-gradle`: `NameBake.kt`（純ロジック）＋ jvmTest（`icon-gradle` の
   `testImplementation(kotlin("test"))` 配線を踏襲）。テスト: 1 箇所置換/0 箇所赤/複数箇所赤/
   `short_name` 欠落赤/名前検証/冪等（2 回焼いて同一 bytes）
2. `KonpetolinPwaPlugin`: property 読み（`name` 無で early return）→ `bake()` 冒頭に `bakeNames` →
   `bakeKonpetolinNames` タスク登録と finalizer 結線（`afterEvaluate`・型判定なし）
3. ゲート: `./gradlew -p pwa-gradle build --write-locks`（test 配線追加のロック再生成を含む）→ 緑、
   → ルート `./gradlew build`（spotless が pwa-gradle src も洗う）。**新外部依存ゼロ**
4. ドキュメント: プラグイン KDoc + agents.md「PWA の殻」に property 使用例を追記
5. アプリ結線（移行の約束 D-U3: **KP → 実機 → KM** の順・各リポジトリでブランチ PR）:
   - Konpainter `gradle.properties`: `konpetolin.pwa.name=Konpainter`（既定 dist 1 本）
   - Konpetomoide `gradle.properties`: `name=Konpetomoide` / `short-name=konpe` /
     `name.dist=build/devDist` / `name.tasks=syncDevDist`
   - **原値そのままの焼き込みで dist がバイト不変であること**が振る舞い非変更の証明
   - ドッグフード: テスト名（例「テストペイント」）に一時変更 → タブタイトル・iOS ホーム画面ラベル・
     manifest name へ反映し SW バージョンが動くことを実機目視 → 原値へ戻す

## 3. 完了条件

- `pwa-gradle` 単体ビルド緑（新テスト含む）・ルート `build` 緑
- ローカル実証: ダミー dist で `name` 指定時だけ書き換わり、`<title>` 欠落・manifest 不在は赤
- KP → KM の順で原値結線の実ビルド緑（dist バイト不変）＋テスト名での実機目視
- ✅ はユーザー実機確認 OK を受けてから

## 4. リスク

- **既定 dist 既定値の解決タイミング**: `konpetolinPwa.distDir` はアプリが extension で後設定。
  Property そのまま doLast で解決する（設定キャッシュの教訓 B-1 系を踏襲・Project を掴まない）
- **manifest ファイル名固定**: `manifest.webmanifest` 正書以外（`manifest.json` 等）は未対応。
  両アプリ実測に合わせる。将来必要ならそのとき参照解決する
- **タスク結線の includeBuild 跨ぎ**: 型判定禁止（icon 実測教訓）。finalizer + nio で結ぶ
- 読む側は includeBuild 配給なので publish 不要・`--refresh-dependencies` 再ビルドで取り込む。
  `pwa-gradle/gradle.lockfile` の漂移はコミットに含める

## 5. 知見の行き先

- 名前焼きの契約自体はプラグイン KDoc と agents.md に書く（kb 新設不要の見込み）。
  実測の落とし穴が出たら `doc/kb-pwa-shell.md` に §追記（出典 P20）
