package app.konpetolin.ui

/*
 * 色パレット（お気に入り + 最近使った）の純ロジック（P15・`doc/plan-p15-unified-color-ui.md`）。
 *
 * Konpainter の PAL-1 純ロジック（`ColorPalette.kt`）を正書に昇格し、Konpetomoide の色シートと
 * 1 本に揃える。色は **0xAARRGGBB の `Long`**（D-P15c。RGBA packing を使うアプリは境界で変換して
 * ここへ渡す）。**alpha 0 =「無し / 消しゴム」**は両アプリの共通規則で、 favorites / recents に
 * **記録しない**（D-P15f）。
 *
 * localStorage のエンコードは読める人が要るだけの CSV（8 桁 16 進 RGBA 順・カンマ区切り）。
 * **KP の disk 上の既存形式をそのまま保つ** — アップグレードで既存のお気に入り/履歴を
 * 引っ越しなしで読ませるため、フォーマットはテストで固定している（ponytail: JSON パーサを載せない）。
 * ストレージキーと読み書きのタイミングはアプリ所有（ここでは純粋な符号化だけ）。
 */

/** 最近使った色の上限（超えた側=最古を落とす・D-PAL1 継承）。 */
const val RECENT_COLORS_MAX: Int = 8

/** お気に入りの上限（超えたら最古の追加を落とす・D-PAL1 継承）。 */
const val FAVORITE_COLORS_MAX: Int = 12

/**
 * 色パレット（お気に入り + 最近使った）。
 *
 * @property favorites お気に入り（追加順・先頭が最古。chip はこの順で並ぶ）
 * @property recents 最近使った（新しい順・先頭が直近の確定色）
 */
data class ColorPalette(
    val favorites: List<Long> = emptyList(),
    val recents: List<Long> = emptyList(),
)

/**
 * 「塗る色」か（=「無し / 消しゴム」ではないか）。
 *
 * alpha 0 は KM のテキスト敷き「無し」（`COLOR_NONE`）と KP の消しゴムが同値になる共通規則（D-P15f）。
 *
 * @receiver 0xAARRGGBB 相当の `Long`（負値は下位 32 bit に寄せてから読む）
 * @return alpha > 0 なら true
 */
val Long.hasColorFill: Boolean
    get() = (this and 0xFFFF_FFFFL) ushr 24 != 0L

/**
 * 確定色 1 件ぶんを最近使ったに記録したパレットを返す。
 *
 * 先頭へ挿入し重複は古い方を捨てる（常に 1 色 1 席）。**alpha 0 は記録しない** —
 * プレビュー（live 適用）中ではなく**確定時にだけ呼ぶ**こと（キャンセル色で汚れない・D-P15d）。
 *
 * @receiver 現在のパレット
 * @param color 確定した色（0xAARRGGBB）
 * @return 更新後のパレット
 */
fun ColorPalette.withRecent(color: Long): ColorPalette {
    if (!color.hasColorFill) return this
    return copy(recents = (listOf(color) + recents.filterNot { it == color }).take(RECENT_COLORS_MAX))
}

/**
 * 色のお気に入り登録 / 解除を切り替えたパレットを返す（☆ / ★ トグル）。
 *
 * 追加は末尾（先頭が最古 = いちばん最初に捨てる席）。**alpha 0 は登録しない**。
 *
 * @receiver 現在のパレット
 * @param color 対象の色（0xAARRGGBB）
 * @return 更新後のパレット
 */
fun ColorPalette.withFavoriteToggled(color: Long): ColorPalette {
    if (!color.hasColorFill) return this
    if (color in favorites) return copy(favorites = favorites.filterNot { it == color })
    return copy(favorites = (favorites + color).takeLast(FAVORITE_COLORS_MAX))
}

/**
 * 色の並びを localStorage 用の CSV へ符号化する。
 *
 * 1 色 = **RGBA 順の 8 桁 16 進**（`0xFF172126` → `172126ff`）。これは Konpainter が
 * disk に置いている既存形式そのもの（KP の移行をゼロにするため不変・テストで固定）。
 *
 * @param colors 並べたい色（並び順は保存順のまま・0xAARRGGBB）
 * @return カンマ区切り文字列（空リストは空文字）
 */
fun encodePaletteCsv(colors: List<Long>): String =
    colors.joinToString(",") { argb ->
        val unsigned = argb and 0xFFFF_FFFFL
        val rgb = unsigned and 0xFF_FFFFL
        val alpha = unsigned ushr 24
        ((rgb shl 8) or alpha).toUInt().toString(16).padStart(8, '0')
    }

/**
 * CSV を読んで色の並びに戻す。
 *
 * 読めない項目は捨てる（壊れた設定でアプリを落ちさせない — PAL-2 からの契約）。重複は除去し
 * 並び順は保つ。読めなかった項目は例外ではなく**生トークンのまま** [onGarbage] に渡す
 * （失敗は全部同じ `NumberFormatException` なので、診断に要るのは元の文字列のほう）。
 * ゼロ除算のような事故ではなく「壊れを検知するフック」なので、既定は何もしない。
 *
 * @param raw localStorage から読んだ文字列（未登録は null）
 * @param onGarbage 読めなかった項目があったとき**最後に 1 回**呼ぶ（正常時は非発火）。
 *                  カンマだけの空項目は「壊れ」でなく余白なので数えない
 * @return 復元できた色（0xAARRGGBB）
 */
fun decodePaletteCsv(
    raw: String?,
    onGarbage: (List<String>) -> Unit = {},
): List<Long> {
    if (raw.isNullOrEmpty()) return emptyList()
    val seen = LinkedHashSet<Long>()
    val garbage = mutableListOf<String>()
    raw.split(',').forEach { token ->
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return@forEach
        runCatching { trimmed.toUInt(16) }
            .onSuccess { rgba -> seen.add(rgba.rgbaPackingToArgb()) }
            .onFailure { garbage.add(token) }
    }
    if (garbage.isNotEmpty()) onGarbage(garbage)
    return seen.toList()
}

/**
 * CSV の 1 項目（RGBA 順 8 桁 16 進）を 0xAARRGGBB へ組み替える。
 *
 * disk 値は `0xRRGGBBAA` の並び。チャンネルを摘み替えて **A を最上位**へ移す
 * （摘み替え漏れは恒等変換になって静かに壊れるため、CSV 往復テストで固定している）。
 *
 * @receiver disk フォーマットの値（`0xRRGGBBAA` の形）
 * @return 0xAARRGGBB
 */
private fun UInt.rgbaPackingToArgb(): Long {
    val red = this shr 24
    val green = (this shr 16) and 0xFFu
    val blue = (this shr 8) and 0xFFu
    val alpha = this and 0xFFu
    return (alpha.toLong() shl 24) or (red.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong()
}
