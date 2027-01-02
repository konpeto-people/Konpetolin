# kb: 画像メタデータ（EXIF バイト交換）— 出典 P17・2027-01-01

`app.konpetolin.image`（`:konpetolin-dom`・plan `plan-p17-exif-meta.md`）の実測教訓。append-only。

## 1. exiftool 不在で EXIF を第三者検証する口（出典 P17・2027-01-01 実測）

- **`mdls` は対象ファイルの EXIF インポータを走らせない**ことがある（tmp 配下の実測で
  `kMDItemContentCreationDate`=ファイル生成時刻・`kMDItemLatitude/Longitude`=null に化けた）。
  **`mdimport -t -d3 <file>`** がその場でインポート結果をダンプして EXIF 由来属性が出る:
  ```
  kMDItemContentCreationDate = "2026-12-30 00:08:07 +0000";  ← DateTimeOriginal をローカル(JST)と解釈し UTC 表示
  kMDItemLatitude = "35.68123666666666"; kMDItemLongitude = "139.767125";
  ```
- 本ビルダー（`app.konpetolin.image`）の注入 JPEG を macOS 純正インポータが正しく読めることを
  これで確認した（sips は EXIF を読まない/書かないので検証器にならない）。exiftool が要る案件は
  別途ユーザー導入可否（plan §4-2）。

## 2. バイト操作の実装バグ 3 個（全部テストで固定済・出典 P17）

- **LE の u32 読みは語順が逆**: `u16 2 つ連結`を BE 同款に `先頭word shl 16` すると LE では上下語が
  入れ替わり、IFD0 オフセット 8 が 524288 化して全滅する（BE だけ通って LE 全滅の症状がサイン）。
- **JPEG APP1 の payload 範囲は `[マーカー+4, segEnd)`**: セグメント長 2 バイトは payload の**外**
  （マーカー直後）。`segEnd-2` と末尾を切ると TIFF の最後（GPS IFD）だけが欠け、
  「日時だけ生きて GPS が消える」一見まともな壊れ方になる（境界検査が厳密なパーサほど静かに部分欠落する）。
- **HEIF `iinf` の子箱起点は fullbox の後ろ**: `[size][type]` のさらに version+flags 4 バイト、
  さらに entry_count（v0=u16/v1=u32）の後ろが `infe` 列。v0/v1 で起点が違う（v0=+14 / v1=+16）。

## 3. 「ブラウザ委譲」との射程（出典 P17・議論確定 2027-01-01）

- `kb-geom-gesture.md` §2「EXIF（両側『ブラウザ委譲』が正）」の射程は**デコード時の向き適用のみ**
  （`imageOrientation=from-image`）。日時・GPS の**メタデータバイト読書きは委譲先に口が無い**
  （`createImageBitmap` は日時を出さない・`canvas.toBlob` はメタデータを載せない）ので非衝突。
- 整合条件として**注入 EXIF に Orientation を焼かない**（canvas 出力はピクセルが既に表示向き、
  焼いたら二重適用）。詳細論証は `plan-p17-exif-meta.md` §0。

## 4. 実写 HEIC 最終審（出典 P17・2027-01-01・ユーザー提供実写 3.6MB burst/grid）

- **`iloc` の sizes block に iPhone 実写形がある**: 仕様（ISO 14496-12）は
  `offset|length nibble / base / index|reserved` の **3 バイト**だが、実写は
  `44 00` の **2 バイト**（index/reserved バイト無し）+ item_count。
  box size 1920 = 8+4+2+2+119×16 の arithmetic で確定。**両形を試して、
  「全 item を読んで消費がちょうど box 終端に着地」した方を採用**する実装にした
  （誤形では消費が 1 バイトずれて必ず落ちる）。
- **合成 fixture は生産コードと同じ誤解を焼き付けていた**（4 バイト u8 形）。
  合成テスト全緑のまま実写で全滅 = plan §7 の予言どおり。バイト仕様は実写が命。
- 実写で通った構造: `meta`(v0) 子 8 個・`iinf`(v0・infe v2×120)・EXIF item id=120・
  `iloc`(v1・offset/length 4B)・**mdat が 64bit largeness**・EXIF は construction 0（mdat 絶対）。
  meta 内 `idat` は別 item（mime）のもので indicator が idat 範囲外 → 誤読しなかった。
- 突合（`mdimport -t -d3`）: our パース `2026:12:12 10:09:42` = Spotlight
  `2026-12-12 01:09:42 +0000`（JST→UTC 変換込みで一致）。GPS は緯度一致・
  経度差 5.6e-7°（≒0.06 m・RATIONAL 変換精度差）で一致。

## 5. ImageIO は EXIF Orientation を無視する（icon-gradle・JVM ビルド側・出典 P19・2027-01-02 実測）

P17 の本体外（`icon-gradle` の JVM 標準 ImageIO 経路）の実測。ブラウザ側 `app.konpetolin.image` とは別物。

- **Java ImageIO の `read` は Orientation を適用しない**（スマホ JPEG をそのまま焼くと回転したまま）。
  Issue #19-③ で APP1（JPEG）/ eXIf（PNG）の IFD0 `0x0112` を純 Kotlin で読む自前実装にした
  （`ExifOrientation`・追加依存なし。壊れ/非対応は null で描画を続けられる）
- **向き通説の方向検証（exiftool 不在）**:*向き不明なピクセル検査では通説（6=時計 90° で直す・
  chromium/Android 準拠）をバイトだけでは証明できない。実測手順: 白地に**赤バンドを上部へ描いた
  JPEG** を作り、SOI の直後に APP1（Orientation=6）を注入 → プラグインを走らせ、出力 PNG の
  上端/右端の赤ピクセル数を数える（右に赤が寄れば時計 90°適用済み）。
  実測 `redTop=58 redRight=192` → 時計 90° 適用を確認
- **APP1 注入は任意の実 JPEG に効く**:ImageIO が実際にデコードできるファイルが要るとき、
  sips/Pillow/exiftool なしで `SOI + APP1("Exif\0\0"+TIFF) + 残り` の連結だけで
  Orientation 付きテスト画像が作れる（本 kb §1 の tmp 罠とは無関係に読める）
- 向きは**正規化（センター クリップ）より前**に適用する。5..8 は幅高さが入れ替わるため、
  適用後寸法で `IconNorm.squareSide`（短い辺下限 180）を判定するのが正しい順序
