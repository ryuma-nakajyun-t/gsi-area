param(
    [string]$OutputDirectory = (
        Join-Path $PSScriptRoot 'data\menseki-pdf'
    ),
    [switch]$ListOnly
)

$ErrorActionPreference = 'Stop'
$sourcePage = 'https://www.gsi.go.jp/KOKUJYOHO/OLD-MENCHO-title.htm'
$outputRoot = [IO.Path]::GetFullPath($OutputDirectory)

function Test-PdfFile {
    param([Parameter(Mandatory = $true)][string]$Path)

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        return $false
    }

    $stream = [IO.File]::OpenRead($Path)
    try {
        if ($stream.Length -lt 5) {
            return $false
        }
        $header = New-Object byte[] 5
        return $stream.Read($header, 0, $header.Length) -eq $header.Length `
            -and [Text.Encoding]::ASCII.GetString($header) -eq '%PDF-'
    } finally {
        $stream.Dispose()
    }
}

$page = Invoke-WebRequest `
    -Uri $sourcePage `
    -UseBasicParsing `
    -TimeoutSec 60 `
    -UserAgent 'GsiAreaHistoricalPdfDownloader/1.0'

$pdfUrls = New-Object 'System.Collections.Generic.SortedDictionary[string,string]' `
    ([StringComparer]::OrdinalIgnoreCase)
foreach ($link in $page.Links) {
    if ([string]::IsNullOrWhiteSpace($link.href)) {
        continue
    }

    $uri = [Uri]::new([Uri]$sourcePage, [string]$link.href)
    if ($uri.Scheme -notin @('http', 'https') `
        -or $uri.Host -notmatch '(^|\.)gsi\.go\.jp$' `
        -or $uri.AbsolutePath -notmatch '/MENCHO/backnumber/[^/]+\.pdf$') {
        continue
    }

    $secureUri = [UriBuilder]::new($uri)
    $secureUri.Scheme = 'https'
    $secureUri.Port = -1
    $pdfUrls[$secureUri.Uri.AbsoluteUri] = [Uri]::UnescapeDataString(
        [IO.Path]::GetFileName($uri.AbsolutePath)
    )
}

if ($pdfUrls.Count -eq 0) {
    throw "No historical area-survey PDFs were found on $sourcePage"
}

if ($ListOnly) {
    foreach ($url in $pdfUrls.Keys) {
        Write-Output "$url`t$($pdfUrls[$url])"
    }
    Write-Output "PDF count: $($pdfUrls.Count)"
    return
}

if (-not (Test-Path -LiteralPath $outputRoot -PathType Container)) {
    New-Item -ItemType Directory -Path $outputRoot -Force | Out-Null
}

$downloaded = 0
$skipped = 0
foreach ($url in $pdfUrls.Keys) {
    $fileName = $pdfUrls[$url]
    $targetPath = Join-Path $outputRoot $fileName

    if (Test-Path -LiteralPath $targetPath) {
        if (-not (Test-PdfFile $targetPath)) {
            throw "Existing file is not a valid PDF; left unchanged: $targetPath"
        }
        Write-Host "Skip existing: $fileName"
        $skipped++
        continue
    }

    $temporaryPath = "$targetPath.$PID.download"
    try {
        Write-Host "Downloading: $fileName"
        Invoke-WebRequest `
            -Uri $url `
            -OutFile $temporaryPath `
            -UseBasicParsing `
            -TimeoutSec 120 `
            -UserAgent 'GsiAreaHistoricalPdfDownloader/1.0'

        if (-not (Test-PdfFile $temporaryPath)) {
            throw "Downloaded content is not a valid PDF: $url"
        }

        Move-Item -LiteralPath $temporaryPath -Destination $targetPath
        $downloaded++
        Start-Sleep -Seconds 1
    } finally {
        if (Test-Path -LiteralPath $temporaryPath -PathType Leaf) {
            Remove-Item -LiteralPath $temporaryPath
        }
    }
}

Write-Host "Complete. Downloaded: $downloaded; skipped: $skipped; directory: $outputRoot"
