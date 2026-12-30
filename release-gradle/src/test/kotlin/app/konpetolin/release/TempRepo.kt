package app.konpetolin.release

import java.io.File

/**
 * テスト用の一時リポジトリを作る（`path → 内容` のマップでファイルを配置し、ルートを返す）。
 *
 * 後片付けは呼び出し側の `deleteRecursively()` 任せにせず、このヘルパーが JVM 終了時削除を
 * 登録する（テスト失敗時も残さないための最低限）。
 */
internal fun tempRepo(files: Map<String, String>): File {
    val root = kotlin.io.path.createTempDirectory("konpetolin-release").toFile()
    files.forEach { (path, content) ->
        val file = File(root, path)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }
    root.deleteOnExit()
    return root
}
