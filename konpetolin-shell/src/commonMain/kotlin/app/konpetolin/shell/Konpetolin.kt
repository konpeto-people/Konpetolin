package app.konpetolin.shell

/**
 * konpetolin の識別。診断ログの 1 行目に載せる。
 *
 * P1 は骨格証明のプレースホルダ。実身（起動足場・SW 更新 UI・hash ルータ）は P4 に入る
 * （`doc/plan-konpetolin.md` §3）。
 */
public object Konpetolin {
    /** Maven の artifactId（配給座標 `app.konpeto.konpetolin:konpetolin-shell` と一致）。 */
    public const val ARTIFACT_ID: String = "konpetolin-shell"
}
