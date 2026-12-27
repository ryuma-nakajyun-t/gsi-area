param(
    [Parameter(Mandatory = $true)]
    [string]$PdfPath,
    [Parameter(Mandatory = $true)]
    [string]$OutputTextPath,
    [int]$Dpi = 300,
    [int]$FirstPage = 1,
    [int]$LastPage = 0,
    [string]$CoordinateOutputPath
)

$ErrorActionPreference = 'Stop'
$pdf = (Resolve-Path -LiteralPath $PdfPath).Path
$output = [System.IO.Path]::GetFullPath($OutputTextPath)
$renderDirectory = Join-Path $env:TEMP ("gsi-menseki-ocr-" + [Guid]::NewGuid().ToString('N'))
$projectDirectory = $PSScriptRoot
$classPathFile = Join-Path $projectDirectory 'target\classpath.txt'
$rendererClassPath = Join-Path $projectDirectory 'target\classes'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'

if (-not (Test-Path -LiteralPath $classPathFile)) {
    throw "Missing $classPathFile. Build the importer and dependency classpath first."
}
if (-not (Test-Path -LiteralPath $java)) {
    throw "Java executable not found at $java. Set JAVA_HOME to JDK 21."
}

Add-Type -AssemblyName System.Runtime.WindowsRuntime
$languageType = [Type]::GetType('Windows.Globalization.Language, Windows, ContentType=WindowsRuntime')
$engineType = [Type]::GetType('Windows.Media.Ocr.OcrEngine, Windows, ContentType=WindowsRuntime')
$storageFileType = [Type]::GetType('Windows.Storage.StorageFile, Windows.Storage, ContentType=WindowsRuntime')
$accessModeType = [Type]::GetType('Windows.Storage.FileAccessMode, Windows.Storage, ContentType=WindowsRuntime')
$bitmapDecoderType = [Type]::GetType('Windows.Graphics.Imaging.BitmapDecoder, Windows.Graphics, ContentType=WindowsRuntime')
$softwareBitmapType = [Type]::GetType('Windows.Graphics.Imaging.SoftwareBitmap, Windows.Graphics, ContentType=WindowsRuntime')
$randomAccessStreamType = [Type]::GetType(
    'Windows.Storage.Streams.IRandomAccessStream, Windows.Storage, ContentType=WindowsRuntime')
$ocrResultType = [Type]::GetType('Windows.Media.Ocr.OcrResult, Windows, ContentType=WindowsRuntime')
if ($null -eq $languageType -or $null -eq $engineType -or $null -eq $storageFileType -or
        $null -eq $accessModeType -or $null -eq $bitmapDecoderType -or
        $null -eq $softwareBitmapType -or $null -eq $randomAccessStreamType -or $null -eq $ocrResultType) {
    throw 'Windows OCR APIs are unavailable.'
}

$language = [Activator]::CreateInstance($languageType, [object[]]@('ja-JP'))
$engine = $engineType.GetMethod('TryCreateFromLanguage').Invoke($null, [object[]]@($language))
if ($null -eq $engine) {
    throw 'The Windows Japanese OCR language pack is not installed.'
}

function Wait-WinRtOperation {
    param(
        [Parameter(Mandatory = $true)][object]$Operation,
        [Parameter(Mandatory = $true)][Type]$ResultType
    )

    $asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() |
        Where-Object {
            $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and
            $_.GetParameters().Count -eq 1 -and
            $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
        } |
        Select-Object -First 1
    if ($null -eq $asTask) {
        throw 'Could not adapt a Windows Runtime asynchronous operation.'
    }
    $task = $asTask.MakeGenericMethod($ResultType).Invoke($null, [object[]]@($Operation))
    $task.GetAwaiter().GetResult()
}

$lines = [System.Collections.Generic.List[string]]::new()
$coordinateLines = [System.Collections.Generic.List[string]]::new()
try {
    New-Item -ItemType Directory -Path $renderDirectory | Out-Null
    $classPath = $rendererClassPath + ';' + (Get-Content -Raw -LiteralPath $classPathFile).Trim()
    & $java -cp $classPath jp.co.demo.gsi.menseki.PdfPageRenderer `
        $pdf $renderDirectory $Dpi $FirstPage $LastPage
    if ($LASTEXITCODE -ne 0) {
        throw "PDF page rendering failed with exit code $LASTEXITCODE."
    }

    $readMode = [Enum]::Parse($accessModeType, 'Read')
    $pageFiles = Get-ChildItem -LiteralPath $renderDirectory -Filter 'page-*.png' |
        Sort-Object Name
    foreach ($pageFile in $pageFiles) {
        $storageFile = Wait-WinRtOperation `
            ($storageFileType.GetMethod('GetFileFromPathAsync').Invoke(
                $null, [object[]]@($pageFile.FullName))) $storageFileType
        $stream = Wait-WinRtOperation ($storageFile.OpenAsync($readMode)) $randomAccessStreamType
        $createDecoder = $bitmapDecoderType.GetMethods() |
            Where-Object { $_.Name -eq 'CreateAsync' -and $_.GetParameters().Count -eq 1 } |
            Select-Object -First 1
        $decoder = Wait-WinRtOperation `
            ($createDecoder.Invoke($null, [object[]]@($stream))) $bitmapDecoderType
        $softwareBitmap = Wait-WinRtOperation ($decoder.GetSoftwareBitmapAsync()) $softwareBitmapType
        try {
            $ocrResult = Wait-WinRtOperation `
                ($engine.RecognizeAsync($softwareBitmap)) $ocrResultType
            $lineEntries = [System.Collections.Generic.List[object]]::new()
            $sequence = 0
            foreach ($line in $ocrResult.Lines) {
                $wordRects = @($line.Words | ForEach-Object { $_.BoundingRect })
                $minX = 0.0
                $minY = 0.0
                $maxY = 0.0
                if ($wordRects.Count -gt 0) {
                    $minX = ($wordRects | Measure-Object -Property X -Minimum).Minimum
                    $minY = ($wordRects | Measure-Object -Property Y -Minimum).Minimum
                    $maxY = ($wordRects | ForEach-Object { $_.Y + $_.Height } |
                        Measure-Object -Maximum).Maximum
                }
                $lineText = $line.Text -replace '\s+', ''
                $characters = $lineText.ToCharArray()
                $isRepeatedVerticalCharacter = $characters.Count -gt 1 -and
                    $maxY - $minY -ge ($Dpi * 0.25) -and
                    @($characters | Where-Object { $_ -ne $characters[0] }).Count -eq 0
                if ($isRepeatedVerticalCharacter) {
                    $characterHeight = $Dpi * 0.13
                    $characterStep = ($maxY - $minY - $characterHeight) /
                        ($characters.Count - 1)
                    for ($characterIndex = 0; $characterIndex -lt $characters.Count; $characterIndex++) {
                        $lineEntries.Add([pscustomobject]@{
                            X = $minX
                            Y = $minY + ($characterIndex * $characterStep)
                            Sequence = $sequence++
                            Text = [string]$characters[$characterIndex]
                        })
                    }
                } else {
                    $lineEntries.Add([pscustomobject]@{
                        X = $minX
                        Y = $minY
                        Sequence = $sequence++
                        Text = $line.Text
                    })
                }
            }
            $lineGroups = [System.Collections.Generic.List[object]]::new()
            $currentGroup = $null
            $groupTop = 0.0
            $rowTolerance = [Math]::Max(4.0, $Dpi * 0.04)
            foreach ($line in ($lineEntries | Sort-Object Y, X, Sequence)) {
                if ($null -eq $currentGroup -or ($line.Y - $groupTop) -gt $rowTolerance) {
                    $currentGroup = [System.Collections.Generic.List[object]]::new()
                    $lineGroups.Add($currentGroup)
                    $groupTop = $line.Y
                }
                $currentGroup.Add($line)
            }
            foreach ($group in $lineGroups) {
                $cellText = $group | Sort-Object X, Sequence |
                    ForEach-Object { $_.Text -replace '\s+', '' }
                $rowText = $cellText -join ' '
                $lines.Add($rowText)
                $firstLine = $group[0]
                $coordinateLines.Add(("{0:F1}`t{1:F1}`t{2}" -f `
                    $firstLine.X, $firstLine.Y, $rowText))
            }
            $lines.Add('')
        }
        finally {
            $softwareBitmap.Dispose()
            $stream.Dispose()
        }
    }
}
finally {
    if (Test-Path -LiteralPath $renderDirectory) {
        Remove-Item -LiteralPath $renderDirectory -Recurse -Force
    }
}

$parentDirectory = Split-Path -Parent $output
if ($parentDirectory) {
    New-Item -ItemType Directory -Path $parentDirectory -Force | Out-Null
}
[System.IO.File]::WriteAllLines($output, $lines, [System.Text.UTF8Encoding]::new($false))
if (-not [string]::IsNullOrWhiteSpace($CoordinateOutputPath)) {
    [System.IO.File]::WriteAllLines(
        [System.IO.Path]::GetFullPath($CoordinateOutputPath),
        $coordinateLines,
        [System.Text.UTF8Encoding]::new($false))
}
Write-Output "Wrote OCR text to $output"
