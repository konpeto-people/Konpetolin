package app.konpetolin.image

/*
 * 画像メタデータ（EXIF）の読み書き public API（P17・Issue #13）。
 *
 * **純 Kotlin・橋不要**: 入出力は `ByteArray` なので、wasm 側は `js.readBlobBytes`/
 * `js.toBlob`（既存の橋）だけで取り込み〜書き出しが完結する。ブラウザは EXIF を
 * テキストとして渡さない（`createImageBitmap` は向きを適用するだけ・`canvas.toBlob`
 * はメタデータを載せない）ため、読むのも書くのもバイト操作が唯一の道 ―― そこを
 * ここが引き受ける（「向きはブラウザ委譲」は不変・plan §0）。
 *
 * **形式判定は先頭 magic のみ**（WebKit は `blob.type` で嘘をつく: iOS Safari 26
 * 実測の「type は avif・中身 PNG」。実測教訓は `doc/kb-wasm-bridge.md` 側と同じ実体）。
 *
 * 対象外（限界・plan §5）: HEIF/AVIF への**書き込み**（マルチプレクザ再実装級の重さ）、
 * 逆ジオコード、XMP/PNG `tEXt`、Orientation（向きの適用はブラウザに委譲）。
 */

/**
 * ここで扱う EXIF の範囲（撮影日時と座標のみ）。
 *
 * @param dateTimeOriginal EXIF ASCII 原文（"YYYY:MM:DD HH:MM:SS"）。**タイムゾーンの
 *   意味は持たせない**（EXIF が元々ローカル時刻で、読み手間の正規化はアプリ側の判断）
 * @param latitude 北緯 + / 南緯 − の 1 角法（度）。RATIONAL⇄Double の往復誤差は 1e-4 度以内
 * @param longitude 東経 + / 西経 − の 1 角法（度）
 */
data class ExifMeta(
    val dateTimeOriginal: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/** 画像バイト列の形式（**先頭 magic だけで**判定した結果） */
internal enum class ImageFormat {
    PNG,
    JPEG,
    HEIF,
}

/** PNG シグネチャ 8 バイト（唯一ソース。`PngExif.kt` の walk 開始位置とも共用） */
internal val PNG_MAGIC = listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

/** JPEG の SOI マーカー（唯一ソース。`JpegExif.kt` の walk 入口とも共用） */
internal val JPEG_MAGIC = listOf(0xFF, 0xD8)

/**
 * 先頭が ISO-BMFF の印（4 文字目から `ftyp`）か。読み射程は HEIF/AVIF。
 *
 * @receiver 画像バイト列（未検証の生バイト可。12 バイト未満は false）
 */
internal val ByteArray.isBmff: Boolean
    get() = size >= 12 && ascii4(4) == "ftyp"

/** 先頭 magic による形式判定（`injectExif` の分岐と `parseExif` の dispatch 共通） */
internal fun imageFormatOf(
    bytes: ByteArray,
): ImageFormat? =
    when {
        bytes.startsWithBytes(PNG_MAGIC) -> ImageFormat.PNG
        bytes.startsWithBytes(JPEG_MAGIC) -> ImageFormat.JPEG
        bytes.isBmff -> ImageFormat.HEIF
        else -> null
    }

/**
 * 画像バイト列（JPEG / PNG / HEIF・AVIF）から撮影日時と GPS を読む。
 *
 * @return **非対応形式・EXIF 無し・壊れたバイトは全部 null**（例外は外に出さない）。
 *   写真アプリの取り込み側は「null=撮影情報なし」として黙って続行できる形
 */
fun parseExif(
    bytes: ByteArray,
): ExifMeta? =
    runCatching {
        when (imageFormatOf(bytes)) {
            ImageFormat.PNG -> findPngExifTiff(bytes)
            ImageFormat.JPEG -> findJpegExifTiff(bytes)
            ImageFormat.HEIF -> findHeifExifTiff(bytes)
            null -> null
        }
    }.fold(
        onSuccess = { tiff -> tiff?.let(::parseTiffExif) },
        // 入口でも境界検査はしているが、想定外のバイト列で例外が漏れたら
        // 「読めない」に丸める（契約=壊れは null・KDoc 明記済）
        onFailure = { null },
    )

/**
 * 注入用の最小 EXIF TIFF を作る（公開 API は little-endian 固定）。
 *
 * サームネイル・Software・**Orientation は載せない**（canvas 由来出力への
 * Orientation 注入は二重適用バグになる・plan §0）。
 *
 * @return 書く内容が 1 つも無ければ null（日時・座標なしの空 meta）
 */
fun buildExif(
    meta: ExifMeta,
): ByteArray? =
    buildTiff(meta, bigEndian = false)

/**
 * 画像バイト列へ EXIF を注入する（**書き対応は PNG / JPEG のみ**）。
 *
 * - PNG: IHDR の直後に `eXIf` chunk（CRC32 付き・既存 `eXIf` は除去して 1 個に）
 * - JPEG: SOI の直後に APP1 `Exif\0\0`（既存 APP1 は先に除去。scan が破損で
 *   途切れた場合のみ旧 APP1 が残ることがある＝first-wins リーダでは新版が勝つ）
 * - HEIF/AVIF: 書き対象外（plan §5）→ null。呼び出し側は「EXIF を載せるページだけ
 *   AVIF を諦め PNG に落とす」で回避する（KM #25 側の設計）
 *
 * @return 対応形式でなければ null。`meta` に書く内容が無ければ**入力そのまま**を返す
 */
fun injectExif(
    bytes: ByteArray,
    meta: ExifMeta,
): ByteArray? {
    val tiff = buildExif(meta) ?: return bytes
    return when (imageFormatOf(bytes)) {
        ImageFormat.PNG -> injectPngExif(bytes, tiff)
        ImageFormat.JPEG -> injectJpegExif(bytes, tiff)
        ImageFormat.HEIF, null -> null
    }
}
