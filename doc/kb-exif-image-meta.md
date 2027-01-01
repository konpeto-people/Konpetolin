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
