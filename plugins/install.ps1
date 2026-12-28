# Phone3DMouse のアドインを、導入済みの Fusion / FreeCAD / Blender にコピーする。
$ErrorActionPreference = 'Stop'

$script:installed = 0

# Windowsの表示言語が日本語なら日本語、それ以外は英語で表示する
function Write-Message($Ja, $En) {
    if ([Globalization.CultureInfo]::CurrentUICulture.TwoLetterISOLanguageName -eq 'ja') { Write-Host $Ja } else { Write-Host $En }
}

function Copy-Plugin($Source, $Destination, $Label) {
    New-Item -ItemType Directory -Force -Path $Destination | Out-Null
    Copy-Item -Path (Join-Path $PSScriptRoot "$Source\*") -Destination $Destination -Force -Exclude '__pycache__'
    Copy-Item -Path (Join-Path $PSScriptRoot 'phone3dmouse_core.py') -Destination $Destination -Force
    Write-Message "導入しました: $Label -> $Destination" "Installed: $Label -> $Destination"
    $script:installed++
}

$fusion = Join-Path $env:APPDATA 'Autodesk\Autodesk Fusion 360\API\AddIns'
if (Test-Path $fusion) { Copy-Plugin 'fusion' (Join-Path $fusion 'Phone3DMouse') 'Autodesk Fusion' }

$freecad = Join-Path $env:APPDATA 'FreeCAD'
if (Test-Path $freecad) {
    # 1.1 以降は v1-1 のようなバージョン別フォルダを使う
    $roots = @($freecad) + @(Get-ChildItem $freecad -Directory -Filter 'v*-*' | ForEach-Object FullName)
    foreach ($root in $roots) { Copy-Plugin 'freecad' (Join-Path $root 'Mod\Phone3DMouse') 'FreeCAD' }
}

$blender = Join-Path $env:APPDATA 'Blender Foundation\Blender'
if (Test-Path $blender) {
    foreach ($version in Get-ChildItem $blender -Directory | Where-Object Name -Match '^\d+\.\d+$') {
        Copy-Plugin 'blender' (Join-Path $version.FullName 'scripts\addons\phone3dmouse') "Blender $($version.Name)"
    }
}

Write-Host ''
if ($script:installed -eq 0) {
    Write-Message '対応するCAD (Fusion / FreeCAD / Blender) が見つかりませんでした。' `
        'No supported CAD software (Fusion / FreeCAD / Blender) was found.'
    Write-Message 'インストール直後の場合は、CADを一度起動してから、もう一度実行してください。' `
        'If you have just installed it, start it once and then run this again.'
    Write-Message 'SolidCraft / SolidWorks / Inventor / Rhino / SketchUp はアドイン不要です。' `
        'SolidCraft / SolidWorks / Inventor / Rhino / SketchUp do not need an add-in.'
    return
}
Write-Message '起動中のCADは再起動してください。次のCADは、初回だけ有効化が必要です。' `
    'Restart your CAD software if it is running. These need to be enabled once:'
Write-Message '  Fusion  : Shift+S ->「アドイン」で Phone3DMouse を実行し、「起動時に実行」をオン' `
    '  Fusion  : Shift+S -> Add-Ins -> run Phone3DMouse and turn on Run on Startup'
Write-Message '  Blender : 編集 -> プリファレンス -> アドオン で Phone3DMouse にチェック' `
    '  Blender : Edit -> Preferences -> Add-ons -> check Phone3DMouse'
