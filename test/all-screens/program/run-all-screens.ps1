$ErrorActionPreference = "Stop"

$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
$maven = "C:\tools\apache-maven-3.10.0-bin\apache-maven-3.10.0\bin\mvn.cmd"
$springBootDirectory = "C:\git\gsi-area\springboot-area"
$baseUrl = "http://localhost:8080"
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/prefdb"
if (-not $env:DB_USERNAME) {
    $env:DB_USERNAME = "pref_app"
}

Set-Location $PSScriptRoot

$appRunning = $false
try {
    $response = Invoke-WebRequest -Uri $baseUrl -UseBasicParsing -TimeoutSec 3
    $appRunning = (($response.StatusCode -ge 200) -and ($response.StatusCode -lt 500))
}
catch {
    $appRunning = $false
}

if (-not $appRunning) {
    Write-Host "Starting Spring Boot application..."
    $arguments = "-q spring-boot:run"
    Start-Process -FilePath $maven -ArgumentList $arguments -WorkingDirectory $springBootDirectory -WindowStyle Minimized

    $started = $false
    for ($attempt = 1; $attempt -le 60; $attempt++) {
        Start-Sleep -Milliseconds 500
        try {
            $response = Invoke-WebRequest -Uri $baseUrl -UseBasicParsing -TimeoutSec 3
            if (($response.StatusCode -ge 200) -and ($response.StatusCode -lt 500)) {
                $started = $true
                break
            }
        }
        catch {
            $started = $false
        }
    }

    if (-not $started) {
        Write-Error "Spring Boot application did not start within 30 seconds."
        exit 2
    }
}

$captureArguments = "-q", "-DskipTests", "compile", "exec:java", "-Dexec.mainClass=jp.co.demo.evidence.AllScreensCapture"
& $maven $captureArguments
exit $LASTEXITCODE
