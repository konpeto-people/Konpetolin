// konpetolin `generateBuildInfo` の生成物（P13 B7）— ここで直接編集しない。正は版本源（親 plan §2 軸 1）。
// 再生成: `./gradlew -p <konpetolin>/.github/actions/release-tool/host -PkonpetolinRelease.repo=. generateBuildInfo`
// 突合: `releaseCheck`（軸 4）が版本源とズレたら赤くなる。

package app.konpetolin.shell

/**
 * アプリ版本（単一正: 版本源）。`const val` なので実行時コストゼロ、
 * commonTest / jvmTest からゲートと同じ厳密 semver であることを検証できる（親 plan §8-2）。
 */
public object BuildInfo {
    /** 厳密 semver 文字列（bump はゲートを通るため生成時点では非厳密値は入らない） */
    public const val APP_VERSION: String = "0.4.0"
}

