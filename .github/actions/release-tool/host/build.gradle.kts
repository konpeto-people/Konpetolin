/*
 * tool mode の空ビルド本体。`app.konpetolin.release` を適用した瞬間に
 * `releaseGate` / `releaseBump` / `releaseCheck` / `releaseYmlRender` / `releaseYmlCheck`
 * が生える（対象リポは `-PkonpetolinRelease.repo=` で渡す・契約凍結節: 親 plan §11）。
 */

plugins {
    id("app.konpetolin.release")
}
