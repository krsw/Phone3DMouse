# 開発者向けの説明

## 構成

| フォルダ | 内容 |
|---|---|
| `app/` | PCの受信サーバー (Kotlin / JVM) |
| `android/` | スマホのアプリ (Kotlin) |
| `plugins/` | Fusion / FreeCAD / Blender のアドイン (Python) |
| `packaging/` | 配布用zipに入れるファイル |

## ソースから動かす

JDK 17以降とAndroid SDKが必要です。Android Studioを入れると両方そろいます。
SDKの場所は、Android Studioでこのフォルダを開くと自動で設定されます。

PCの受信サーバー:

```powershell
.\gradlew.bat :app:installDist
```

```powershell
.\app\build\install\phone3dmouse\bin\phone3dmouse.bat
```

スマホのアプリ (USBデバッグを有効にして接続):

```powershell
.\gradlew.bat :android:installDebug
```

CADのアドイン:

```powershell
powershell -ExecutionPolicy Bypass -File plugins\install.ps1
```

## テスト

```powershell
.\gradlew.bat :app:test :android:testDebugUnitTest
```

```powershell
python plugins\tests\test_core.py
```

## 配布物を作る

Windows用のzipは `app\build\release` にできます。

```powershell
.\gradlew.bat :app:windowsZip
```

### 初回だけ: 署名鍵の準備

配布用APKには署名鍵が必要です。**鍵をなくすと、利用者はアプリを更新できなくなります。**
リポジトリの外に保管し、バックアップを取ってください。パスワードは実行中に聞かれます。

```powershell
keytool -genkeypair -v -keystore "$HOME\phone3dmouse.jks" -alias phone3dmouse -keyalg RSA -keysize 4096 -validity 10000
```

GitHubのリポジトリの Settings → Secrets and variables → Actions に、次の3つを登録します。

| 名前 | 値 |
|---|---|
| `PHONE3DMOUSE_KEYSTORE_BASE64` | 下のコマンドでクリップボードに入る文字列 |
| `PHONE3DMOUSE_KEYSTORE_PASSWORD` | 鍵を作るときに決めたパスワード |
| `PHONE3DMOUSE_KEY_ALIAS` | `phone3dmouse` |

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\phone3dmouse.jks")) | Set-Clipboard
```

### 公開のたびに

1. `gradle.properties` の `phone3dmouseVersion` を上げてコミットする
2. 同じ番号のタグをpushする

   ```powershell
   git tag v1.0.0
   ```

   ```powershell
   git push origin v1.0.0
   ```

3. GitHub Actionsが作ったReleaseの下書きを確認し、公開する

`installDebug` で入れたアプリとは署名が違うため、配布用APKを入れる前に一度アンインストールしてください。
