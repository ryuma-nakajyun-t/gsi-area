# 検証処理中の予期しない例外を停止させる。
$ErrorActionPreference = "Stop"

# Java実行環境とMavenの固定パスを設定する。
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
$maven = "C:\tools\apache-maven-3.10.0-bin\apache-maven-3.10.0\bin\mvn.cmd"
# スクリプト配下のMavenプロジェクトを基準に実行する。
Set-Location $PSScriptRoot

# テスト仕様を生成し、必要なコンパイル成果物を準備する。
& $maven -q "-DskipTests" "compile" "exec:java" `
    "-Dexec.mainClass=jp.co.demo.evidence.CreateLoadingDialogTestSpecification"
if ($LASTEXITCODE -ne 0) {
    exit 2
}

# ブラウザテストをクリーンビルドで実行する。
& $maven -q "clean" "test"
if ($LASTEXITCODE -ne 0) {
    exit 1
}

exit 0
