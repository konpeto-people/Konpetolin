# PROGRESS — konpetolin

進捗管理のみを行う。詳細は各 plan md / kb md を参照（このファイルに知見の詳細を書かない）。

## タスク表

| ID | タスク | 状況 | 計画 md | 補足（要約のみ） |
|---|---|---|---|---|
| INV-0 | 3 リポジトリ現状棚卸し | ✅（2026-12-29 ユーザー確認 OK） | doc/plan-konpetolin.md | 詳細: doc/kb-inventory-3repos.md |
| P1 | konpetolin 骨格（KMP・spotless・locking・audit・mavenLocal 配給） | ✅（2026-12-29 ユーザー確認 OK・P2 実働で包含） | doc/plan-p1-repo-skeleton.md | 0.0.1 が ~/.m2 に出る・build/audit 緑。教訓 B-1: doc/kb-build-locking.md |
| P2 | PWA の殻抽出（SW・版本焼き Gradle・index 殻）を KP へ移行 | ✅（2026-12-29 実機確認 OK） | doc/plan-p2-pwa-shell.md | KP ブランチ `feat/konpetolin-pwa-shell`。詳細: doc/kb-pwa-shell.md |
| P3 | CSS 統一基盤（token・reset・部品 style・統一パレット） | ✅（2026-12-29 実機確認 OK・レビュー反映込み） | doc/plan-p3-css-unify.md | 語彙辞書: doc/kb-css-vocabulary.md（§4 に実機レビュー反映と cascade 教訓） |
| P4 | Kotlin 層（shell 起動足場・UI 部品）※ルータは実機検証可能な P6 へ移動 | ✅（2026-12-29 実機確認 OK・レビュー 3 件反映込み） | doc/plan-p4-kotlin-layers.md | 反映: 編集面板行間・全文字茶・button-danger（教訓は kb-css-vocabulary §4 / kb-theme-palette 変更3・4） |
| P5 | dev/prod サーバ統一 konpetolin-serve | ✅ | doc/plan-p5-serve-unify.md | Ktor 回帰後（§6）、iOS tailscale 実機で更新バー→リロード確認済（2026-12-29 ユーザー OK）。教訓 kb-pwa-shell §7 |
| P6 | KM 移行＋土台 wasm-dom 吸収（package を app.konpetolin.* へ） | ✅ | doc/plan-p6-km-migrate-absorb.md | P6.1 吸収済（konpetolin-dom 0.2.0・KP 追随・dist 同一旁証）。P6.2 KM 配線実装済（serve plugin に devDist 追加）。P6.2 KM 8080 実機 OK（2026-12-29 ユーザー確認）。P6.3 文書・P6.4 HashRouter・P6.5 rename（0.2.1）→ P6.4/P6.5 **両アプリ実機 OK（2026-12-29 ユーザー確認）**。P6.8 段階①（gesture 土台・jvmTest 緑）済。②KM 寄せ→**実機ピンチ OK（2026-12-29 ユーザー確認「従来通り」）**。P6.9①（geom 土台）→ **P6.8③+P6.9④ 両アプリ寄せ済（0.2.3）**。KP `3bc1220`（新版 7c7615436ebe・9080 配信中）、KM `ca2d829`（新版 616f5dd39b77・8080 配信中）。実機で bbox 穴 2 件指摘→実ピクセル判定を追加（0.2.4・`rotatedPointToLocal`）→ **再実機 OK（2026-12-29 ユーザー確認「とても良い」）→ P6.8・P6.9 ✅**。P6.6 KM 明色化 実装済（:root→--kl-* マッピング・文字=茶・白ガラス・theme-color 空色・tokens.css を dist 化）。初実機で「ダーク残り」指摘→**張本人は probe.css の全画面汚染**（:root color-scheme dark/body 濃地/全局 button。診断画面を .probe-page にカプセル化して解消・KM 5e0cc10）。写真上チップは --kl-chip/--kl-chip-text として共通登録（b8bf983）。KP との見た目を統一（白カード .settings-card・ボタン约定・ユーザー確認「いいね」）。メニュー系スキンは konpetolin `css/overlays.css` が持つ形へ移管し、透明度 `--kl-sheet` は **85% で fix 確定**（2026-12-29 ユーザー決定・KP/KM 同一トークン）。KM 882f00601421 / KP 499b5165b58d。**実機 OK（2026-12-29 ユーザー確認「OK、P6.6 を完了として良い」）→ P6.6 ✅**・**全画面+印刷プレビュー実機が完了ゲート**）。残: ~~P6.7 終結~~ → **P6.7 終結 ✅**（wasm-dom 退役宣言 push + GitHub archive 2026-12-29 確認＝吸収終結 → **P6 全体 ✅**）。**P8 konpetools 参入（内蔵=embed モード）プラン立案済**（`doc/plan-p8-konpetools-embed.md`・D-P8a–d 承認待ち・橋は konpetolin-dom に吸収済み＝バイト一致実測）。**P9（UI 段階載せ替え・洗い出し表タスク）/P10（ダークテーマ）プランも立案済**（2026-12-29 ユーザー方針）。**P8-① 完了**（`app.konpetolin.embed`・embed-gradle 別ビルド緑・konpetools 実データ smoketest 3 モード通過・契約 `doc/kb-embed-mode.md`。プラグインは includeBuild 配給で 0.2.5 公開不要と判明）。P8-② 完了（橋 9/9 SAME・`doc/kb-present-bridge-parity.md`）。**P8-③ 完了 ✅**（konpetools `e80037a`・ゲート実測: テスト緑/checkEmbeddedDist OK/check-api 180-0/check-browser 51-0。QR 1 件 FAIL は非再現と切り分け。**ユーザー実機 OK 2026-12-29**）。**P8-④ 済 ✅**（wasm-dom 退役宣言 push・archive 確認 → P6.7 終結・P6 ✅）。未決 2 件は決定済（D-P6i: 明色化は P6.6 で一并み・D-P6j: rename は土台のみ） |
| P7 | 宿題（CI 配給・semver・kotlin 版本突合自動化） | ⬜ | 着手前に作成 | wasm-dom の GitHub Packages 撤退経緯を先に再確認 |
| P8 | konpetools 参入（embed モード・プレゼンの konpetolin 化） | ✅ | doc/plan-p8-konpetools-embed.md | ①embed-gradle 新設（`app.konpetolin.embed`・契約 `doc/kb-embed-mode.md`）②橋パリティ 9/9 SAME（`doc/kb-present-bridge-parity.md`）③konpetools 切替 `e80037a`（ゲート全緑・check-browser 51-0・**ユーザー実機 OK 2026-12-29**）④wasm-dom 退役（README 退役宣言 push・GitHub archive 2026-12-29 確認・読み取り専用）。**P8 完了** |
| P9 | プレゼン UI の段階載せ替え（洗い出し表→ユーザー選別） | 🔵 | doc/plan-p9-konpetools-ui-cutover.md | **P9-0 完了 ✅**（§5 表 16 行+選別結果+§6 契約改訂後回しプラン C-1〜C-9）。ユーザー選別 2026-12-29「①②を移行・③ reject」・#10 訂正（KM `.field-input` 実在→konpetolin 移管ルート）。**P9-a 実装・自動ゲート緑**（2026-12-30: tokens.css 同梱配り・light 1 枚の `--kl-*` 寄せ・面板/暗幕ツマミ・`.sr-only`・司会 boot テーマバグ修正・check-browser 51/0）。実機確認中の dark 肌要求（灰背景・灰 85% 面板・星黄文字・黄緑ボタン茶文字）は **P10-①② として konpetolin 本体へ昇格**。**P9-b 実装**（2026-12-30: 正書 `konpetolin/css/fields.css` 新設——KM 既存クラス衝突調査で components.css に畳まない選択。KM=link 化+自前定義削除で見た字节一致・CDP 実測。プレゼン=DOM 不変の肌寄せ・教訓「地は器と 1 段違う面」）。**P9-a ✅・P9-b ✅**（2026-12-30 ユーザー実機 OK。実機 FB 派生 2 件も解消済み: 用紙サイズ pill 選択中=accent 塗り潰し+`--kl-on-accent` 茶文字 KM `25a6e0a`・sw-client 更新バー文字=`--kl-on-accent`+茶リテラル fallback konpetolin `49fa58e`・kb-pwa-shell §7）。**P9-c/P9-d 実装**（2026-12-30: P9-c=ローダ統一 `.booting`/`.boot-error` 正書を KM+プレゼンへ。`__konpeFail` ガードと `noPage` の append 型の罠を実装中に発見し修正。check-browser に契約 §5 検査 4 件追加→**55/0/0**。P9-d=KM components.css 載せ替え。判定表 7 クラス。button-primary/ghost 肌を正書へ・ghost 白地とパディングは KM 差分残置・`.sheet-actions>button flex:none` 逆上書きで地雷防御・CDP 前後突合 **diff 0 件**）→ **P9-c ✅・P9-d ✅**（2026-12-30 ユーザー実機 OK・KM+プレゼン。doc/plan-p9-km-loader-components.md）。**§6 解禁（ユーザー決定）**: C-1/C-2/C-3/C-6/C-7 実施可・C-5 は実装後議論・C-4/C-8/C-9 不採用確定。**バッチ 1（C-1+C-2 ボタン一掃）実装**（2026-12-30: 契約 §4 ボタン語彙改訂+検査 8 セレクタ追随→`.mini` 正書新設→Host/Urls 全ボタン+大ボタン併記→ghost 白地維持（スクショ検討で最終判断）→**check-browser 55/0/0**）→ **バッチ 1 ✅**（2026-12-30 ユーザー実機 OK。実機 FB Follow-up 5 件を同ゲートで解消: 大ボタン枠/区切り線/safe-area-inset-top/flex 殺し latent bug（`hidden` 化・kb §B-17）/列余白 12px 着地）。**バッチ 2（C-3 パッド トグル→SegmentedToggle）実装**（2026-12-30: 契約 §2 改訂+検査 2 件追加→部品に `type=button` 修正+**版本上げず 0.2.5 上書き配給+`--refresh-dependencies` 方式（ユーザー決定・AGENTS 更新）**→`.mode` 肌は `.host-tabs` へリネーム保つ（司会タブの道連れ防止）→`.mode{flex:1}` 等分修正（shrink-to-fit で thumb 噛み合わず）→**check-browser 57/0/0**。罠: CDP hidden タブで transition 凍結・kb §B-18）→ 実機待ち。plan §7） |
| P10 | ダークテーマ（`data-theme=dark` 1 枚・見本目視ゲート） | 🔵 | doc/plan-p10-dark-theme.md | **P10-①② 実装**（2026-12-30・P9-a 実機確認中のユーザー指定値を目視ゲート経由とみなす）: `tokens.css` に `html[data-theme=dark]` 1 枚（灰地 `#2e3237`・灰 85% 半透明 `--kl-sheet`・通常文字=星黄・`--kl-on-accent` 新設で黄緑地上は茶維持）・コントラスト実測表 kb 追記。プレゼン `data-theme` 配線済。**P10-③ 実装**（0.2.5: `applyTheme`/`watchSystemTheme`/`dataThemeAttr`・jvmTest 緑）。**P10-④ 完了 ✅**（2026-12-30 ユーザー実機 OK・3 本そろう）: KP=0.2.5 追随+`watchSystemTheme`（FB 2 件解消: タブ茶文字/市松 `.checker` 共通化）・プレゼン=参加者（Pad/Mic）追随配線+`url-hint` 茶（FB 最終 1 件）・KM=0.2.5 追随+print=白キープ+on-accent 化。ダーク既定の正書は konpetolin `tokens.css` 1 枚（`data-theme=dark`） |

## 関連ドキュメント

- doc/plan-konpetolin.md（親計画・決定記録 D-U1〜D-U4・未決 U5）
- doc/kb-inventory-3repos.md（現状棚卸しの実測・INV-0）
- doc/kb-theme-palette.md（統一テーマ配色の決定記録・D-U5）
- doc/kb-build-locking.md（依存ロックと publish の落とし穴・P1）
- doc/kb-pwa-shell.md（PWA の殻の統合判断と教訓・P2）
- doc/kb-css-vocabulary.md（クラス語彙辞書と KP→KL 写像・P3）

## 状態記号

⬜ 未着手 / 🚧 進行中 / ✅ ユーザー確認 OK を受けた完了
