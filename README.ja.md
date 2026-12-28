# Phone3DMouse

[English](README.md) | 日本語

Android端末を、3D CAD用の左手デバイス（3Dマウスの代用品）にするアプリです。
右手でマウスを使いながら、左手のスマホで視点を回したり動かしたりできます。

```
スマホ ──Wi-Fi / USB──> PCの Phone3DMouse.exe ─┬─> CADのアドイン … カメラを直接操作
                                               └─> マウス操作の代行 … アドインのないCAD
```

操作は、PCで最前面にあるアプリへ自動的に届きます。対象外のアプリには何も送りません。

| ソフト | 方式 | 右手のマウスと同時に使えるか |
|---|---|---|
| SolidCraft | 標準のデバイス連携機能 | 使える（カーソルは動かない） |
| Fusion / FreeCAD / Blender | 専用アドイン | 使える（カーソルは動かない） |
| SolidWorks / Inventor / Rhino / SketchUp | マウス代行 | 視点操作中だけカーソルを借り、終わると元の位置へ戻す |

Fusion / FreeCAD / Blender / SolidCraft は動作確認済みです。SolidWorks / Inventor / Rhino / SketchUp は、実際のソフトではまだ確認していません。
うまく動かない場合は、[Issues](../../issues) で知らせてください。

## 必要なもの

- Windows 10 / 11（64ビット）のPC
- Android 8.0以降のスマホ
- 両方がつながる同じWi-Fi（USBでも使えます）

## はじめかた

### 1. ダウンロードする

[ダウンロードページ](../../releases/latest)から、次の2つを入手します。

| ファイル | 使う場所 |
|---|---|
| `Phone3DMouse-windows-○○.zip` | PC。右クリック →「すべて展開」で展開します |
| `Phone3DMouse-android-○○.apk` | スマホ。スマホのブラウザでダウンロードして開きます |

スマホで「不明なアプリのインストール」の確認が出たら、使っているブラウザに許可してください。

### 2. CADの準備をする

| 使うCAD | すること |
|---|---|
| Fusion / Blender / FreeCAD | 展開したフォルダの `install-plugins.bat` をダブルクリックし、CADを再起動 |
| SolidCraft | 下の設定をオンにする |
| SolidWorks / Inventor / Rhino / SketchUp | 何もしなくてよい |

次のCADは、初回だけ設定が必要です。

- **Fusion**: `Shift+S` →「アドイン」で Phone3DMouse を実行し、「起動時に実行」をオン
- **Blender**: 編集 → プリファレンス → アドオン で Phone3DMouse にチェック
- **SolidCraft**: 環境設定の入力（Input）ページにある3Dマウス（3D mouse）の欄で
  「このコンピューター上のデバイスアプリで操作」
  （英語表示では Navigate with a device app on this computer）をオン。ポートは初期値の 8765 のままにします。
  回転の中心・軸の反転・速度なども同じ画面の3Dマウス設定で変えられます。

### 3. PCで起動する

`Phone3DMouse.exe` をダブルクリックすると、6桁のPINが表示されます。使っている間は、この画面を開いたままにします。

- 「WindowsによってPCが保護されました」と出たら、「詳細情報」→「実行」を押します（署名のない個人製アプリに出る表示です）。
- ファイアウォールの確認が出たら、「プライベートネットワーク」を許可します。

### 4. スマホとつなぐ

1. スマホで Phone3DMouse を開きます。初回は設定画面が出て、自動でPCを探します。
2. PCに表示されたPINを入力し、「保存して接続」を押します。

CADを最前面にすると、スマホの左上にそのCADの名前が出ます。これで準備は完了です。
2回目からは `Phone3DMouse.exe` とスマホのアプリを開くだけでつながります。

## 操作

| 指 | 動き |
|---|---|
| 1本 | 回転 |
| 2本でドラッグ | 平行移動 |
| 2本でピンチ | ズーム |
| 2本でひねる | 画面内の傾き（アドイン方式のみ） |

待機中は操作の図解を表示し、触れている間は手元の立方体が同じ向きに動きます。
立方体は操作の向きを示す目安で、CADの現在の視点とは連動しません。

- **スティック式**: 触れた位置からずらしている間、動き続けます。3Dマウスに近い操作感です。
- **パッド式**: 指を動かした分だけ動きます。

## マウス代行の割り当てを変える・CADを追加する

`%USERPROFILE%\.phone3dmouse\profiles.properties` に書き、Phone3DMouse.exe を起動し直します。書式と標準の割り当ては
[profiles.properties](app/src/main/resources/profiles.properties) を見てください。

```properties
mycad.orbit=shift+middle
mycad.pan=middle
mycad.zoom=wheel
mycad.view.fit=f
```

## 困ったとき

- **PCが見つからない・つながらない**: スマホとPCが同じWi-Fiか確認してください。来客用（ゲスト）Wi-Fiではつながらないことがあります。
  PCのネットワークが「パブリック」だとブロックされるので、Windowsの設定 → ネットワークとインターネット で「プライベート」にします。
- **見つからないがWi-Fiは同じ**: PCの画面に出ているアドレスを、スマホの設定に直接入力してください。
- **「PINの間違いが続きました」と出る**: 5回間違えると、正しいPINも1分間受け付けません。待ってからやり直してください。
- **「対象外のアプリ」と出る**: CADの画面を一度クリックして最前面にしてください。
  SolidCraftでは、「CADの準備をする」の設定がオンで「接続済み」と表示されているかも確認してください。
- **「起動できませんでした」と出る**: Phone3DMouseが既に起動していないか確認してください。ほかのアプリが8080番ポートを使っている場合は、
  `Phone3DMouse.exe 8090` のように番号を付けて起動し、スマホにも `アドレス:8090` と入力します（「PCを探す」は使えません）。
- **CADを管理者として実行している**: Windowsの制限でマウス代行が届きません。Phone3DMouse.exe も管理者として起動してください。
- **PINを変えたい**: `%USERPROFILE%\.phone3dmouse\pin.txt` を消して起動し直します。
- **Wi-Fiを使わずUSBでつなぎたい**: スマホのUSBデバッグを有効にしてつなぎ、
  [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) の `adb` で次を実行します。
  スマホの設定では、アドレスに `127.0.0.1:8080` と入力します。

  ```powershell
  adb reverse tcp:8080 tcp:8080
  ```

## 安全に使うために

通信は暗号化していません。自宅など、信頼できるネットワークで使ってください。
PINを知っている人は、同じネットワークからCADの視点を操作できます。PINは他人に見せないでください。

## 開発者向け

ソースからのビルド、テスト、配布物の作り方は [docs/development.md](docs/development.md) にあります。
同梱しているソフトウェアのライセンスは [THIRD_PARTY.md](THIRD_PARTY.md) を見てください。

## ライセンス

[MIT License](LICENSE)
