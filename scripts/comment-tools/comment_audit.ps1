$ErrorActionPreference = "Stop"

$toolsDirectory = $PSScriptRoot
$root = (Resolve-Path (Join-Path $toolsDirectory "..\..")).Path
$missingFiles = 0
$missingMethods = 0

function HasJavadocBefore([string[]]$lines, [int]$lineIndex) {
    for ($index = $lineIndex - 1; $index -ge [Math]::Max(0, $lineIndex - 12); $index--) {
        $text = $lines[$index].Trim()
        if ($text.StartsWith("/**")) {
            return $true
        }
        if ($text.Length -gt 0 -and
            -not $text.StartsWith("*") -and
            -not $text.StartsWith("*/") -and
            -not $text.StartsWith("@") -and
            -not $text.StartsWith("//")) {
            return $false
        }
    }
    return $false
}

foreach ($file in Get-ChildItem -LiteralPath $root -Recurse -Filter *.java -File) {
    $text = [System.IO.File]::ReadAllText($file.FullName)
    $lines = $text -split "`r?`n"
    $fileMissing = 0

    for ($index = 0; $index -lt $lines.Count; $index++) {
        $line = $lines[$index]
        if (-not $line.Contains("(") -or -not $line.Contains("{")) {
            continue
        }
        if ($line -match "\b(if|for|while|switch|catch|new|return|throw)\s*\(") {
            continue
        }

        $regex = '^\s*(?:(?:public|protected|private)\s+)?(?:static\s+|final\s+|abstract\s+|synchronized\s+|native\s+|default\s+|strictfp\s+)*(?:<[^{};]+>\s*)?(?:[\w.$]+(?:<[^{};]+>)?(?:\[\])?\s+)?([A-Za-z_$][\w$]*)\s*\('
        $match = [regex]::Match($line, $regex)
        if (-not $match.Success) {
            continue
        }

        $methodName = $match.Groups[1].Value
        $equalPosition = $line.IndexOf("=")
        $parenPosition = $line.IndexOf("(")
        if ($equalPosition -ge 0 -and $equalPosition -lt $parenPosition) {
            continue
        }
        if (-not (HasJavadocBefore $lines $index)) {
            $fileMissing++
            Write-Output "$($file.FullName):$($index + 1): missing Javadoc for $methodName"
        }
    }

    if ($fileMissing -gt 0) {
        $missingFiles++
        $missingMethods += $fileMissing
    }
}

Write-Output "files_with_missing_javadoc=$missingFiles"
Write-Output "methods_with_missing_javadoc=$missingMethods"
