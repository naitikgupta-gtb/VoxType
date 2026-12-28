param(
    [string]$Executable = (Join-Path $PSScriptRoot "dist\Voxtype-Windows.exe"),
    [switch]$DesktopShortcut
)

$ErrorActionPreference = "Stop"
$source = (Resolve-Path -LiteralPath $Executable).Path
$installDirectory = Join-Path $env:LOCALAPPDATA "Programs\Voxtype"
New-Item -ItemType Directory -Force -Path $installDirectory | Out-Null
$target = Join-Path $installDirectory "Voxtype.exe"
if ($source -ne $target) { Copy-Item -LiteralPath $source -Destination $target -Force }

$shell = New-Object -ComObject WScript.Shell
function New-VoxtypeShortcut([string]$Folder) {
    $link = $shell.CreateShortcut((Join-Path $Folder "Voxtype.lnk"))
    $link.TargetPath = $target
    $link.WorkingDirectory = $installDirectory
    $link.Description = "Voxtype voice dictation and typewriter"
    $link.Save()
}

New-VoxtypeShortcut ([Environment]::GetFolderPath("Programs"))
if ($DesktopShortcut) { New-VoxtypeShortcut ([Environment]::GetFolderPath("Desktop")) }
Write-Host "Voxtype installed for the current Windows user."
