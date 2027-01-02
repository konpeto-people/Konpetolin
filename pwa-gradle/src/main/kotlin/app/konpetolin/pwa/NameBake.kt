package app.konpetolin.pwa

/**
 * アプリ名・ページタイトル焼きの純ロジック（P20・`doc/plan-p20-app-name-title.md`）。
 *
 * dist の `index.html` / `manifest.webmanifest` を**バイトレベルの 1 箇所置換**で書き換える。
 * JSON ライブラリ・HTML パーサは引かない（kotlin-dsl ビルドは gradleApi + 組込み kotlin のみ）。
 * 「ちょうど 1 箇所」条件が実質の検査で、黙って名前なしを配らないための番人。
 */
object NameBake {
    /** `<title>…</title>`（置換は「ちょうど 1 箇所」条件を満たした範囲を直接書く）。 */
    private val TITLE = Regex("<title>[^<]*</title>")

    /** manifest の文字列値キー（`"name": "…"`。値内のエスケープは検証で禁止するため単純形）。 */
    private fun jsonKey(key: String) =
        Regex("\"$key\"\\s*:\\s*\"[^\"]*\"")

    /**
     * 名前として安全な文字列か（JSON/HTML に素で埋めるための信頼境界検査）。
     *
     * @param name `konpetolin.pwa.name` / `short-name` の値
     * @param label エラーメッセージ用のプロパティ名
     * @return 検証済み name（そのまま）
     * @throws IllegalArgumentException 空白のみ、または JSON/HTML を壊す文字を含むとき
     */
    fun requireSafeName(name: String, label: String): String {
        val t = name.trim()
        require(t.isNotEmpty()) { "$label は空白のみの指定です" }
        require(t == name) { "$label は前後の空白を除いて指定してください: <$name>" }
        val bad = t.firstOrNull { it == '"' || it == '<' || it == '>' || it == '&' || it == '\n' || it == '\r' }
        require(bad == null) { "$label に使えない文字（$bad）が含まれます: <$name>（\" < > & と改行は不可）" }
        return t
    }

    /**
     * `index.html` の `<title>` を [name] へ書き換える。
     *
     * @param html dist の index.html 全文
     * @param name 検証済みのアプリ名
     * @return 書き換え後全文（冪等・同じ name で再適用すると同一）
     * @throws IllegalArgumentException `<title>` が 0 箇所または 2 箇所以上のとき
     */
    fun bakeTitle(html: String, name: String): String =
        replaceSingle(
            html = html,
            regex = TITLE,
            label = "<title>",
            replacement = "<title>$name</title>",
        )

    /**
     * `manifest.webmanifest` の `name` と `short_name` を書き換える。
     *
     * `short_name` は [shortName] 未指定なら [name] に従う（1 レバーで name・title・short_name がそろう）。
     * キーの挿入はしない（両アプリに在るキーの値だけ替える・plan §1）。
     *
     * @param json dist の manifest.webmanifest 全文
     * @param name 検証済みのアプリ名
     * @param shortName 検証済み short_name（null で name に追随）
     * @return 書き換え後全文（冪等）
     * @throws IllegalArgumentException `name` キーが 1 箇所でないとき。`short_name` は
     *   キーが在るのに 1 箇店でないとき、またはキー欠落に [shortName] 明示指定のとき
     */
    fun bakeManifest(json: String, name: String, shortName: String?): String {
        var out = replaceSingle(json, jsonKey("name"), "\"name\"", "\"name\": \"$name\"")
        if (jsonKey("short_name").containsMatchIn(out)) {
            out = replaceSingle(out, jsonKey("short_name"), "\"short_name\"", "\"short_name\": \"${shortName ?: name}\"")
        } else if (shortName != null) {
            require(false) { "manifest.webmanifest に \"short_name\" キーがありません（konpetolin.pwa.short-name を指定しているため書き戻せません）" }
        }
        return out
    }

    /**
     * [regex] の該当がちょうど 1 箇所のとき、その範囲を [replacement] で置き換える。
     *
     * `Regex.replace` は使わない（`$` がグループ参照として解釈され、名前に `$` が
     * あると壊れる）。マッチ範囲を直接つなぐ。
     */
    private fun replaceSingle(html: String, regex: Regex, label: String, replacement: String): String {
        val hits = regex.findAll(html).toList()
        require(hits.size == 1) {
            "$label が ${hits.size} 箇所です（ちょうど 1 箇所必要なため名前の書き換えを中止します）"
        }
        val hit = hits.single()
        return html.substring(0, hit.range.first) + replacement + html.substring(hit.range.last + 1)
    }
}
