/*
 * konpetolin ルートビルド。**集約役のみ**で、KMP は module 側が持つ。
 * ここが持つのは 3 つ: ①整形（spotless / ktlint）のルール 1 箇所置き、
 * ②OSV 監査（`audit`）の網、③依存ロックの約束。
 */

plugins {
    alias(libs.plugins.spotless)
}

// ============================================================================
// 整形（spotless / ktlint）
// ============================================================================

// ktlint のルール値は**ルートに 1 箇所だけ**置き、module は `rootProject.extra` から読む
// （Konpetomoide と同じ作法。コピー分散で整形結果がズレるのを防ぐ）。
// ルールを変えるときは `.editorconfig` も同じ値に揃える（2 箇所）。
val ktlintRules = mapOf(
    // 既存コードの書き方（`fun f() = 式` を同じ行に置く）に合わせる
    "ktlint_code_style" to "intellij_idea",
    // intellij_idea の `function-signature` は式ボディをどれだけ長くても 1 行に畳む
    // （wasm-dom 実測で 209 字のコード行が自動生成された）。`always` で畳み込みを止める
    "ktlint_function_signature_body_expression_wrapping" to "always",
    // 日本語コメントが 140 字を超えるのが普通なので行長検査は入れない（-1 = 無効）
    "max_line_length" to "-1",
)

// ktlint は spotless の既定解決に任せずピンする（上げたときに整形結果が静かに変わって
// 意味の無い巨大差分が出るのを防ぐ）
val ktlintVersion = libs.versions.ktlint.get()

// module 側へ渡す（`rootProject.extra` は Konpetomoide と同じ受け渡し。型は Map<String, String> / String）
extra["ktlintRules"] = ktlintRules
extra["ktlintVersion"] = ktlintVersion

spotless {
    kotlin {
        // `pwa-gradle` / `serve-gradle` / `embed-gradle` / `release-gradle` / `icon-gradle` は別ビルドなのでkonpetolinのspotlessが整形を引き取る（ビルドは `-p` で個別）
        target(
            "pwa-gradle/src/**/*.kt",
            "serve-gradle/src/**/*.kt",
            "embed-gradle/src/**/*.kt",
            "release-gradle/src/**/*.kt",
            "icon-gradle/src/**/*.kt",
        )
        ktlint(ktlintVersion).editorConfigOverride(ktlintRules)
    }

    kotlinGradle {
        target("*.gradle.kts", "pwa-gradle/*.gradle.kts", "serve-gradle/*.gradle.kts", "embed-gradle/*.gradle.kts", "release-gradle/*.gradle.kts", "icon-gradle/*.gradle.kts")
        ktlint(ktlintVersion).editorConfigOverride(ktlintRules)
    }
}

// spotless は ktlint の jar を `<project>/build/spotless-*` に解決して使う。`clean` は他のタスクと
// 順序を保証しないので `./gradlew clean build` を 1 回で叩くと検査が clean の後に走って落ちる
// （wasm-dom 実測）。**`clean` は別に打つか `--rerun-tasks`**
tasks.matching { it.name.startsWith("spotless") }.configureEach {
    mustRunAfter("clean")
}

// ============================================================================
// 依存ロックと OSV 監査
// ============================================================================

// ビルドツール（整形）の依存も OSV 監査に載せる。spotless は ktlint 系を実行時に独自解決して
// `gradle.lockfile` を通らないため、放置すると網から完全に外れる（wasm-dom と同じ作法）。
// 再生成: `./gradlew dependencies --configuration buildTooling --write-locks`
val buildTooling = configurations.resolvable("buildTooling") {
    description = "OSV 監査対象にするビルドツール（spotless / ktlint）の解決結果"
    // `ktlint-cli` は external と shadowed の 2 variant を出す。監査でみたいのは中身の依存なので
    // external を明示（属性を積まないと variant 曖昧で解決自体が失敗する）
    attributes {
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling::class.java, Bundling.EXTERNAL))
    }
}

dependencies {
    add(buildTooling.name, libs.spotless.plugin.gradle)
    add(buildTooling.name, libs.ktlint.cli)
}

// 依存の脆弱性スキャン（OSV-Scanner）用に全部の解決結果をロックする。STRICT なので
// 「ロックが無い」も素通ししない（手順: `agents.md`「依存ロックと OSV 監査」）
dependencyLocking {
    lockMode = LockMode.STRICT
    lockAllConfigurations()
}

// OSV-Scanner。**`check` にはぶら下げない** ―― ネットワーク必須なので絡げるとオフラインの
// `./gradlew build` が止まる（wasm-dom と同じ判断）。
// 注意: 参照は全部このブロックの中のローカル変数に置く。スクリプト最上位の `val` を
// タスクアクションから読むと設定キャッシュが壊れる（`cannot serialize Gradle script object references`）
val audit by tasks.registering(Exec::class) {
    group = "verification"
    description = "依存の脆弱性を OSV-Scanner で洗う（ルートと module の gradle.lockfile）。手順: agents.md"

    val scanRoot = layout.projectDirectory.asFile
    val scannerConfig = File(scanRoot, "osv-scanner.toml")
    val lockfiles = listOf(
        // ルート（buildTooling 解決分）と module と別ビルド。
        // 無いと監査が素通りするので explicit に並べる。
        // **module / 別ビルドを足したらここにも足す** ―― 実体スキャンは `--recursive` で拾うが、
        // この一覧は「無いと赤にする」番人なので、載っていない module のロックが消えると素通りする
        File(scanRoot, "gradle.lockfile"),
        File(scanRoot, "konpetolin-shell/gradle.lockfile"),
        File(scanRoot, "konpetolin-ui/gradle.lockfile"),
        File(scanRoot, "konpetolin-dom/gradle.lockfile"),
        File(scanRoot, "konpetolin-serve/gradle.lockfile"),
        File(scanRoot, "pwa-gradle/gradle.lockfile"),
        File(scanRoot, "serve-gradle/gradle.lockfile"),
        File(scanRoot, "embed-gradle/gradle.lockfile"),
        File(scanRoot, "icon-gradle/gradle.lockfile"),
        File(scanRoot, "release-gradle/gradle.lockfile"),
    )
    // osv-scanner の候補: PATH → Homebrew → ~/.local/bin。PATH は設定時に読む（設定キャッシュが
    // 環境変数の追跡ができるため）。実行ファイルの有無判定は実行時 ―― 未インストールでも build は止めない
    val scannerCandidates = (
        providers.environmentVariable("PATH").getOrElse("") + File.pathSeparator +
            "/opt/homebrew/bin" + File.pathSeparator +
            "/usr/local/bin" + File.pathSeparator +
            System.getProperty("user.home") + "/.local/bin"
        )
        .split(File.pathSeparator)
        .filter { it.isNotBlank() }
        .map { File(it, "osv-scanner") }

    // 「コマンドが見つからない」を Gradle 本来のメッセージで終わらせない。次に打つコマンドまで日本語で出す
    doFirst {
        val scanner = scannerCandidates.firstOrNull { it.canExecute() }?.absolutePath
            ?: throw GradleException(
                "osv-scanner が見つかりません。macOS は `brew install osv-scanner`、Linux は " +
                    "GitHub Releases からバイナリを `~/.local/bin` に置く。" +
                    "（PATH 以外も /opt/homebrew/bin・/usr/local/bin・~/.local/bin まで見ます）",
            )
        val missing = lockfiles.filterNot { it.isFile }.joinToString(" / ") { it.path }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "ロックファイルがありません: $missing。`./gradlew build --write-locks` と " +
                    "`./gradlew dependencies --configuration buildTooling --write-locks` で生成してコミットしてください。",
            )
        }
        executable = scanner
        args = listOf("scan", "source", "--recursive", "--config", scannerConfig.path, scanRoot.path)
        // 終了コードは下の doLast で日本語の案内に変換する
        isIgnoreExitValue = true
    }

    doLast {
        if (executionResult.get().exitValue != 0) {
            throw GradleException(
                "脆弱性が見つかりました（上の表を参照）。1 件ずつ**konpetolin の使い方で到達するか**を" +
                    "確認して、依存を上げるか `osv-scanner.toml` に理由と期限（`effectiveUntil`）付きで除外を書く。" +
                    "依存を上げたら `./gradlew build --write-locks` を忘れないでください。",
            )
        }
    }
}
