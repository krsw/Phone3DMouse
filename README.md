# Phone3DMouse

English | [日本語](README.ja.md)

Phone3DMouse turns your Android phone into a left-hand controller for 3D CAD, as a stand-in for a 3D mouse.
Rotate, pan and zoom the view with your left hand on the phone while your right hand stays on the mouse.

```
Phone ──Wi-Fi / USB──> Phone3DMouse.exe on your PC ─┬─> CAD add-in ........ moves the camera directly
                                                    └─> Mouse emulation ... for CAD without an add-in
```

Your gestures go to whichever app is in front on the PC. Nothing is sent to unsupported apps.

| Software | Method | Can you use the mouse at the same time? |
|---|---|---|
| SolidCraft | Built-in device support | Yes (the cursor does not move) |
| Fusion / FreeCAD / Blender | Add-in | Yes (the cursor does not move) |
| SolidWorks / Inventor / Rhino / SketchUp | Mouse emulation | The cursor is borrowed while you move the view, then returns to where it was |

Fusion, FreeCAD, Blender and SolidCraft have been tested. SolidWorks, Inventor, Rhino and SketchUp have not yet been tested with the actual software.
If something does not work, please let us know in [Issues](../../issues).

## What you need

- A PC with 64-bit Windows 10 or 11
- A phone with Android 8.0 or later
- Both on the same Wi-Fi network (USB also works)

The app and the PC program appear in Japanese if your device is set to Japanese, and in English otherwise.

## Getting started

### 1. Download

Get these two files from the [download page](../../releases/latest).

| File | Where to use it |
|---|---|
| `Phone3DMouse-windows-<version>.zip` | PC. Right-click it and choose Extract All |
| `Phone3DMouse-android-<version>.apk` | Phone. Download it in your phone's browser and open it |

If your phone asks about installing unknown apps, allow it for the browser you are using.

### 2. Set up your CAD software

| CAD software | What to do |
|---|---|
| Fusion / Blender / FreeCAD | Double-click `install-plugins.bat` in the extracted folder, then restart the CAD software |
| SolidCraft | Turn on the setting described below |
| SolidWorks / Inventor / Rhino / SketchUp | Nothing |

These need to be set up once:

- **Fusion**: press `Shift+S`, open Add-Ins, run Phone3DMouse and turn on Run on Startup.
- **Blender**: go to Edit → Preferences → Add-ons and check Phone3DMouse.
- **SolidCraft**: in Preferences, open the Input page and find the 3D mouse section.
  Turn on "Navigate with a device app on this computer" and leave the port at its default, 8765.
  You can also change the rotation center, axis directions and speed there.

### 3. Start it on your PC

Double-click `Phone3DMouse.exe`. It shows a 6-digit PIN. Keep this window open while you use it.

- If you see "Windows protected your PC", click More info → Run anyway. Windows shows this for apps that are not code-signed.
- If the firewall asks, allow access on private networks.

### 4. Connect your phone

1. Open Phone3DMouse on your phone. The first time, it opens Settings and looks for your PC automatically.
2. Enter the PIN shown on your PC and tap Save and connect.

Bring your CAD software to the front. When its name appears at the top left of the phone screen, you are ready.
From then on, just open `Phone3DMouse.exe` and the phone app, and they connect by themselves.

## Gestures

| Fingers | Movement |
|---|---|
| 1 finger | Rotate |
| Drag with 2 fingers | Pan |
| Pinch with 2 fingers | Zoom |
| Twist 2 fingers | Roll the view (not available with mouse emulation) |

The pad shows a guide to the gestures when idle. While you touch it, a cube on the phone moves in the same direction.
The cube only shows the direction of your gesture. It does not follow the current view in your CAD software.

- **Stick mode**: the view keeps moving while your finger is away from where it first touched. This feels closer to a 3D mouse.
- **Pad mode**: the view moves only as far as your finger does.

## Changing mouse emulation or adding CAD software

Write your settings in `%USERPROFILE%\.phone3dmouse\profiles.properties` and restart Phone3DMouse.exe.
See [profiles.properties](app/src/main/resources/profiles.properties) for the format and the defaults.

```properties
mycad.orbit=shift+middle
mycad.pan=middle
mycad.zoom=wheel
mycad.view.fit=f
```

## Troubleshooting

- **The PC is not found, or the phone cannot connect**: check that both are on the same Wi-Fi network. Guest Wi-Fi often blocks this.
  Windows may also block the connection if the network is set to Public. Change it to Private in Settings → Network & internet.
- **Same Wi-Fi, but the PC is still not found**: type the address shown on the PC into Settings on the phone.
- **"Too many wrong PINs"**: after 5 wrong tries, even the correct PIN is refused for 1 minute. Wait, then try again.
- **"Unsupported app"**: click the CAD window once to bring it to the front.
  For SolidCraft, also check that the setting in "Set up your CAD software" is on and shows as connected.
- **"Could not start"**: check whether Phone3DMouse is already running. If another app uses port 8080, start it with a different
  number, such as `Phone3DMouse.exe 8090`, and enter `address:8090` on the phone. Find PC does not work in this case.
- **Your CAD software runs as administrator**: Windows blocks mouse emulation from reaching it. Run Phone3DMouse.exe as administrator too.
- **You want a new PIN**: delete `%USERPROFILE%\.phone3dmouse\pin.txt` and restart Phone3DMouse.exe.
- **You want to use USB instead of Wi-Fi**: turn on USB debugging on the phone, connect it, and run this with `adb` from the
  [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools).
  Then enter `127.0.0.1:8080` as the address on the phone.

  ```powershell
  adb reverse tcp:8080 tcp:8080
  ```

## Staying safe

The connection is not encrypted. Use it on a network you trust, such as your home network.
Anyone on the same network who knows the PIN can move your CAD view, so keep the PIN to yourself.

## For developers

See [docs/development.md](docs/development.md) (in Japanese) for building from source, testing and making releases.
Licenses of the bundled software are listed in [THIRD_PARTY.md](THIRD_PARTY.md).

## License

[MIT License](LICENSE)
