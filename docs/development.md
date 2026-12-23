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
.\app\build\install\mova3d\bin\mova3d.bat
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
keytool -genkeypair -v -keystore "$HOME\mova3d.jks" -alias mova3d -keyalg RSA -keysize 4096 -validity 10000
```

GitHubのリポジトリの Settings → Secrets and variables → Actions に、次の3つを登録します。

| 名前 | 値 |
|---|---|
| `MOVA3D_KEYSTORE_BASE64` | 下のコマンドでクリップボードに入る文字列 |
| `MOVA3D_KEYSTORE_PASSWORD` | 鍵を作るときに決めたパスワード |
| `MOVA3D_KEY_ALIAS` | `mova3d` |

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\mova3d.jks")) | Set-Clipboard
```

### 公開のたびに

1. `gradle.properties` の `mova3dVersion` を上げてコミットする
2. 同じ番号のタグをpushする

   ```powershell
   git tag v1.0.0
   ```

   ```powershell
   git push origin v1.0.0
   ```

3. GitHub Actionsが作ったReleaseの下書きを確認し、公開する

`installDebug` で入れたアプリとは署名が違うため、配布用APKを入れる前に一度アンインストールしてください。
