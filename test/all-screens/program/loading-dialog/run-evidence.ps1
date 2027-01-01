# 証跡生成中の予期しない例外を停止させる。
$ErrorActionPreference = "Stop"

# 証跡生成で使用するJava実行環境とMavenを設定する。
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
$maven = "C:\tools\apache-maven-3.10.0-bin\apache-maven-3.10.0\bin\mvn.cmd"
# 証跡生成対象のMavenプロジェクトへ移動する。
Set-Location $PSScriptRoot

# 証跡生成用クラスをコンパイルして実行する。
& $maven -q "-DskipTests" "compile" "exec:java" `
    "-Dexec.mainClass=jp.co.demo.evidence.CreateLoadingDialogEvidence"
exit $LASTEXITCODE
