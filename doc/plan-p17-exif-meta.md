# plan: P17 EXIF バイト交換（読む・作る・注入する）— 純 Kotlin 画像メタデータ package（Issue #13・2027-01-01 起票）

動機は Konpetomoide issue #25（素材写真の撮影日時と場所を出力画像に反映したい）。
背景・仕様の出典は konpeto-people/Konpetolin#13（論点は 2027-01-01 議論で確定済、§0/§1 に写す）。

## 0. 「ブラウザ委譲」との関係（衝突しないことの記録）

- `doc/kb-geom-gesture.md` §2「EXIF（両側『ブラウザ委譲』が正）」が裁いているのは
  **デコード時の“向き適用”**のみ（実装実体: `DomGlue.kt` の `imageOrientation=from-image` と
  「デコードは向き適用済みで出る」）。
- 本タスクは **日時・GPS のメタデータのバイト読書き**。委譲先に口がそもそも無い
  （`createImageBitmap` は向きを適用するだけで日時を出さない／`canvas.toBlob` ＝
  `js.encodeBlob` はメタデータを一切載せない／JS の ExifReader 系も自前パース・Issue §2）。
  「ブラウザにできること委譲」の原則に対して**委譲先に存在しない機能**を新設する話で、反証ではない。
- 整合の細部: **注入する EXIF に Orientation を焼かない**。出力は canvas 由来でピクセルは
  すでに表示向きなので、Orientation を入れると二重適用バグになる。向きは委譲のまま。

## 1. 置き所と API 形（2027-01-01 議論で確定）

**`:konpetolin-dom` の新 package `app.konpetolin.image`（commonMain・純 Kotlin）**。
モジュール（`konpetolin-img` 等）は**切らない**:

- 新座標＋読む側 `libs.versions.toml` 変更＋audit の lockfiles 番人一覧の追加が不要
  （新モジュールはコストが見返りを得る「画像層だけ別リリース／重い依存」日が来ていない）
- dom の実態は「共用純数理（`reactive`/`geom`/`gesture`）＋ wasm 橋」の 2 層で、
  純ロジック package を並べるのは前例どおり。**橋 package `js` には何も足さない**
  （`readBlobBytes`/`toBlob` で入出力は完結。Issue §2 の「橋新規不要」）
- 約束適合: 純ロジック commonMain＋jvmTest 緑（D-12）／coroutines・serialization を引かない／
  アプリの型を知らない／壊れたバイトは例外でなく null（`runCatching` + `fold` の失敗ブランチ明示）

```kotlin
/** 扱うのは撮影日時（EXIF ASCII 原文・タイムゾーン意味なし）と WGS84 度表記の座標のみ */
data class ExifMeta(
    val dateTimeOriginal: String? = null,
    val latitude: Double? = null,   // 北 + / 南 −
    val longitude: Double? = null,  // 東 + / 西 −
)

fun parseExif(bytes: ByteArray): ExifMeta?           // 非対応形式・EXIF 無し・壊れは全部 null
fun buildExif(meta: ExifMeta): ByteArray?            // 最小 TIFF（little-endian）。書く内容が無ければ null
fun injectExif(bytes: ByteArray, meta: ExifMeta): ByteArray?  // magic 分岐 PNG/JPEG のみ。他形式 null
```

**形式判定は先頭 magic のみ**（WebKit は `blob.type` で嘘をつく — iOS Safari 26 実測の
「type は avif・中身 PNG」。`doc/kb-wasm-bridge.md` 側の教訓と同じ実体）。

## 2. 実装の内訳（ファイル=責務・全部 commonMain）

| ファイル | 責務 |
|---|---|
| `Exif.kt` | 公開 API＋magic 判定＋形式別ディスパッチ |
| `TiffParse.kt` | TIFF パーサー（心臓部・全形式共通）。IFD0 → ExifIFD ptr `0x8769` → DateTimeOriginal `0x9003`／GPS IFD ptr `0x8825` → `0x0001`–`0x0004`（Ref ASCII＋RATIONAL×3）。II/MM 両対応・型 SIZE で inline/offset 判別・範囲外は null |
| `TiffBuild.kt` | 最小 TIFF ビルダー（IFD0 に `0x8769`/`0x8825` ポインタのみ・ExifIFD は `0x9003` のみ・GPS IFD は Ref+RATIONAL。**サームネイル・Software・Orientation 不入り**）。endianness を引数に持つ（公開 API は LE 固定・BE はテスト経由） |
| `JpegExif.kt` | APP1 `Exif\0\0` の walk（マーカー境界・fill byte・standalone 0x01/D0–D9・SOS 以降読まず）・抽出／注入（SOI 直後挿入・既存 APP1 Exif は先に除去。scan 破損時は除去せず前面挿入だけ＝first-wins で新しいものが勝つ） |
| `PngExif.kt` | chunk walk で `eXIf` 探索（読み）／IHDR の後に `eXIf` 挿入（書き・既存 eXIf は除去して 1 個に）。CRC32 必須 |
| `HeifExif.kt` | ISO-BMFF walk（**読み専用**）: `ftyp` → `meta`(fullbox) → `iinf`(version 0/1/2・`infe` item_type=`Exif`) → `iloc`(version 0/1/2・**64bit largeness・extent 複数分割・construction_method 0=ファイル绝对/1=idat**) → payload 先頭 4B BE の offset indicator を飛ばして TIFF。brand ではなく構造で辿る（AVIF もほぼタダ） |
| `Crc32.kt` | table 引き CRC32（多項式 `0xEDB88320`・PNG/zlib 同型）。kotlin 共通に `java.util.zip.CRC32` が無い |
| `ByteBits.kt` | `ByteArray` 拡張の u8/u16/u32/ascii 読み＋`MutableList<Byte>` への BE/LE 書き込みヘルパー（internal） |

## 3. テスト計画（commonTest → jvmTest・D-12）

- **往復**: `buildExif → parseExif` 一致（LE/BE 両方）／JPEG・PNG コンテナへ注入→`parseExif` 往復
- **既知ベクタ**: CRC32(`"123456789"`) = `0xCBF43926`（合成 fixture に使う CRC の正しさを独立に固定）
- **壊れは null**: 短すぎる・magic 違い・IFD ポインタ範囲外・JPEG scan 破損 → 例外でなく null
- **GPS**: 南半球/西経の符号、RATIONAL⇄Double の往復誤差（`assertClose`・1e-4 度 ≒ 11m 許容）
- **注入の重複対策**: 2 回注入で後勝ち（parse が返すのは注入 meta）／PNG eXIf 1 個保証
- **HEIF**: 合成 BMFF fixture（largeness 64bit base・extent 2 分割・construction 0/1・
  offset indicator 非 0）をテスト内で組み立てて parse 往復
- **magic ルーティング**: 「type は avif・中身 PNG」想定の fixture（PNG バイト）で読み書きが通る／
  HEIF へ `injectExif` は null

## 4. 実機リファレンスゲート（CI なし・人間実行の実測記録）

手元に **exiftool 無し・PIL 無し（2027-01-01 実測）**。sips は有るが sips は EXIF を読まない/書かない。

1. 代替のリファレンスパーサ=macOS Spotlight インポータ `mdls`
   （`kMDItemContentCreationDate` / `kMDItemLatitude` / `kMDItemLongitude`）で、
   **注入済み JPEG の DateTimeOriginal/GPS 生存**を確認（仕様の正しさを第三者リーダで検証）
   → **2027-01-01 実測通った**。ただし素の `mdls` は EXIF インポータを走らせないので
   `mdimport -t -d3` を使う（手順と実測値は `doc/kb-exif-image-meta.md` §1）。
   sips で作った実 JPEG（183KB）へ注入→自前往復一致→macOS インポータが日時・GPS を読めた
2. 外部ツールが書いた EXIF 実ファイルの読み側検証は exiftool が必要 →
   不足なら**ユーザーに `brew install exiftool` の可否を確認**して行う（勝手に入れない）
   → **2027-01-01 解決**: exiftool 不要で通った。ユーザー提供の実写 HEIC（3.6 MB・
   iPhone burst/grid）を `parseExif` が読み、`mdimport -t -d3` と日時・GPS 一致。
   この実写で **`iloc` sizes の 2 バイト実写形**（仕様どおり 3 バイト形の次の分岐）が発覚し、
   両形トライ＋終端着地の厳密検査で修正（実測記録: `doc/kb-exif-image-meta.md` §4）
3. 実 HEIC は `sips -s format heic` で作れるが sips は EXIF を載せないため、
   HEIC 実ファイルゲートは 2 の exiftool 導入が決まってから（合成 fixture だけで着手する）

## 5. 対象外（限界として明記・KDoc にも書く）

- **HEIF/AVIF への書き込み**: 既存 meta への item 追記は `iinf`/`iloc` 再配線と
  `stco`/`co64` 絶対オフセット全数の書き換えが要り、ISOBMFF マルチプレクザの再実装。
  アプリの出力は canvas 由来の PNG/JPEG なので書く用務が無い。アプリ側は
  「EXIF を載せるページだけ AVIF を諦め PNG に落とす」で回避予定（KM #25 側）
- **逆ジオコード**（座標→地名）: ネットワーク依存。座標のまま扱う
- PNG `tEXt` / XMP / Orientation / DateTimeDigitized 以外の日時

## 6. 配給と消費者

- 新モジュールなし＝lockfiles 一覧不変・新依存なし。`./gradlew build` 緑後に
  `publishToMavenLocal`（0.4.1 まま上書き・同じバージョン上書き運用）
- 消費者=Konpetomoide issue #25（別セッション・アプリ側 UI はアプリのドメインで本タスク外）

## 7. リスク

- **HEIF walk は合成 fixture が「仕様の自己整合」しか証明しない** → 最終審は実写 HEIC
  （§4-2 で exiftool が決まった日に実ファイル通過を追記。それまで 🚧 の実機待ちに含める）
- **JPEG scan 破損時の重複 APP1 残留**: 保守的に「除去せず前面挿入」を選ぶため古い APP1 が
  残ることがある。first-wins リーダでは新版が勝つ（KDoc 明記）
- **mdls は Spotlight 経由の間接検証**で EXIF 妥当性チェッカではない（§4-2 で本格化）

## 8. ゲート

- `./gradlew build` 緑（spotless + jvmTest・`konpetolin-dom` の新規テスト含む）
- §4-1 の注入→mdls 読返し実測を本 plan に追記
- KM #25 での実機（別セッション）で ✅

## 9. 実施記録（2027-01-01・実装 + 自動ゲート緑、**ユーザー確認待ち**）

- 本番 8 ファイル（`Exif.kt`/`TiffParse.kt`/`TiffBuild.kt`/`JpegExif.kt`/`PngExif.kt`/
  `HeifExif.kt`/`Crc32.kt`/`ByteBits.kt`）＋テスト 3 ファイル 26 件（jvm 緑）＋fixture ビルダー
- 実装バグ 3 を再現テスト付きで修正（LE u32 語順・APP1 payload 境界・`iinf` 子箱起点）→ 教訓化:
  `doc/kb-exif-image-meta.md` §2
- §4-1 実機リファレンスゲート通過（`mdimport -t -d3`・kb §1 実測値）
- **§4-2 実写 HEIC 最終審通過**（ユーザー提供実写・exiftool 不要）: burst/grid・mdat largeness・
  construction 0 で読取成功→`mdimport` と突合一致。発覚した `iloc` 2 バイト実写形を両形対応に修正し、
  合成 fixture にも両形のテストを追加（HeifExifTest 7 件）→ kb §4
- 同 PR に既知の bump 反復赤修正を先行コミット（`BuildInfo.kt` EOF 空行・CH-1 既知の再発）
- 残=KM #25 実機（§8）のみ
