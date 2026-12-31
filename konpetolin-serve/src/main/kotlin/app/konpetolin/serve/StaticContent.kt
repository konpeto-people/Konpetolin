package app.konpetolin.serve

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.withCharset
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.http.content.LocalFileContent
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.nio.file.Path

/*
 * 静的配信の心臓部（Ktor）。**KP `:webServer` の実機証明済み挙動の移植**が中心で、
 * 「純関数 + 薄い IO」の純関数側（mimeFor / resolveWithin / injectUpdateNotifyScript /
 * bakeBuildStamp / snapshotMillis）は jvmTest で緑を出す。
 *
 * 振る舞いの出自（`doc/kb-serve.md` §1・§3）:
 * - 全レスポンス COOP/COEP（SharedArrayBuffer に備える・KP 継承）
 * - dev: 全レスポンス `no-store`（Safari のヒューリスティックで再生成 dist が古く再生る事故防止・
 *   kb-wasm-dom W-5）+ `index.html` へ**更新通知ダイアログ注入**（`__changed` 1 秒ポーリング。
 *   **自動リロードしない** — 作業中の絵を食べる。KP 2026-12-28 方針 / P2 sw-client と同じ思想）
 * - prod: `index.html` と `sw.js` のみ `no-cache`（Safari に旧 sw.js を止められない対策・kb-pwa-ios。
 *   アセットの番人は SW のバージョン世代）
 * - `.wasm` は `application/wasm` 必須（MIME が違うと `instantiateStreaming` が落ちる）。
 *   **既定テーブルは当てにしない**（KM 実測: `.map` が `x-navimap` になった）
 * - **`LocalFileContent` で返す**こと自体が重要: ここが `Last-Modified`/`ETag`/304
 *   （条件付きリクエスト）を出す。Safari の SW 更新チェックがそこに依存していて、
 *   JDK `HttpServer` で自作したとき更新バーが出なくなった（2026-12-29 実機回帰・`doc/kb-serve.md` §3）
 */

/** dist 直下ファイルの最終更新時刻の最大値（ms）。`__changed` と `__BUILD__` 焼成が使う。 */
fun snapshotMillis(dir: java.io.File): Long =
    dir.listFiles()?.filter { it.isFile }?.maxOfOrNull { it.lastModified() } ?: 0L

/**
 * 要求パスを [base] **の中に**解決する。這い上がりは `null`（存在チェックは呼ぶ側）。
 * `normalize()` してから `startsWith` を見るので `../` も兄弟ディレクトリも通さない。
 */
fun resolveWithin(base: Path, requested: String): Path? {
    val normalized = base.resolve(requested.removePrefix("/")).normalize()
    return normalized.takeIf { it.startsWith(base) }
}

/**
 * 拡張子（ドット無し）から `Content-Type` を決める。**既定テーブルを当てにしない**純関数。
 * 知らない拡張子は `null`（呼ぶ側が `application/octet-stream` に落とす）。
 */
fun mimeFor(extension: String): String? =
    when (extension.lowercase()) {
        "wasm" -> "application/wasm"

        "js", "mjs" -> "text/javascript"

        "map" -> "application/json"

        "html" -> "text/html; charset=utf-8"

        "css" -> "text/css; charset=utf-8"

        "json" -> "application/json"

        // manifest はこの MIME で返さないと読まれない（Chrome/Safari 実測・KM 教訓）
        "webmanifest" -> "application/manifest+json"

        "svg" -> "image/svg+xml"

        "png" -> "image/png"

        "jpg", "jpeg" -> "image/jpeg"

        "gif" -> "image/gif"

        "ico" -> "image/x-icon"

        else -> null
    }

/** html の `__BUILD__` マーカーへ dist 最終更新 ms を焼く（無い html はそのまま・デバッグ用基盤）。 */
fun bakeBuildStamp(html: String, stamp: String): String =
    html.replace("__BUILD__", stamp)

/** dev の更新通知スクリプト（`</body>` 直前注入・リポジトリの html には書かない）。 */
internal val UPDATE_NOTIFY_SCRIPT = """
    <script>
      (() => {
        let stamp = null;
        /** 暗転 + 中央ダイアログで「dist 更新」を通知する（自動では再読み込みしない）。 */
        const notify = () => {
          if (document.getElementById("sw-update")) return;
          const wrap = document.createElement("div");
          wrap.id = "sw-update";
          wrap.className = "dialog-overlay is-open";
          wrap.style.zIndex = "9999";
          wrap.innerHTML =
            '<div class="dialog-card">' +
            '<h2 class="dialog-title">新版あり（dev）</h2>' +
            '<p class="dialog-message">dist が更新されました。再読み込みで取り込めます（作業内容は保持されません）。</p>' +
            '<button type="button" class="button-primary wide" data-act="reload">今すぐ再読み込み</button>' +
            '<button type="button" class="button-ghost wide" data-act="later">あとで</button>' +
            '</div>';
          document.body.appendChild(wrap);
          wrap.querySelector('[data-act="reload"]').addEventListener("click", () => location.reload());
          wrap.querySelector('[data-act="later"]').addEventListener("click", () => wrap.remove());
          wrap.addEventListener("click", (e) => { if (e.target === wrap) wrap.remove(); });
        };
        setInterval(async () => {
          const next = await fetch("/__changed").then((r) => r.text()).catch(() => stamp);
          if (stamp !== null && next !== stamp) notify();
          stamp = next;
        }, 1000);
      })();
    </script>
""".trimIndent()

/**
 * html へ [UPDATE_NOTIFY_SCRIPT] を `</body>` 直前へ差し込む純関数。
 * `</body>` が無ければ末尾に足す。字下げは `</body>` に合わせ、残りは同一バイトで返す。
 * ダイアログの語彙（`dialog-overlay` 等）は konpetolin `css/components.css` の正書。
 */
fun injectUpdateNotifyScript(html: String): String {
    val end = html.lastIndexOf("</body>")
    if (end < 0) return html + UPDATE_NOTIFY_SCRIPT
    val indent = html.substring(0, end).takeLastWhile { it == ' ' }
    return html.substring(0, end - indent.length) + UPDATE_NOTIFY_SCRIPT + "\n" + indent + html.substring(end)
}

/**
 * dist 1 ルートの配信モジュール（KP `:webServer` の `konpainterModule` の移植・一般名）。
 *
 * @param staticDir 配信ルート（dist。起動時に存在確認済み）
 * @param dev dev モードフラグ（ヘッダと注入の分岐）
 */
fun Application.konpetolinModule(staticDir: Path, dev: Boolean) {
    val safeStaticDir = staticDir.toAbsolutePath().normalize()

    intercept(ApplicationCallPipeline.Plugins) {
        // アクセスログ: 「どの端末が何を見に来たか」を現地で確認できるようにする
        // （P5 実機回帰の切り分け・2026-12-29。remoteHost が 127.0.0.1 なら Mac ローカル、
        //  100.x.x.x なら tailscale 経由の実機。sw.js 再取得后有効な更新だったかは
        //  precache のアセット取得が続けて並ぶかで判る）
        call.application.environment.log.info("[serve] ${call.request.local.remoteHost} ${call.request.local.uri}")
        // クロスオリジン分離（Wasm の SharedArrayBuffer 利用などに備える・KP 継承）
        call.response.headers.append("Cross-Origin-Opener-Policy", "same-origin")
        call.response.headers.append("Cross-Origin-Embedder-Policy", "require-corp")
        // dev のみ全レスポンス no-store（Safari のヒューリスティックキャッシュ対策・
        // kb-wasm-dom W-5。PWA の SW precache は HTTP キャッシュ経由でないので影響なし。
        // 本番に 1 秒ポーリングを載せないため dev ゲート）
        if (dev) {
            call.response.headers.append(HttpHeaders.CacheControl, "no-store")
        }
    }

    routing {
        get("/") {
            serveIndex(safeStaticDir, dev)
        }

        // dist の最終更新時刻（ms）。dev の `UPDATE_NOTIFY_SCRIPT` が 1 秒ポーリングして、
        // 変わっていたら**通知ダイアログを出す**（自動リロードしない・作業中の絵を食べない）。
        // 本番では張らない
        if (dev) {
            get("/__changed") {
                val newest = snapshotMillis(safeStaticDir.toFile())
                call.respondText(newest.toString())
            }
        }

        // ワイルドカードですべてのパスをハンドリングし、`safeStaticDir` 配下を配信する。
        // `staticFiles` プラグインは特定条件下でパス解決が難しいため、自前でファイル配信する
        // （KP 実測）。`LocalFileContent` が Last-Modified/ETag/304 を出してくれる（§6 の教訓）
        get("/{path...}") {
            val path = call.parameters.getAll("path")?.joinToString("/") ?: ""
            serveStatic(safeStaticDir, path, dev)
        }
    }
}

/**
 * ルートパス用: `staticDir/index.html` を返す（dev のみ更新通知スクリプトを注入）。
 *
 * dev は intercept の no-store に任せる（ここで足すと二重ヘッダになる）。
 * 本番は no-cache —— html をヒューリスティックキャッシュされると新しい `sw.js` を指しに行く
 * navigation 自体が古くなり、更新が遅れる。
 */
private suspend fun RoutingContext.serveIndex(staticDir: Path, dev: Boolean) {
    val indexFile = staticDir.resolve("index.html").toFile()
    if (indexFile.isFile) {
        if (!dev) {
            call.response.headers.append(HttpHeaders.CacheControl, "no-cache")
        }
        // `index.html` に `__BUILD__` マーカーがあれば dist の最終更新時刻（ms）を焼く
        // （画面表示は KP DOM-7 で撤去済みだが、マーカーを戻せばそのまま機能する基盤を残す）
        val stamp = snapshotMillis(staticDir.toFile()).toString()
        val html = bakeBuildStamp(indexFile.readText(), stamp)
        call.respondText(
            if (dev) injectUpdateNotifyScript(html) else html,
            ContentType.Text.Html.withCharset(Charsets.UTF_8),
        )
    } else {
        call.respondText(
            "index.html not found in $staticDir.\n" +
                "先に dist ビルドタスク（konpetolinPwa を適用した dist タスク）を走らせてください。",
            ContentType.Text.Plain,
            HttpStatusCode.NotFound,
        )
    }
}

/**
 * 任意パス用: `staticDir/<path>` を MIME 推定で返す。這い上がりは 400。
 * 本番の `sw.js` だけ no-cache（バージョンが変わればバイトが変わる設計の番人・Safari 対策）。
 */
private suspend fun RoutingContext.serveStatic(staticDir: Path, path: String, dev: Boolean) {
    val resolved = resolveWithin(staticDir, "/" + path)
    if (resolved == null) {
        call.respondText("Invalid path", ContentType.Text.Plain, HttpStatusCode.BadRequest)
        return
    }
    val file = resolved.toFile()
    if (!file.isFile) {
        call.respondText("Not found: $path", ContentType.Text.Plain, HttpStatusCode.NotFound)
        return
    }
    if (!dev && path == "sw.js") {
        call.response.headers.append(HttpHeaders.CacheControl, "no-cache")
    }
    val contentType = mimeFor(path.substringAfterLast('.', ""))
        ?.let { ContentType.parse(it) }
        ?: ContentType.Application.OctetStream
    call.respond(LocalFileContent(file, contentType))
}
