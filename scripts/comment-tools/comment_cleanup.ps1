$root = "C:\git\gsi-area"
$changedFiles = 0

foreach ($file in Get-ChildItem -LiteralPath $root -Recurse -Filter *.java -File) {
    $text = [System.IO.File]::ReadAllText($file.FullName)
    $original = $text

    $lines = New-Object System.Collections.Generic.List[string]
    foreach ($line in ($text -split "`r?`n")) { $lines.Add($line) }
    $out = New-Object System.Collections.Generic.List[string]
    $i = 0
    while ($i -lt $lines.Count) {
        $line = $lines[$i]
        if ($line.Trim().StartsWith("@")) {
            $annotations = New-Object System.Collections.Generic.List[string]
            while ($i -lt $lines.Count -and $lines[$i].Trim().StartsWith("@")) {
                $annotations.Add($lines[$i])
                $i++
            }
            if ($i -lt $lines.Count -and $lines[$i].Trim().StartsWith("/**")) {
                $block = New-Object System.Collections.Generic.List[string]
                while ($i -lt $lines.Count) {
                    $block.Add($lines[$i])
                    if ($lines[$i].Trim().StartsWith("*/")) { $i++; break }
                    $i++
                }
                $blockText = $block -join "`n"
                $generated = $blockText.Contains("Initializes the instance") -or
                $blockText.Contains("Starts the command-line") -or
                $blockText.Contains("Retrieves") -or
                $blockText.Contains("Retrieves content") -or
                $blockText.Contains("Loads the data") -or
                $blockText.Contains("Reads the input") -or
                $blockText.Contains("Parses the input") -or
                $blockText.Contains("Saves the data") -or
                $blockText.Contains("Writes the output") -or
                $blockText.Contains("Creates the target") -or
                $blockText.Contains("Builds the output") -or
                $blockText.Contains("Generates the result") -or
                $blockText.Contains("Adds the target") -or
                $blockText.Contains("Removes the target") -or
                $blockText.Contains("Downloads the target") -or
                $blockText.Contains("Exports the target") -or
                $blockText.Contains("Imports the target") -or
                $blockText.Contains("Updates the target") -or
                $blockText.Contains("Sets the specified") -or
                $blockText.Contains("Executes the") -or
                $blockText.Contains("Verifies the behavior")
                if ($generated -and $i -lt $lines.Count) {
                    $next = $lines[$i].Trim()
                    $methodLike = $next.StartsWith("public ") -or $next.StartsWith("protected ") -or
                    $next.StartsWith("private ") -or $next.StartsWith("static ") -or
                    $next.StartsWith("void ") -or $next.StartsWith("boolean ") -or
                    $next.StartsWith("int ") -or $next.StartsWith("long ") -or
                    $next.StartsWith("String ") -or $next.StartsWith("List<") -or
                    $next.StartsWith("Optional<") -or $next.StartsWith("Map<") -or
                    $next.StartsWith("Set<")
                    if (-not $methodLike) {
                        foreach ($a in $annotations) { $out.Add($a) }
                        foreach ($b in $block) { $out.Add($b) }
                        continue
                    }
                    foreach ($b in $block) { $out.Add($b) }
                    foreach ($a in $annotations) { $out.Add($a) }
                    continue
                }
                foreach ($a in $annotations) { $out.Add($a) }
                foreach ($b in $block) { $out.Add($b) }
                continue
            }
            foreach ($a in $annotations) { $out.Add($a) }
            continue
        }
        if ($line.Trim().StartsWith("/**")) {
            $block = New-Object System.Collections.Generic.List[string]
            $block.Add($line)
            $i++
            while ($i -lt $lines.Count) {
                $block.Add($lines[$i])
                if ($lines[$i].Trim().StartsWith("*/")) { $i++; break }
                $i++
            }
            $blockText = $block -join "`n"
            $generated = $blockText.Contains("Initializes the instance") -or
            $blockText.Contains("Starts the command-line") -or
            $blockText.Contains("Retrieves the") -or
            $blockText.Contains("Retrieves content") -or
            $blockText.Contains("Loads the data") -or
            $blockText.Contains("Reads the input") -or
            $blockText.Contains("Parses the input") -or
            $blockText.Contains("Saves the data") -or
            $blockText.Contains("Writes the output") -or
            $blockText.Contains("Creates the target") -or
            $blockText.Contains("Builds the output") -or
            $blockText.Contains("Generates the result") -or
            $blockText.Contains("Adds the target") -or
            $blockText.Contains("Removes the target") -or
            $blockText.Contains("Downloads the target") -or
            $blockText.Contains("Exports the target") -or
            $blockText.Contains("Imports the target") -or
            $blockText.Contains("Updates the target") -or
            $blockText.Contains("Sets the specified") -or
            $blockText.Contains("Executes the") -or
            $blockText.Contains("Verifies the behavior")
            if ($generated -and $i -lt $lines.Count) {
                $next = $lines[$i]
                $trimmed = $next.Trim()
                if ($trimmed.StartsWith("try ") -or $trimmed.StartsWith("try(") -or
                    $trimmed.StartsWith("catch ") -or $trimmed.StartsWith("if ") -or
                    $trimmed.StartsWith("for ") -or $trimmed.StartsWith("while ") -or
                    $trimmed.StartsWith("switch ") -or $trimmed.StartsWith("return ") -or
                    $trimmed.StartsWith("throw ")) {
                    continue
                }
                if ($trimmed -match '^[A-Za-z_$][\w$]*\s*\(' -and
                    -not $blockText.Contains("Initializes the instance")) {
                    continue
                }
            }
            foreach ($b in $block) { $out.Add($b) }
            continue
        }
        $out.Add($line)
    }

    $text = $out -join "`r`n"
    if ($original.EndsWith("`n")) { $text += "`r`n" }

    if ($text -ne $original) {
        [System.IO.File]::WriteAllText($file.FullName, $text, [System.Text.UTF8Encoding]::new($false))
        $changedFiles++
    }
}

Write-Output "cleanup_changed_files=$changedFiles"
