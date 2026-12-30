package app.konpetolin.ui

/**
 * 「ライトか」の真偽から `<html data-theme>` に置く属性値を作る（P10-③・純ロジック）。
 *
 * konpetolin `tokens.css` のダーク 1 枚（P10-②）は `html[data-theme=dark]` で切り替わる。
 * ライトも「付け外し」でなく明示 `"light"` を置く — 既定 (`:root`) と同値ながら、
 * Safari の適応型ダークのような**ブラウザ強制濃色**に対して「このページはライトを自分で塗る」
 * と宣言する意味がある（2026-12-30 ユーザー実測: 適応型ダークで全アプリが濃く見えた）。
 *
 * @receiver ライトか（`prefersLight()` の計測値をそのまま受ける）
 * @return `"light"` / `"dark"` のいずれか 1 語
 */
val Boolean.dataThemeAttr: String
    get() = if (this) "light" else "dark"
