package app.konpetolin.serve

import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.system.exitProcess

/*
 * `konpetolin-serve` … konpetolin アプリ（wasm dist）の dev/prod 配信サーバ（P5）。
 *
 * KP `:webServer` と KM `:devserver` の**同じ仕事の別実装**を 1 本に統一したもの。
 * 機能の全集と判断は `doc/plan-p5-serve-unify.md` §2。Ktor をやめて JDK 標準
 * `HttpServer` で組んでいる（依存ゼロ・OSV 網に ktor/logback を乗せない）。
 *
 * **引数は明示必須・打ち間違いは起動せずに死ぬ**（KM 判断 D-118 の継承）:
 * 黙って既定ポートに立つと「効いているのに古いのが出る」の切り分けが壊れる。
 *
 * ```
 * konpetolin-serve --dev|--prod --dir <dist> --port <n> [--lan] [--attempts <n>]
 * ```
 */

/** 待ち受けモード。dev は全 no-store + 更新通知注入、prod は `index.html` / `sw.js` のみ no-cache。 */
enum class ServeMode { DEV, PROD }

/** 読み解けた起動設定。 */
data class ServeOptions(
    val mode: ServeMode,
    /** 配信ルート（dist ディレクトリ）。存在は `main` が起動前に確かめる */
    val dir: Path,
    /** 優先ポート（使用中なら [+1] を [--attempts] 回まで試す） */
    val port: Int,
    /** 待ち受け先。既定 loopback（`--lan` で 0.0.0.0） */
    val host: String,
    /** ポート再試行の上限 */
    val attempts: Int,
)

/** 引数の解釈結果。**不正は理由 1 行で起動しない**（黙って既定に落ちない）。 */
sealed interface ArgsResult {
    data class Parsed(val options: ServeOptions) : ArgsResult

    data class Invalid(val reason: String) : ArgsResult
}

/** 不正な起動の終了コード（KM `:devserver` と同じ番号）。 */
private const val EXIT_INVALID_ARGS = 2

/**
 * コマンドライン引数を読む（**サーバを立てずに検証できる純関数**）。
 *
 * - `--dev` / `--prod`: **どちらか 1 つ必須**
 * - `--dir <dist>`: 配信ルート必須（存在しないディレクトリは起動しない）
 * - `--port <n>`: 必須。既定ポートで黙って立たない（D-118）
 * - `--lan`: 0.0.0.0 で待つ（既定 127.0.0.1。LAN に dist を垂れる操作は明示させる）
 * - `--attempts <n>`: ポート使用中の再試行回数（既定 100）
 * - 知らない引数はエラー（`--prot` が黙って無視される事故の禁止）
 */
fun parseArgs(args: List<String>): ArgsResult {
    var mode: ServeMode? = null
    var dir: String? = null
    var port: Int? = null
    var host = LOOPBACK_HOST
    var attempts = DEFAULT_PORT_ATTEMPTS

    var i = 0
    while (i < args.size) {
        when (val flag = args[i]) {
            "--dev", "--prod" -> {
                if (mode != null) return ArgsResult.Invalid("--dev / --prod はどちらか 1 つだけです")
                mode = if (flag == "--dev") ServeMode.DEV else ServeMode.PROD
                i++
            }

            "--dir" -> {
                val v = args.getOrNull(i + 1) ?: return ArgsResult.Invalid("`--dir` の値が抜けています")
                dir = v
                i += 2
            }

            "--port" -> {
                val v = args.getOrNull(i + 1) ?: return ArgsResult.Invalid("`--port` の値が抜けています")
                val n = v.toIntOrNull() ?: return ArgsResult.Invalid("`--port` の値が数字ではありません: $v")
                if (n !in 1..65_535) return ArgsResult.Invalid("`--port` がポートの範囲外です（1〜65535）: $n")
                port = n
                i += 2
            }

            "--lan" -> {
                host = ALL_INTERFACES_HOST
                i++
            }

            "--attempts" -> {
                val v = args.getOrNull(i + 1) ?: return ArgsResult.Invalid("`--attempts` の値が抜けています")
                val n = v.toIntOrNull() ?: return ArgsResult.Invalid("`--attempts` の値が数字ではありません: $v")
                if (n < 1) return ArgsResult.Invalid("`--attempts` は 1 以上です: $n")
                attempts = n
                i += 2
            }

            else -> return ArgsResult.Invalid("知らない引数です: $flag")
        }
    }

    if (mode == null) return ArgsResult.Invalid("`--dev` または `--prod` を指定してください（既定にしません）")
    val dirValue = dir ?: return ArgsResult.Invalid("`--dir <dist>` が必須です（既定にしません）")
    val portValue = port ?: return ArgsResult.Invalid("`--port <n>` が必須です（既定ポートで黙って立たない）")
    if (portValue + attempts > 65_536) {
        return ArgsResult.Invalid("ポート範囲を越えます: --port $portValue --attempts $attempts")
    }
    return ArgsResult.Parsed(ServeOptions(mode, Paths.get(dirValue), portValue, host, attempts))
}

/**
 * 起動する。引数が読めない・dist が無い場合は**理由 1 行で終了コード 2**（黙って起動しない）。
 *
 * ポートが使用中なら 1 ずつ上げて `--attempts` 回まで試す。
 * **起動ログの実ポートが実際のバインドポート**（「黙って 8080」・表示と実ポートのズレを絶対に出さない）。
 */
fun main(args: Array<String>) {
    val options =
        when (val parsed = parseArgs(args.toList())) {
            is ArgsResult.Parsed -> parsed.options

            is ArgsResult.Invalid -> {
                System.err.println("起動できません: ${parsed.reason}")
                exitProcess(EXIT_INVALID_ARGS)
            }
        }

    val root = options.dir.toFile()
    if (!root.isDirectory) {
        System.err.println(
            "起動できません: dist が見つかりません: ${root.absolutePath}" +
                "（先に dist ビルドタスクを走らせてください）",
        )
        exitProcess(EXIT_INVALID_ARGS)
    }

    // バインド成功まで 1 ずつ上げる。`HttpServer.create` は作成時にバインドするので、
    // 成功した 1 本をそのまま使う（ゾンビプロセスや TIME_WAIT も実バインドで検出できる）
    var server: com.sun.net.httpserver.HttpServer? = null
    var port = options.port
    var attempt = 0
    while (server == null && attempt < options.attempts) {
        try {
            server = com.sun.net.httpserver.HttpServer.create(InetSocketAddress(options.host, port), 0)
        } catch (e: java.net.BindException) {
            System.err.println("ポート $port が使用中です: ${port + 1} を試します…（${attempt + 1}/${options.attempts}）")
            port++
        }
        attempt++
    }
    val bound = server ?: run {
        System.err.println("空きポートが見つかりません: ${options.port}..${options.port + options.attempts - 1}")
        exitProcess(1)
    }

    bound.createContext("/", ServeHandler(root, options.mode))
    bound.executor = java.util.concurrent.Executors.newFixedThreadPool(4)
    Runtime.getRuntime().addShutdownHook(Thread { bound.stop(0) })
    bound.start()

    val modeName = if (options.mode == ServeMode.DEV) "dev" else "prod"
    val lanNote = if (options.host == LOOPBACK_HOST) "" else " ← LAN に開いています"
    println("konpetolin-serve ($modeName): http://localhost:$port/ 待受=${options.host}$lanNote dir=${root.absolutePath}")
    // Ctrl-C で落ちるまで待って、シャットダウンフックがサーバを止める
    try {
        while (true) {
            Thread.sleep(60_000L)
        }
    } catch (_: InterruptedException) {
        // 割り込みで終了
    }
}

/** 既定の待ち受け先（**loopback のみ**）。 */
private const val LOOPBACK_HOST = "127.0.0.1"

/** `--lan` の待ち受け先。 */
private const val ALL_INTERFACES_HOST = "0.0.0.0"

/** ポート再試行の既定上限。 */
private const val DEFAULT_PORT_ATTEMPTS = 100
