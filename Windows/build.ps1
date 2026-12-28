param(
    [string]$Python = "python",
    [string]$DistPath = (Join-Path $PSScriptRoot "dist"),
    [string]$WorkPath = (Join-Path $PSScriptRoot "build"),
    [switch]$SelfTest,
    # Use the interpreter given in -Python as-is (no venv, no installs).
    [switch]$SkipVenv
)

$ErrorActionPreference = "Stop"
$repository = Split-Path -Parent $PSScriptRoot
$resources = Join-Path $repository "Resources"
$specPath = Join-Path $WorkPath "spec"
New-Item -ItemType Directory -Force -Path $specPath, $DistPath | Out-Null

# Build inside a private venv so the system Python never needs anything
# installed. Reuses the same Windows\.venv the app runs from.
if (-not $SkipVenv) {
    $venvDir = Join-Path $PSScriptRoot ".venv"
    if (-not (Test-Path (Join-Path $venvDir "Scripts\python.exe"))) {
        Write-Host "Creating build venv at $venvDir ..."
        & $Python -m venv $venvDir
        if ($LASTEXITCODE -ne 0) { throw "Could not create the build venv." }
    }
    $Python = Join-Path $venvDir "Scripts\python.exe"
    Write-Host "Installing build dependencies ..."
    & $Python -m pip install --disable-pip-version-check -q `
        -r (Join-Path $PSScriptRoot "requirements.txt")
    & $Python -m pip install --disable-pip-version-check -q "pyinstaller>=6,<7"
    if ($LASTEXITCODE -ne 0) { throw "Installing build dependencies failed." }
    Write-Host "Build dependencies ready."
}

Push-Location $PSScriptRoot
try {
    $buildArguments = @(
        "-m", "PyInstaller", "--noconfirm", "--onefile", "--windowed",
        "--name", "Voxtype-Windows", "--exclude-module", "numpy",
        "--icon", (Join-Path $resources "AppIcon-Source.png"),
        "--add-data", "$(Join-Path $resources 'AppIcon-Source.png');Resources",
        "--add-data", "$(Join-Path $resources 'Fonts');Resources/Fonts",
        "--add-data", "$(Join-Path $repository 'Info.plist');Resources",
        "--add-data", "$(Join-Path $repository 'LICENSE');Resources",
        "--add-data", "$(Join-Path $repository 'ThirdPartyNotices.md');Resources",
        "--collect-data", "text_unidecode",
        "--collect-binaries", "uiautomation",
        "--distpath", $DistPath, "--workpath", $WorkPath, "--specpath", $specPath
    )
    foreach ($dependency in @("sounddevice", "cffi", "uiautomation", "comtypes", "pystray", "pillow", "keyring",
        "pycaw", "websocket-client", "text-unidecode", "pywin32", "pywin32-ctypes")) {
        $buildArguments += @("--copy-metadata", $dependency)
    }
    $buildArguments += (Join-Path $PSScriptRoot "app.py")
    & $Python @buildArguments
    if ($LASTEXITCODE -ne 0) { throw "Voxtype build failed ($LASTEXITCODE)." }

    if ($SelfTest) {
        $executable = Join-Path $DistPath "Voxtype-Windows.exe"
        $testLog = Join-Path $WorkPath "self-test.log"
        $env:VOXTYPE_SELF_TEST_LOG = $testLog
        try {
            $test = Start-Process -FilePath $executable -ArgumentList "--self-test" -WindowStyle Hidden -PassThru -Wait
            if ($test.ExitCode -ne 0) {
                if (Test-Path -LiteralPath $testLog) { Get-Content -LiteralPath $testLog }
                throw "Frozen Voxtype smoke test failed ($($test.ExitCode))."
            }
        }
        finally {
            Remove-Item Env:VOXTYPE_SELF_TEST_LOG -ErrorAction SilentlyContinue
        }
        Write-Host "Frozen Voxtype smoke test passed."
    }
}
finally {
    Pop-Location
}
