# GMLの入力先、MySQLのアップロード先、動作モードを受け取る。
param(
    [string]$SourceDirectory = (
        Join-Path $PSScriptRoot '..\data\n03\20260101\N03-20260101_GML'
    ),
    [string]$UploadDirectory = (
        'C:\ProgramData\MySQL\MySQL Server 8.4\Uploads'
    ),
    [switch]$TestOnly,
    [switch]$ReplaceExisting
)

# インポート処理の例外を即時停止として扱う。
$ErrorActionPreference = 'Stop'
# 外部実行に必要なバイナリとパスを定義する。
$mysqlExe = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
$javaExe = (
    'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin\java.exe'
)
$javaSource = Join-Path `
    $PSScriptRoot `
    'src\main\java\jp\gsi\area\n03\N03GmlExporter.java'
$sourceRoot = [IO.Path]::GetFullPath($SourceDirectory)
$uploadRoot = [IO.Path]::GetFullPath($UploadDirectory)

# SQL実行をラップし、終了コードとエラー出力を検査する。
function Invoke-MySql {
    # GMLの入力先、MySQLのアップロード先、動作モードを受け取る。
    param([Parameter(Mandatory = $true)][string]$Sql)

    $result = & $mysqlExe --no-defaults --protocol=tcp `
        --host=127.0.0.1 --port=3306 --user=root --database=prefdb `
        --default-character-set=utf8mb4 --batch --skip-column-names `
        "--execute=$Sql" 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL command failed: $($result -join [Environment]::NewLine)"
    }
    return $result
}

# 検証用・本番用テーブルのスキーマSQLを生成する。
function New-N03TableSql {
    # GMLの入力先、MySQLのアップロード先、動作モードを受け取る。
    param(
        [Parameter(Mandatory = $true)][string]$TableName,
        [Parameter(Mandatory = $true)][string]$TableComment
    )

    return @"
CREATE TABLE prefdb.$TableName (
    feature_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT
        COMMENT '元データ内の地物を識別するID',
    n03_001 VARCHAR(20) NOT NULL COMMENT '都道府県名',
    n03_002 VARCHAR(40) NOT NULL COMMENT '振興局・支庁等の名称',
    n03_003 VARCHAR(40) NOT NULL COMMENT '郡・政令指定都市等の名称',
    n03_004 VARCHAR(40) NOT NULL COMMENT '市区町村名',
    n03_005 VARCHAR(40) NOT NULL COMMENT '区等の名称',
    n03_007 VARCHAR(5) NOT NULL COMMENT '行政区域コード',
    geom MULTIPOLYGON NOT NULL SRID 6668
        COMMENT '行政区域ポリゴン（JGD2011）',
    PRIMARY KEY (feature_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='$TableComment';
"@
}

# TSVからWKBジオメトリをMySQLへロードするSQLを生成する。
function New-N03LoadSql {
    # GMLの入力先、MySQLのアップロード先、動作モードを受け取る。
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [Parameter(Mandatory = $true)][string]$TableName
    )

    $path = $FilePath.Replace('\', '/')
    return @"
LOAD DATA INFILE '$path'
INTO TABLE prefdb.$TableName
CHARACTER SET utf8mb4
FIELDS TERMINATED BY '\t' ESCAPED BY '\\'
LINES TERMINATED BY '\n'
(@n03_001, @n03_002, @n03_003, @n03_004, @n03_005, @n03_007, @wkb)
SET n03_001 = @n03_001,
    n03_002 = @n03_002,
    n03_003 = @n03_003,
    n03_004 = @n03_004,
    n03_005 = @n03_005,
    n03_007 = @n03_007,
    geom = ST_GeomFromWKB(
        FROM_BASE64(@wkb), 6668, 'axis-order=long-lat');
"@
}

# 行数、SRID、ジオメトリ妥当性を集計する。
function Get-N03Validation {
    # GMLの入力先、MySQLのアップロード先、動作モードを受け取る。
    param([Parameter(Mandatory = $true)][string]$TableName)

    $result = Invoke-MySql @"
SELECT COUNT(*),
       COALESCE(SUM(ST_SRID(geom) <> 6668), 0),
       COALESCE(SUM(ST_IsValid(geom) = 0), 0)
FROM prefdb.$TableName;
"@
    return (($result | Select-Object -Last 1) -split "`t")
}

# Javaソースを実行してGMLをTSVへ変換する。
function Export-N03Gml {
    # GMLの入力先、MySQLのアップロード先、動作モードを受け取る。
    param(
        [Parameter(Mandatory = $true)][string]$InputPath,
        [Parameter(Mandatory = $true)][string]$OutputPath,
        [long]$MaxRows = [long]::MaxValue
    )

    $arguments = @(
        $javaSource,
        '--input', $InputPath,
        '--output', $OutputPath
    )
    if ($MaxRows -ne [long]::MaxValue) {
        $arguments += @('--max-rows', [string]$MaxRows)
    }
    $previousErrorPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    # パスワード復元と一時ファイル削除を含め、処理全体を例外安全にする。
    try {
        $output = & $javaExe @arguments 2>&1
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previousErrorPreference
    }
    if ($exitCode -ne 0) {
        throw "Java GML export failed: $($output -join [Environment]::NewLine)"
    }

    $lines = @($output | ForEach-Object { "$_" })
    $rowLine = $lines |
    Where-Object { $_ -match '^ROWS=(\d+)$' } |
    Select-Object -Last 1
    if (-not $rowLine) {
        throw "Java GML exporter did not report its row count: $($lines -join '; ')"
    }
    foreach ($line in $lines) {
        if ($line -notmatch '^ROWS=\d+$') {
            Write-Host $line
        }
    }
    return [long]($rowLine -replace '^ROWS=', '')
}

# 必要な実行ファイル、ソース、アップロード先を事前検証する。
if (-not (Test-Path -LiteralPath $mysqlExe -PathType Leaf)) {
    throw "MySQL client not found: $mysqlExe"
}
if (-not (Test-Path -LiteralPath $javaExe -PathType Leaf)) {
    throw "Java 21 runtime not found: $javaExe"
}
if (-not (Test-Path -LiteralPath $javaSource -PathType Leaf)) {
    throw "Java GML exporter not found: $javaSource"
}
if (-not (Test-Path -LiteralPath $sourceRoot -PathType Container)) {
    throw "Source directory not found: $sourceRoot"
}
if (-not (Test-Path -LiteralPath $uploadRoot -PathType Container)) {
    throw "MySQL secure upload directory not found: $uploadRoot"
}

# 行政区域と都道府県の変換・テーブル名を定義する。
$layers = @(
    @{
        Name    = 'admin'
        Stem    = 'N03-20260101'
        Stage   = 'tbl_n03_admin_boundary_20260101_load'
        Final   = 'tbl_n03_admin_boundary_20260101'
        Backup  = 'tbl_n03_admin_boundary_20260101_shp_backup'
        Comment = '2026年1月1日時点の自治体行政区域'
    },
    @{
        Name    = 'prefecture'
        Stem    = 'N03-20260101_prefecture'
        Stage   = 'tbl_n03_prefecture_boundary_20260101_load'
        Final   = 'tbl_n03_prefecture_boundary_20260101'
        Backup  = 'tbl_n03_prefecture_boundary_20260101_shp_backup'
        Comment = '2026年1月1日時点の都道府県行政区域'
    }
)

$hadPassword = -not [string]::IsNullOrEmpty($env:MYSQL_PWD)
$savedPassword = $env:MYSQL_PWD
$securePassword = $null
$passwordPointer = [IntPtr]::Zero
# クリーンアップ対象の一時TSVを保持する。
$temporaryFiles = New-Object System.Collections.Generic.List[string]

# パスワード復元と一時ファイル削除を含め、処理全体を例外安全にする。
try {
    if (-not $hadPassword) {
        $securePassword = Read-Host `
            -Prompt 'MySQL root password (input is hidden)' `
            -AsSecureString
        $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(
            $securePassword
        )
        $env:MYSQL_PWD =
        [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
    }

    # 本番投入前に少量サンプルでロードと検証を行う。
    if ($TestOnly) {
        # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
        foreach ($layer in $layers) {
            $id = [guid]::NewGuid().ToString('N')
            $table = "n03_gml_probe_$id"
            $tsv = Join-Path $uploadRoot (
                "n03-gml-probe-$($layer.Name)-$id.tsv"
            )
            $temporaryFiles.Add($tsv)
            $xml = Join-Path $sourceRoot ($layer.Stem + '.xml')
            $rows = Export-N03Gml $xml $tsv 25
            # パスワード復元と一時ファイル削除を含め、処理全体を例外安全にする。
            try {
                Invoke-MySql (New-N03TableSql $table 'N03 GML import validation') |
                Out-Null
                Invoke-MySql (New-N03LoadSql $tsv $table) | Out-Host
                $values = Get-N03Validation $table
                if ([long]$values[0] -ne $rows -or
                    [long]$values[1] -ne 0) {
                    throw (
                        'N03 GML validation failed for {0}: rows={1}, wrong SRID={2}.' -f
                        $layer.Name, $values[0], $values[1]
                    )
                }
                if ([long]$values[2] -gt 0) {
                    Write-Warning (
                        '{0}: MySQL reports {1} invalid sample geometry; source geometry was not repaired.' -f
                        $layer.Name, $values[2]
                    )
                    $invalid = Invoke-MySql @"
SELECT feature_id, n03_001, n03_007, ST_NumGeometries(geom),
       ST_IsValid(geom), ST_NumPoints(geom)
FROM prefdb.$table
WHERE ST_IsValid(geom) = 0
LIMIT 1;
"@
                    Write-Output ($invalid -join [Environment]::NewLine)
                }
                Write-Output (
                    '{0}: {1} sample polygons loaded, SRID 6668' -f
                    $layer.Name, $rows
                )
            }
            finally {
                Invoke-MySql "DROP TABLE IF EXISTS prefdb.$table;" |
                Out-Null
            }
        }
        return
    }
    
    # 既存テーブルとの衝突を検査し、上書きを防ぐ。
    $stagingAndBackupNames = @()
    $finalNames = @()
    # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
    foreach ($layer in $layers) {
        $stagingAndBackupNames += $layer.Stage
        $stagingAndBackupNames += $layer.Backup
        $finalNames += $layer.Final
    }
    $quotedManagedNames = "'" + ($stagingAndBackupNames -join "','") + "'"
    $existingManaged = Invoke-MySql @"
SELECT COUNT(*)
FROM information_schema.tables
WHERE table_schema = 'prefdb'
  AND table_name IN ($quotedManagedNames);
"@
    if ([int](($existingManaged | Select-Object -Last 1).Trim()) -ne 0) {
        throw 'An N03 staging or backup table already exists; refusing to overwrite.'
    }

    $quotedFinalNames = "'" + ($finalNames -join "','") + "'"
    $existingFinals = Invoke-MySql @"
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'prefdb'
  AND table_name IN ($quotedFinalNames);
"@
    $existingFinalCount = @($existingFinals).Count
    if ($existingFinalCount -notin @(0, 2)) {
        throw 'Only one N03 final table exists; refusing a partial replacement.'
    }
    if ($existingFinalCount -eq 2 -and -not $ReplaceExisting) {
        throw 'N03 final tables already exist; use -ReplaceExisting to preserve them as backups.'
    }

    # 各レイヤーのGMLをTSVへ変換し、件数を記録する。
    $files = @{}
    # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
    foreach ($layer in $layers) {
        $xml = Join-Path $sourceRoot ($layer.Stem + '.xml')
        if (-not (Test-Path -LiteralPath $xml -PathType Leaf)) {
            throw "Missing GML/XML source for layer $($layer.Name): $xml"
        }
        $tsv = Join-Path $uploadRoot (
            'n03-gml-' + $layer.Name + '-20260101-' +
            [guid]::NewGuid().ToString('N') + '.tsv'
        )
        $temporaryFiles.Add($tsv)
        $rows = Export-N03Gml $xml $tsv
        $files[$layer.Name] = @{
            Path = $tsv
            Rows = $rows
        }
        Write-Output (
            'Prepared {0}: {1} rows, {2} bytes' -f
            $layer.Name, $rows, (Get-Item -LiteralPath $tsv).Length
        )
    }

    # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
    foreach ($layer in $layers) {
        Invoke-MySql (New-N03TableSql $layer.Stage $layer.Comment) |
        Out-Null
    }
    # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
    foreach ($layer in $layers) {
        Invoke-MySql (
            New-N03LoadSql $files[$layer.Name].Path $layer.Stage
        ) | Out-Host
        $values = Get-N03Validation $layer.Stage
        if ([long]$values[0] -ne $files[$layer.Name].Rows -or
            [long]$values[1] -ne 0) {
            throw (
                'N03 GML row-count or SRID validation failed for {0}.' -f
                $layer.Name
            )
        }
        if ([long]$values[2] -gt 0) {
            Write-Warning (
                '{0}: MySQL reports {1} invalid geometries; source geometry was not repaired.' -f
                $layer.Name, $values[2]
            )
        }
    }

    # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
    foreach ($layer in $layers) {
        Invoke-MySql @"
# 検証済みステージングテーブルへ検索用インデックスを追加する。
ALTER TABLE prefdb.$($layer.Stage)
        ADD INDEX ix_n03_code (n03_007),
    ADD SPATIAL INDEX sx_n03_geom (geom);
"@ | Out-Null
    }
    # -ReplaceExisting指定時だけ既存テーブルをバックアップへ退避する。
    if ($existingFinalCount -eq 2) {
        if (-not $ReplaceExisting) {
            throw 'Replacing existing N03 tables requires -ReplaceExisting.'
        }
        Invoke-MySql @"
RENAME TABLE
    prefdb.$($layers[0].Final) TO prefdb.$($layers[0].Backup),
    prefdb.$($layers[0].Stage) TO prefdb.$($layers[0].Final),
    prefdb.$($layers[1].Final) TO prefdb.$($layers[1].Backup),
    prefdb.$($layers[1].Stage) TO prefdb.$($layers[1].Final);
"@ | Out-Null
    }
    else {
        Invoke-MySql @"
RENAME TABLE
    prefdb.$($layers[0].Stage) TO prefdb.$($layers[0].Final),
        prefdb.$($layers[1].Stage) TO prefdb.$($layers[1].Final);
"@ | Out-Null
    }

    # ステージングテーブル作成、ロード、検証をレイヤーごとに実行する。
    foreach ($layer in $layers) {
        $values = Get-N03Validation $layer.Final
        Write-Output (
            '{0}: {1} rows, wrong SRID={2}, invalid geometries={3}' -f
            $layer.Final, $values[0], $values[1], $values[2]
        )
    }
    # -ReplaceExisting指定時だけ既存テーブルをバックアップへ退避する。
    if ($existingFinalCount -eq 2) {
        Write-Output (
            'Previous SHP-import tables preserved as {0} and {1}.' -f
            $layers[0].Backup, $layers[1].Backup
        )
    }
}
finally {
    # 確保したパスワードと一時ファイルを常に復元・削除する。
    # 処理完了時に一時TSVを削除し、アップロード先を復元する。
    foreach ($path in $temporaryFiles) {
        if (Test-Path -LiteralPath $path) {
            Remove-Item -LiteralPath $path -Force
        }
    }
    if ($passwordPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    }
    if ($hadPassword) {
        $env:MYSQL_PWD = $savedPassword
    }
    else {
        Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
    }
}
