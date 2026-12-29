package app.konpetolin.serve

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/*
 * 静的配信の心臓部。**引数解釈（Main.kt）と同じく「純関数 + 薄い IO」**で組む:
 * mimeFor / resolveWithin / injectUpdateNotifyScript / bakeBuildStamp は jvmTest で緑を出す。
 *
 * 振る舞いの出自（`doc/plan-p5-serve-unify.md` §2）:
 * - 全レスポンス COOP/COEP（SharedArrayBuffer に備える・KP `:webServer` 継承）
 * - dev: 全レスポンス `no-store`（Safari のヒューリスティックで再生成 dist が古く再生る事故防止・
 *   kb-wasm-dom W-5）+ `index.html` へ**更新通知ダイアログ注入**（`__changed` 1 秒ポーリング。
 *   **自動リロードしない** — 作業中の絵を食べる。KP 2026-12-28 方針 / P2 sw-client と同じ思想）
 * - prod: `index.html` と `sw.js` のみ `no-cache`（Safari に旧 sw.js を止められない対策・kb-pwa-ios。
 *   アセットの番人は SW の版本世代）
 * - `.wasm` は `application/wasm` 必須（MIME が違うと `instantiateStreaming` が落ちる）。
 *   **既定テーブルは当てにしない**（KM 実測: `.map` が `x-navimap` になった）
 */

/** dist 直下ファイルの最終更新時刻の最大値（ms）。`__changed` と `__BUILD__` 焼成が使う。 */
fun snapshotMillis(dir: File): Long =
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
 * dist 1 ルートの静的配信ハンドラ（JDK `HttpServer` の 1 ハンドラ）。
 *
 * @param root 配信ルート（dist。起動時に存在確認済み）
 * @param mode dev / prod（ヘッダと注入の分岐）
 */
class ServeHandler(
    private val root: File,
    private val mode: ServeMode,
) : HttpHandler {
    private val rootPath = root.toPath().toAbsolutePath().normalize()

    override fun handle(exchange: HttpExchange) {
        try {
            val method = exchange.requestMethod
            if (method != "GET" && method != "HEAD") {
                send(exchange, 405, "text/plain; charset=utf-8", "405 Method Not Allowed".toByteArray())
                return
            }
            val path = exchange.requestURI.path

            // 全レスポンス共通ヘッダ（COOP/COEP・dev は no-store）
            exchange.responseHeaders.add("Cross-Origin-Opener-Policy", "same-origin")
            exchange.responseHeaders.add("Cross-Origin-Embedder-Policy", "require-corp")
            if (mode == ServeMode.DEV) {
                exchange.responseHeaders.add("Cache-Control", "no-store")
            }

            when {
                path == "/" || path == "/index.html" -> serveIndex(exchange)

                path == "/__changed" && mode == ServeMode.DEV ->
                    send(exchange, 200, "text/plain; charset=utf-8", snapshotMillis(root).toString().toByteArray())

                else -> serveStatic(exchange, path)
            }
        } catch (e: Exception) {
            runCatching { send(exchange, 500, "text/plain; charset=utf-8", "500: ${e.message}".toByteArray()) }
        } finally {
            exchange.close()
        }
    }

    /** prod は `index.html` をヒューリスティックキャッシュさせない（navigation が古くなると更新が遅れる）。 */
    private fun serveIndex(exchange: HttpExchange) {
        val index = File(root, "index.html")
        if (!index.isFile) {
            send(
                exchange,
                404,
                "text/plain; charset=utf-8",
                "index.html not found in $root\n先に dist ビルドタスクを走らせてください。".toByteArray(),
            )
            return
        }
        if (mode == ServeMode.PROD) {
            exchange.responseHeaders.add("Cache-Control", "no-cache")
        }
        var html = bakeBuildStamp(index.readText(), snapshotMillis(root).toString())
        if (mode == ServeMode.DEV) html = injectUpdateNotifyScript(html)
        send(exchange, 200, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun serveStatic(exchange: HttpExchange, path: String) {
        val target = resolveWithin(rootPath, path)
        if (target == null) {
            send(exchange, 400, "text/plain; charset=utf-8", "Invalid path".toByteArray())
            return
        }
        val file = target.toFile()
        if (!file.isFile) {
            send(exchange, 404, "text/plain; charset=utf-8", "Not found: $path".toByteArray())
            return
        }
        // prod の `sw.js` だけ no-cache（版本が変わればバイトが変わる設計の番人）
        if (mode == ServeMode.PROD && path == "/sw.js") {
            exchange.responseHeaders.add("Cache-Control", "no-cache")
        }
        val contentType = mimeFor(path.substringAfterLast('.', "")) ?: "application/octet-stream"
        sendBytes(exchange, 200, contentType, file)
    }

    private fun send(exchange: HttpExchange, status: Int, contentType: String, bytes: ByteArray) {
        exchange.responseHeaders.add("Content-Type", contentType)
        if (exchange.requestMethod == "HEAD" || bytes.isEmpty()) {
            exchange.sendResponseHeaders(status, -1)
        } else {
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    private fun sendBytes(exchange: HttpExchange, status: Int, contentType: String, file: File) {
        exchange.responseHeaders.add("Content-Type", contentType)
        val length = file.length()
        if (exchange.requestMethod == "HEAD" || length <= 0L) {
            exchange.sendResponseHeaders(status, -1)
        } else {
            exchange.sendResponseHeaders(status, length)
            Files.newInputStream(file.toPath()).use { input -> input.copyTo(exchange.responseBody) }
        }
    }
}
