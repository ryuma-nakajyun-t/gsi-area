param(
    [string]$PdfDirectory = (Join-Path $PSScriptRoot 'data\menseki-pdf'),
    [string]$SqlOutputPath = (
        Join-Path $PSScriptRoot '..\..\springboot-area\database\03_import_historical_area.sql'
    ),
    [int]$Dpi = 300
)

$ErrorActionPreference = 'Stop'
$projectDirectory = $PSScriptRoot
$pdfRoot = [System.IO.Path]::GetFullPath($PdfDirectory)
$output = [System.IO.Path]::GetFullPath($SqlOutputPath)
$targetDirectory = Join-Path $projectDirectory 'target'
$classPathFile = Join-Path $targetDirectory 'classpath.txt'
$ocrDirectory = Join-Path $targetDirectory 'ocr'
$tsvPath = Join-Path $targetDirectory 'all-surveys.tsv'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'

if (-not (Test-Path -LiteralPath $pdfRoot -PathType Container)) {
    throw "PDF directory not found: $pdfRoot"
}
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) {
    throw "Java executable not found at $java. Set JAVA_HOME to JDK 21."
}

Push-Location $projectDirectory
try {
    & mvn -q -DskipTests package dependency:build-classpath "-Dmdep.outputFile=$classPathFile"
    if ($LASTEXITCODE -ne 0) {
        throw "Building the PDF importer failed with exit code $LASTEXITCODE."
    }
} finally {
    Pop-Location
}

$pdfFiles = Get-ChildItem -LiteralPath $pdfRoot -Filter 'GSI-menseki????????.pdf' |
    Sort-Object Name
if ($pdfFiles.Count -eq 0) {
    throw "No main survey PDFs found in $pdfRoot."
}

$classPath = (Join-Path $targetDirectory 'classes') + ';' +
    (Get-Content -Raw -LiteralPath $classPathFile).Trim()
$summary = @(& $java -cp $classPath jp.co.demo.gsi.menseki.PdfTextInspector $pdfRoot 2>&1)
if ($LASTEXITCODE -ne 0) {
    throw "Inspecting survey PDFs failed with exit code $LASTEXITCODE."
}

New-Item -ItemType Directory -Path $ocrDirectory -Force | Out-Null
$scannedCount = 0
foreach ($line in $summary) {
    if ([string]$line -match '^(?<file>GSI-menseki\d{8}\.pdf) pages=\d+ characters=(?<characters>\d+)$') {
        if ([int]$Matches.characters -lt 10000) {
            $pdf = Join-Path $pdfRoot $Matches.file
            $ocrText = Join-Path $ocrDirectory ([System.IO.Path]::ChangeExtension($Matches.file, '.txt'))
            & (Join-Path $projectDirectory 'ocr-scanned-pdf.ps1') `
                -PdfPath $pdf -OutputTextPath $ocrText -Dpi $Dpi
            $scannedCount++
        }
    }
}

& $java -cp $classPath jp.co.demo.gsi.menseki.PdfSurveyExtractor `
    $pdfRoot $tsvPath $ocrDirectory
if ($LASTEXITCODE -ne 0) {
    throw "Extracting area data failed with exit code $LASTEXITCODE."
}

$outputDirectory = Split-Path -Parent $output
if ($outputDirectory) {
    New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null
}
& $java -cp $classPath jp.co.demo.gsi.menseki.HistoricalAreaSqlGenerator $tsvPath $output
if ($LASTEXITCODE -ne 0) {
    throw "Generating the historical SQL import failed with exit code $LASTEXITCODE."
}

Write-Output "Processed $($pdfFiles.Count) main PDFs; OCR applied to $scannedCount."
Write-Output "Import SQL: $output"
