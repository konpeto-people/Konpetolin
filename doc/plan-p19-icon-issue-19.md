# plan: P19 app.konpetolin.icon 改善（Issue #19・2027-01-02 起票→着手）

出典: konpeto-people/Konpetolin#19（Konpetomoide アイコン差し替え作業 2027-01-02 で出た挙動）。
対象は `icon-gradle/`（`app.konpetolin.icon`・P13 app-icon のプラグイン）のみ。
対応範囲はユーザー確認済: **① dist 複数指定 ② 出力残骸の混入防止 ③ EXIF Orientation 適用** の 3 個とも。

## 1. 目的と方針

### ① `konpetolin.icon.dist` の複数指定（dev dist へ焼けない）

- 書式を `,` 区切りの複数指定へ拡張（例 `konpetolin.icon.dist=app/dist,build/devDist`）。
  設定された**全 dist へ同じ生成セットを焼く**方針。Issue が言う「タスク→dist マッピング」は
  やらない（finalizer 結線は既存の `konpetolin.icon.tasks` で各 dist タスクに既に付けられるため、
  マッピングの書式を増やす見返りが無い・Issue 本文も「全 dist へ同じ 3 枚でも吸収できる」）。
- 空指定は従来どおりビルド失敗（メッセージは複数指定を案内する形へ更新）。

### ② 実験残骸の dist 混入防止（出力ディレクトリが空にされない）

二重に塞ぐ（Issue の「ほしい形」両方を入れる。いずれも小修正）:

- **描画前に outRoot（`build/konpetolin/icon/`）を削除**してから書き直す
  （`generateKonpetolinIcon` のアクション冒頭。`files` 仕様変前の残骸が生き残らない）
- **`installKonpetolinIcons` は `files` 仕様 names のコピーに限定**（従来は outRoot 全コピー）。
  生成直後で無く UP-TO-DATE 再実行でも、仕様に無いファイルが dist へ渡らない。
  仕様が無い名前は dist 側に残っても「プラグインが足さない」＝混入源を断つ

### ③ EXIF Orientation を読んで回転適用（参考項目→ユーザー同意で採用）

- 純 Kotlin で **JPEG APP1 / PNG eXIf チャンクの Orientation タグ (0x0112)** を読む
  （追加依存なし・ImageIO は orientation を無視するため自前。`ExifOrientation.kt` 新設）。
  非対応・無し・壊れは `null`（失敗でビルドを落とさない・P17 と同じ作法）。
- 読めたら **描画（センター クリップ）前**に 8 パターンの回転/反転をピクセル写像で適用
  （`getRGB`/`setRGB` の IntArray 写像。Graphics2D 補間不要で可逆）。向き適用後の寸法で
  `IconNorm.squareSide` を通す（短い辺下限の判定も正しい向きで走る）。
- 委譲境界との整合: P17 の「注入 EXIF に Orientation を焼かない」（`doc/kb-geom-gesture.md` §2・
  `doc/plan-p17-exif-meta.md` §0）とは**逆方向**（ここでは読む・向ける）で衝突しない。

## 2. 手順

1. `IconNorm.parseDists(spec)` 純ロジック追加（trim・空要素除去・重複除去）＋ jvm テスト
2. `ExifOrientation.kt`: `parseOrientation(bytes): Int?` と `applyOrientation(src, code): BufferedImage`
   ＋ テスト（合成 EXIF バイトで endianness/欠損/壊れ、8 パターンの四隅写像）
3. `KonpetolinIconPlugin`: dist リスト化（install で全 dist へコピー）、generate アクション冒頭で
   outRoot 削除、install を仕様 names 限定コピーへ、`renderIcons` をバイト読み→orientation 適用へ
4. KDoc / AGENTS.md の使い方行 / plan-p13 の参照を現状仕様に合わせて更新
5. ゲート: `./gradlew -p icon-gradle build` → ルート `./gradlew build`（spotless が icon-gradle src も洗う）

## 3. 完了条件

- `icon-gradle` 単体ビルド緑（新テスト含む）・ルート `build` 緑
- 挙動の的確認（ローカル実証で可）:
  - dist 2 個指定で両方へ 3 枚ずつ焼ける
  - `files` 仕様を変えて再ビルドすると outRoot・dist 両方から旧仕様の残骸が消える/増えない
  - EXIF Orientation=6 の JPEG 元画像が回転適用されて焼ける（合成 JPEG でテスト・実写任意）
- ✅ はユーザー実機（Konpetomoide dev dist 目視）確認後にする

## 4. リスク

- **EXIF パースの網**: APP1 にサムネイル IFD1 が続く実写画像で IFD0 を正しく読む（テストで
  サムネイル入り構造も作る）。TIFF リトル/ビッグ両 endianness。PNG eXIf は稀なので読み取れたら
  効かせる程度（非対応でも null で無害）
- **dist 複数指定のログ・失敗意味**: 1 個目の dist が読めても 2 個目が書けないとコピー途中停止に
  なる（mkdirs 失敗は例外で落ちる＝仕様として可。途中で片方だけ焼ける状態はビルド失敗として可視）
- **残骸削除の副作用**: outRoot を plugin 専用ディレクトリとみなす（`build/konpetolin/icon/` を
  他所が書く運用は無い前提）。dist 側からのファイル削除はしない（プラグインは足すだけ、従来不変）
- 新依存ゼロなので **lockfile 漂移なし**。読む側（KM/KP/プレゼン）は `--refresh-dependencies`
  再ビルドで取り込み（バージョンは上げない・2026-12-30 決定）

## 5. 知見の行き先

- EXIF Orientation 読取りの実測教訓（あれば）: `doc/kb-exif-image-meta.md` に §追記（出典 P19）
- dist 複数指定の契約自体はプラグイン KDoc と AGENTS.md に書く（kb を新設しない）
