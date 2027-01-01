package jp.co.demo.gsi.menseki;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * スキャンPDFをPNGへレンダリングし、Windows日本語OCRでテキストと座標を抽出する。
 */
public final class OcrScannedPdf {

    /**
     * インスタンス生成を許可しないユーティリティコンストラクター。
     */
    private OcrScannedPdf() {
    }

    /**
     * PDFをレンダリングし、Windows Runtime OCR APIを使ってテキストを抽出する。
     *
     * @param args PDFパス、出力テキストパス、任意のDPI、任意の座標出力パス
     * @throws IOException              レンダリング、OCR実行、出力、または一時リソース削除に失敗した場合
     * @throws InterruptedException     OCRプロセスの実行待機が中断された場合
     * @throws IllegalArgumentException 必須引数またはDPIが不正な場合
     */
    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length < 2) {
            throw new IllegalArgumentException(
                    "Usage: OcrScannedPdf <pdf-path> <output-text-path> [dpi]");
        }

        // PDFはJavaでPNGへレンダリングし、画像認識だけWindows OCRへ委譲する。
        int dpi = args.length > 2 ? Integer.parseInt(args[2]) : 300;
        String pdfPath = args[0];
        String outputPath = args[1];
        String coordinatePath = args.length > 3 ? args[3] : "";
        Path renderDirectory = Files.createTempDirectory("gsi-menseki-ocr-");
        Path script = Files.createTempFile("gsi-menseki-ocr-", ".ps1");
        try {
            PdfPageRenderer.main(new String[] {
                    pdfPath,
                    renderDirectory.toString(),
                    String.valueOf(dpi)
            });
            Files.writeString(script, WINDOWS_OCR_SCRIPT, StandardCharsets.UTF_8);

            List<String> command = List.of(
                    "powershell.exe",
                    "-NoProfile",
                    "-ExecutionPolicy",
                    "Bypass",
                    "-File",
                    script.toString(),
                    "-RenderDirectory",
                    renderDirectory.toString(),
                    "-OutputTextPath",
                    outputPath,
                    "-CoordinateOutputPath",
                    coordinatePath,
                    "-Dpi",
                    String.valueOf(dpi));

            Process process = new ProcessBuilder(command)
                    .inheritIO()
                    .start();
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IOException("Windows OCR failed with exit code " + exitCode);
            }
        } finally {
            deleteRecursively(renderDirectory);
            Files.deleteIfExists(script);
        }
    }

    /**
     * 指定された一時ディレクトリと配下のファイルを再帰的に削除する。
     *
     * @param directory 削除対象の一時ディレクトリ
     * @throws IOException ディレクトリ走査またはファイル削除に失敗した場合
     */
    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static final String WINDOWS_OCR_SCRIPT = """
            param(
                [Parameter(Mandatory = $true)][string]$RenderDirectory,
                [Parameter(Mandatory = $true)][string]$OutputTextPath,
                [string]$CoordinateOutputPath = '',
                [int]$Dpi = 300
            )

            $ErrorActionPreference = 'Stop'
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
                $null -eq $softwareBitmapType -or $null -eq $randomAccessStreamType -or
                $null -eq $ocrResultType) {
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
            $readMode = [Enum]::Parse($accessModeType, 'Read')
            $pageFiles = Get-ChildItem -LiteralPath $RenderDirectory -Filter 'page-*.png' |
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
                    $entries = [System.Collections.Generic.List[object]]::new()
                    $sequence = 0
                    foreach ($line in $ocrResult.Lines) {
                        $wordRects = @($line.Words | ForEach-Object { $_.BoundingRect })
                        $minX = 0.0
                        $minY = 0.0
                        if ($wordRects.Count -gt 0) {
                            $minX = ($wordRects | Measure-Object -Property X -Minimum).Minimum
                            $minY = ($wordRects | Measure-Object -Property Y -Minimum).Minimum
                        }
                        $entries.Add([pscustomobject]@{
                                X = $minX
                                Y = $minY
                                Sequence = $sequence++
                                Text = $line.Text
                            })
                    }

                    $rowTolerance = [Math]::Max(4.0, $Dpi * 0.04)
                    $groups = [System.Collections.Generic.List[object]]::new()
                    $currentGroup = $null
                    $groupTop = 0.0
                    foreach ($entry in ($entries | Sort-Object Y, X, Sequence)) {
                        if ($null -eq $currentGroup -or ($entry.Y - $groupTop) -gt $rowTolerance) {
                            $currentGroup = [System.Collections.Generic.List[object]]::new()
                            $groups.Add($currentGroup)
                            $groupTop = $entry.Y
                        }
                        $currentGroup.Add($entry)
                    }

                    foreach ($group in $groups) {
                        $rowText = ($group | Sort-Object X, Sequence |
                            ForEach-Object { $_.Text -replace '\s+', '' }) -join ' '
                        $lines.Add($rowText)
                        $first = $group[0]
                        $coordinateLines.Add(("{0:F1}`t{1:F1}`t{2}" -f
                            $first.X, $first.Y, $rowText))
                    }
                    $lines.Add('')
                }
                finally {
                    $softwareBitmap.Dispose()
                    $stream.Dispose()
                }
            }

            $parentDirectory = Split-Path -Parent $OutputTextPath
            if ($parentDirectory) {
                New-Item -ItemType Directory -Path $parentDirectory -Force | Out-Null
            }
            [System.IO.File]::WriteAllLines(
                $OutputTextPath,
                $lines,
                [System.Text.UTF8Encoding]::new($false))
            if (-not [string]::IsNullOrWhiteSpace($CoordinateOutputPath)) {
                [System.IO.File]::WriteAllLines(
                    [System.IO.Path]::GetFullPath($CoordinateOutputPath),
                    $coordinateLines,
                    [System.Text.UTF8Encoding]::new($false))
            }
            Write-Output "Wrote OCR text to $OutputTextPath"
            """;
}
