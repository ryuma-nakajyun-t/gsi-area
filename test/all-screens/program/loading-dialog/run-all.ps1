# 子スクリプトの結果を明示的に検査する。
$ErrorActionPreference = "Stop"

# 同じPowerShell実行ファイルでブラウザテストと証跡生成を呼ぶ。
$powerShellPath = (Get-Process -Id $PID).Path
$browserTestScript = Join-Path $PSScriptRoot "run-browser-test.ps1"
$evidenceScript = Join-Path $PSScriptRoot "run-evidence.ps1"

# 先にブラウザテストを実行し、環境エラーは即時終了する。
& $powerShellPath -NoProfile -File $browserTestScript
$testResult = $LASTEXITCODE
if ($testResult -eq 2) {
    exit 2
}

# テスト成功後に証跡生成を実行し、終了コードを伝播する。
& $powerShellPath -NoProfile -File $evidenceScript
$evidenceResult = $LASTEXITCODE
if ($evidenceResult -ne 0) {
    exit $evidenceResult
}

exit $testResult
