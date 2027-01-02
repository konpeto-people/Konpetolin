# PROGRESS — konpetolin

進捗管理のみを行う。詳細は各 plan md / kb md を参照（このファイルに知見の詳細を書かない）。

## タスク表

| ID | タスク | 状況 | 計画 md | 補足（要約のみ） |
|---|---|---|---|---|
| INV-0 | 3 リポジトリ現状棚卸し | ✅（2026-12-29 ユーザー確認 OK） | doc/plan-konpetolin.md | 詳細: git 履歴（棚卸し md は重複の P2/P5/P6 吸収完了で廃棄・2027-01-01） |
| P1 | konpetolin 骨格（KMP・spotless・locking・audit・mavenLocal 配給） | ✅（2026-12-29 ユーザー確認 OK・P2 実働で包含） | 知見: doc/kb-build-locking.md | 0.0.1 が ~/.m2 に出る・build/audit 緑。教訓 B-1: doc/kb-build-locking.md |
| P2 | PWA の殻抽出（SW・バージョン焼き Gradle・index 殻）を KP へ移行 | ✅（2026-12-29 実機確認 OK） | 知見: doc/kb-pwa-shell.md | KP ブランチ `feat/konpetolin-pwa-shell`。詳細: doc/kb-pwa-shell.md |
| P3 | CSS 統一基盤（token・reset・部品 style・統一パレット） | ✅（2026-12-29 実機確認 OK・レビュー反映込み） | 知見: doc/kb-css-vocabulary.md / kb-theme-palette.md | 語彙辞書: doc/kb-css-vocabulary.md（§4 に実機レビュー反映と cascade 教訓） |
| P4 | Kotlin 層（shell 起動足場・UI 部品）※ルータは実機検証可能な P6 へ移動 | ✅（2026-12-29 実機確認 OK・レビュー 3 件反映込み） | 知見: doc/kb-css-vocabulary.md | 反映: 編集パネル行間・全文字茶・button-danger（教訓は kb-css-vocabulary §4 / kb-theme-palette 変更3・4） |
| P5 | dev/prod サーバ統一 konpetolin-serve | ✅ | 知見: doc/kb-serve.md | Ktor 回帰後（kb-serve §3）、iOS tailscale 実機で更新バー→リロード確認済（2026-12-29 ユーザー OK）。教訓 kb-pwa-shell §7 |
| P6 | KM 移行＋土台 wasm-dom 吸収（package を app.konpetolin.* へ） | ✅（2026-12-29 ユーザー確認 OK） | 知見: doc/kb-wasm-bridge.md §B-21/22・kb-geom-gesture.md | P6.1〜P6.9 完（吸収/rename/gesture・geom 共通化/実ピクセル判定/probe カプセル化/オーバーレイ肌移管、すべて両アプリ実機 OK）。wasm-dom 退役＋GitHub archive（P6.7）→ **P6 全体 ✅**。経過の実測・コミット群: git 履歴と各 kb（kb-pwa-shell・kb-serve・kb-css-vocabulary） |
| P7 | 宿題（CI 配給・semver・kotlin バージョン突合自動化） | ⬜ | 着手前に作成 | wasm-dom の GitHub Packages 撤退経緯を先に再確認 |
| P8 | konpetools 参入（embed モード・プレゼンの konpetolin 化） | ✅ | 知見: doc/kb-embed-mode.md | ①embed-gradle 新設（`app.konpetolin.embed`・契約 `doc/kb-embed-mode.md`）②橋パリティ 9/9 SAME（突合記録・git 履歴。wasm-dom archive 済のため突合手順 md は廃棄）③konpetools 切替 `e80037a`（ゲート全緑・check-browser 51-0・**ユーザー実機 OK 2026-12-29**）④wasm-dom 退役（README 退役宣言 push・GitHub archive 2026-12-29 確認・読み取り専用）。**P8 完了** |
| P9 | プレゼン UI の段階載せ替え（洗い出し表→ユーザー選別） | 🔵 | doc/plan-p9-konpetools-ui-cutover.md | P9-0/a/b/c/d ✅・§6 解禁済（C-1/C-2/C-3/C-6/C-7 実施可・C-4/C-8/C-9 不採用）。バッチ 1〜3 ✅（各 2026-12-30 ユーザー実機 OK）。**現位置=次はバッチ 4 C-7（plan §7）**。教訓: ローダ起動 kb-wasm-bridge §B-24・flex 地雷 kb-css-authoring #16・SW キャッシュ §B-19 |
| P10 | ダークテーマ（`data-theme=dark` 1 枚・見本目視ゲート） | ✅（2026-12-30 ユーザー実機 OK・3 本そろう） | 知見: doc/kb-theme-palette.md §6 | ①〜④ 完。ダーク既定の正書は konpetolin `tokens.css` 1 枚（KP/KM/プレゼン追随・print=白）。濃色真値/コントラスト実測表/Safari 適応型ダークの罠: 詳細 doc/kb-theme-palette.md §6 |
| P11 | オーバーレイパネル統一（KM+KP・基準=KM アルバム作成 sheet） | ✅（2026-12-30 B4 完・ユーザー「OK完璧」） | 知見: doc/kb-css-authoring.md #15–18 | B1〜B4 完（bottom sheet 幾何正書=KM computed バイト等価・レイヤー編集フローティング化・Dialog 下出し化＋`.is-stacked`・SW 更新バーの sheet 化）。挿入メニューは射程外（決定③）。経過・決定のやり取り: git 履歴 |
| P12 | KM・KP・プレゼンの kotlin-code-style 化（KDoc/拡張/トップレベル/runCatching/400 行分割） | 🔵 | doc/plan-p12-km-kp-code-style.md | 第 1 バッチ（4 リポジトリ）✅（2026-12-30 ユーザー確認 OK）。残=プレゼン実機目視（lt-serve 再起動で新バンドル配布）・backlog は plan §棚卸し（ItemNode/SettingsScreen 375 行台、AutosavePolicy 拡張化、probe 重複整理、macos デスクトップ機能一式） |
| P13 | リリース管理共通化（release ツール集約・バージョン同期 4 軸の突合タスク化） | 🚧 | doc/plan-p13-release-unify.md | B1〜B7 済・ドッグフード/スモーク/実マージ本試験緑（v0.2.6 で配線実証）。v2 配線改訂（2026-12-31）: ピン=本体 Release タグ `v<x.y.z>` 統一・composite action 廃止（公式仕様・actionlint 実証）・Publish v0.2.8→`konpetolinRef: v0.2.8`。**契約の正本は plan §10/§11**（各リポは 11-3 の 4 ステップのみ）。現位置=KM/KT は任意追随 1 行・KP は spotless の CI ログ確認（ローカル緑）。konpetolin 自身のピン切替（legacy `release-v1`→固定 `v0.5.0`）+ `tool-ref` 実描画 + EOF 正規化を PR #18 に実施（plan §11-9・実機観察点=次回 bump に EOF 空行が戻らないこと） |
| P13 | アプリアイコン導入機能（ユーザー画像→正方形 cover 正規化→ホーム画面アイコン差し替え） | 🚧 | doc/plan-p13-app-icon.md | 方式確定: アプリ内 UI/API を辞退し **gradle プロパティ（`konpetolin.icon`）登録→ビルド時 dist 焼き**。B1 済（`icon-gradle`・IconNorm テスト 10 緑）、B2 KM 結線検証済。残=B3 KP・B4 プレゼン（手順 plan §6・AGENTS「アプリアイコン」） |
| P14 | reactive フレーム束ね（`effectOfFrame`・rAF で 1 フレーム 1 走り直し・オプトイン） | 🚧 | doc/plan-reactive-frame-batch.md | Konpainter `?dbg` 実測（フレームより細かい pointermove で effect 本体がイベントごとに同期実行）が背景。同期 `effectOf` は無変更。落とし穴実測: doc/kb-wasm-bridge.md §B-23 |
| P15 | 色指定 UI 統一（ピッカー + お気に入り/履歴・色値は iOS 標準ピッカーへ委託） | ✅（2027-01-01 ユーザー実機確認 OK） | 知見: doc/kb-color-ui.md | 2027-01-01 起票（ユーザー方針）。決定 D-P15a–f 確定（RGB 数値入力撤去・KM プリセットは favorites シード・色表現 Long ARGB 統一・ピッカー行=全幅+☆）。B1=palette 純ロジック+jvmTest+CSS 語彙を konpetolin 昇格（v0.4.0）。B2=KP 載せ替え（Konpainter issue #54）・B3=KM 載せ替え（Konpetomoide issue #24・**部品化中止・シートは KM 所有のまま**）ともマージ・実機 OK → **P15 ✅**。詳細: doc/kb-color-ui.md |
| P16 | オーバーレイ部品昇格（LabeledSlider + BottomSheet.onClose・Issue #9） | 🚧（PR・ユーザー実機確認待ち） | doc/plan-p16-ui-parts-promotion.md | 2027-01-01 plan 起票→実装済。Issue 妥当性判断済（事実は現行コードで成立）。決定: ①0.3.1 上書き配給（ユーザー）②ブラウザテスト追加（plan 推奨）。sync ガードは coerceIn+lastWritten で根治（`SliderGuard.kt`）。ゲート: build 緑・SliderGuardTest 6 件緑・opt-in ブラウザ 8 件緑（実 Chrome）。0.3.1 上書き publishToMavenLocal 済。次=KP 移行（konpeto-people/Konpainter issue 参照）→実機 |
| P17 | EXIF バイト交換（読む・作る・注入する）純 Kotlin 画像メタデータ package（Issue #13） | 🚧（実装済・ユーザー確認待ち） | doc/plan-p17-exif-meta.md | 置き所=`:konpetolin-dom` 新 package `app.konpetolin.image`（モジュール分割しない・橋不増設）。jvmTest 27 緑・build 緑・注入 JPEG と実写 HEIC とも第三者突合一致（PR #16）。残=KM #25 実機。詳細: doc/kb-exif-image-meta.md |
| P18 | dom: `appendSelect` / `appendOption`（Issue #17・ドロップダウンの足場） | 🚧（PR #18・ユーザー確認待ち） | doc/plan-p18-dom-append-select.md | 実装済・build 緑 + opt-in ブラウザテスト 3 件緑（ChromeHeadless・mutation で歯確認済）。caret CSS は射程外（アプリ側のまま）。詳細: plan §1 |
| P19 | icon プラグイン改善（Issue #19・dist 複数指定 / 残骸混入防止 / EXIF Orientation） | 🚧（実装済・ユーザー確認待ち） | doc/plan-p19-icon-issue-19.md | 実装済・jvmTest 24 緑 + scratch 実証（2 dist 焼き/残骸遮断/赤バンドで時計 90°確認）。次=PR→Konpetomoide dev dist 実機。詳細: plan §1 |
| P20 | PWA アプリ名・ページタイトル gradle プロパティ化（`konpetolin.pwa.name`） | 🚧 | doc/plan-p20-app-name-title.md | 2027-01-02 起票（ユーザー要望）・方針確定（pwa プラグイン追加・name 1 本で title+manifest 駆動・プレゼン射程外）。詳細: plan §1 |
| CH-1 | audit 番人リスト補強（後発 module 3 本）+ bump 反復赤（BuildInfo EOF 空行）解消 | ✅（2026-12-31 PR #8 マージ済） | 知見: doc/kb-build-locking.md §B-3 | 番人リスト補完＋規約行を agents.md へ（負荷検出の実測手順も §B-3 に）。EOF 空行漂移は P13 ピン由来の反復 bug で、v0.4.0 でも再発→PR #12 で正規化。抜本策=修正済タグへのピン切替（P13 の計画中ステップ） |
| BT-1 | browser test opt-in の口（実ブラウザ挙動の部品のみ・HashRouter から） | ✅（2026-12-31 ユーザー確認 OK） | 知見: doc/kb-wasm-bridge.md §B-20 | 2026-12-31 ユーザー指示「ブラウザテスト追加すべきところを調べつつ追加を進めてよい」の調査結果: 候補は wasmJsMain のうち実ブラウザ挙動が射程の `HashRouter` のみ（純ロジックは jvmTest のまま=B-9・Dialog 等は目視ゲート維持が妥当）。形=既定無効維持（D-12・build/CI は Chrome 不要）+ `-Pkonpetolin.browserTests=true` の明示 opt-in（konpetolin-ui）。HashRouterBrowserTest 6 件 ChromeHeadless 159 緑・sync() 空実装 mutation で該当テスト赤の歯の確認済・lockfile/yarn.lock 漂移ゼロ。js() で HashChangeEvent 同期発火のため coroutines 不要 |

## 関連ドキュメント

- doc/plan-konpetolin.md（親計画・決定記録 D-U1〜D-U4・未決 U5）
- doc/kb-theme-palette.md（統一テーマ配色の決定記録・D-U5）
- doc/kb-build-locking.md（依存ロックと publish の落とし穴・P1）
- doc/kb-pwa-shell.md（PWA の殻の統合判断と教訓・P2）
- doc/kb-css-vocabulary.md（クラス語彙辞書と KP→KL 写像・P3）
- doc/kb-wasm-bridge.md（wasm/JS 橋の穴と教訓 B-x・P6 以降）
- doc/kb-serve.md（dev/prod 配信サーバの契約と教訓・P5）
- doc/kb-geom-gesture.md（座標写像・ジェスチャ数学の共通化判断・P6.8/P6.9）
- doc/kb-pwa-shell.md の隣: doc/kb-embed-mode.md（内蔵配り方の契約・P8）
- doc/kb-css-authoring.md（CSS 正書の書き方教訓・P9〜P11）
- doc/kb-color-ui.md（色指定 UI 統一の決定と落とし穴・P15）
- doc/kb-exif-image-meta.md（EXIF バイト交換の実測教訓・P17）
- doc/plan-reactive-frame-batch.md（reactive のフレーム束ね effectOfFrame・P14）

## 状態記号

⬜ 未着手 / 🚧 進行中 / 🔵 実装完了・後続/宿題あり（残作業は補足列に明記） / ✅ ユーザー確認 OK を受けた完了
