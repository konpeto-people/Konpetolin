package app.konpetolin.icon

/**
 * アイコン正規化の純ロジック（描画を伴わない計算だけ・JVM/テスト両側から叩ける）。
 *
 * 「よしな」の規則はここに集約する: 元画像は**センター クリップの正方形**へ切り出し、
 * 指定サイズの PNG にリサンプリングする。切り出し元（正方形の一辺）が下限未満なら弾く。
 */
object IconNorm {
    /**
     * 切り出しを許す**正方形の一辺の下限 px**。apple-touch-icon の最小寸法（180）が根拠。
     * これ未満の元画像は「小さすぎ」としてビルドを落とす（拡大して誤魔化さない・決定③）。
     */
    const val MIN_SIDE: Int = 180

    /** KM/KP の既定出力（ファイル名と一辺 px）。`apple-touch-icon` は iOS ホーム画面用。
     *  web ページ icon のみにしたいアプリ（プレゼン）は `konpetolin.icon.files` で
     *  `icon-192.png:192,icon-512.png:512` のように指定する（flag を増やさない） */
    val DEFAULT_FILES: List<IconFile> = listOf(
        IconFile("apple-touch-icon.png", 180),
        IconFile("icon-192.png", 192),
        IconFile("icon-512.png", 512),
    )

    /**
     * 元画像から切り出す正方形の左上位置と一辺を求める（**センター クリップ**）。
     *
     * 縦横比が「若干」違うも「大きく」違うも同じ規則で吸収する（短い辺を幅/高さとし、余りを中央で捨てる）。
     *
     * @param srcW 元画像の幅 px
     * @param srcH 元画像の高さ px
     * @return 切り出し正方形の一辺 px（元画像の短い辺）
     * @throws IllegalArgumentException 短い辺が [MIN_SIDE] 未満（呼び出し側はビルド失敗メッセージへ変換する）
     */
    fun squareSide(
        srcW: Int,
        srcH: Int,
    ): Int {
        val side = minOf(srcW, srcH)
        require(side >= MIN_SIDE) {
            "画像が小さすぎます（短い辺 ${side}px < ${MIN_SIDE}px）。" +
                "アイコンの元画像は短い辺 ${MIN_SIDE}px 以上にしてください"
        }
        return side
    }

    /** [squareSide] の切り出し正方形の左上 x（中央配置）。 */
    fun cropX(
        srcW: Int,
        side: Int,
    ): Int =
        (srcW - side) / 2

    /** [squareSide] の切り出し正方形の左上 y（中央配置）。 */
    fun cropY(
        srcH: Int,
        side: Int,
    ): Int =
        (srcH - side) / 2

    /**
     * カンマ区切り一覧プロパティの読み方共通部（trim・空要素除去まで。重複はここで削らない）。
     *
     * `konpetolin.icon.dist` / `konpetolin.icon.tasks` など「`,` 区切りの素朴な一覧」の共通文法。
     * 要素ごとの意味解釈（dist の重複除去・タスク名の集合化など）は呼び出し側の責務。
     *
     * @param spec プロパティ生の値。空白のみの/null は空一覧
     * @return 要素の一覧（trim・空要素除去済み。出現順と重複は保つ）
     */
    fun parseList(spec: String?): List<String> =
        spec.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * `konpetolin.icon.dist` プロパティの値を解析する（**カンマ区切りで dist 複数指定**・Issue #19-①）。
     *
     * 書式は `,` 区切りの dist ディレクトリ（例 `app/dist,build/devDist`）。相対の解釈
     * （プロジェクトディレクトリ基準）は呼び出し側（プラグイン）の責務。
     *
     * @param spec プロパティ生の値。空白のみの/null は空一覧（プラグイン側でビルド失敗に裁く）
     * @return dist パスの一覧（[parseList] 共通部に加え、重複は最初の 1 回だけ残す）
     */
    fun parseDists(spec: String?): List<String> =
        parseList(spec).distinct()

    /**
     * `konpetolin.icon.files` プロパティの値を解析する（既定仕様からの逸脱用・省略可）。
     *
     * 書式は `,` 区切りの `<ファイル名>:<一辺px>`（例 `apple-touch-icon.png:180,favicon-192.png:192`）。
     *
     * @param spec プロパティ生の値。空白のみの/null は [DEFAULT_FILES] を返す
     * @return 出力仕様の一覧
     * @throws IllegalArgumentException 書式違反、または px が [MIN_SIDE] 未満（拡大でしか埋められないため）
     */
    fun parseFiles(spec: String?): List<IconFile> {
        if (spec.isNullOrBlank()) return DEFAULT_FILES
        return spec.split(',').map { item ->
            val name = item.substringBeforeLast(':', "").trim()
            val pxText = item.substringAfterLast(':', "").trim()
            val px = pxText.toIntOrNull()
            require(name.isNotEmpty() && px != null && px in MIN_SIDE..1024) {
                "konpetolin.icon.files の書式が不正です（`名前:px` の , 区切り・px は ${MIN_SIDE}..1024）: `$item`"
            }
            IconFile(name, px)
        }
    }
}

/**
 * 出力アイコン 1 件分の仕様（dist に置くファイル名と、正方形の一辺 px）。
 *
 * @property name dist 上のファイル名（例 `apple-touch-icon.png`）
 * @property px 出力する正方形の一辺 px（`px >= IconNorm.MIN_SIDE` を保証する）
 */
data class IconFile(
    val name: String,
    val px: Int,
)
