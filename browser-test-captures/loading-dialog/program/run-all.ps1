$ErrorActionPreference = "Stop"

$powerShellPath = (Get-Process -Id $PID).Path
$browserTestScript = Join-Path $PSScriptRoot "run-browser-test.ps1"
$evidenceScript = Join-Path $PSScriptRoot "run-evidence.ps1"

& $powerShellPath -NoProfile -File $browserTestScript
$testResult = $LASTEXITCODE
if ($testResult -eq 2) {
    exit 2
}

& $powerShellPath -NoProfile -File $evidenceScript
$evidenceResult = $LASTEXITCODE
if ($evidenceResult -ne 0) {
    exit $evidenceResult
}

exit $testResult
