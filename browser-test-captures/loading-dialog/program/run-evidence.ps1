$ErrorActionPreference = "Stop"

$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
$maven = "C:\tools\apache-maven-3.10.0-bin\apache-maven-3.10.0\bin\mvn.cmd"
Set-Location $PSScriptRoot

& $maven -q "-DskipTests" "compile" "exec:java" `
    "-Dexec.mainClass=jp.co.demo.evidence.CreateLoadingDialogEvidence"
exit $LASTEXITCODE
