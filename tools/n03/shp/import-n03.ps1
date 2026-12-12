param(
    [string]$SourceDirectory = (
        Join-Path $PSScriptRoot '..\..\..\data\n03\20260101\N03-20260101_GML'
    ),
    [string]$UploadDirectory = (
        'C:\ProgramData\MySQL\MySQL Server 8.4\Uploads'
    ),
    [switch]$TestOnly
)

$ErrorActionPreference = 'Stop'
$mysqlExe = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
$sourceRoot = [IO.Path]::GetFullPath($SourceDirectory)
$uploadRoot = [IO.Path]::GetFullPath($UploadDirectory)

$typeDefinition = @'
using System;
using System.Collections.Generic;
using System.IO;
using System.Text;

public static class N03ShapefileExporter
{
    private sealed class Field
    {
        public string Name;
        public int Offset;
        public int Length;
    }

    private sealed class Ring
    {
        public int Start;
        public int Count;
        public double Area;
    }

    private static byte[] ReadExactly(BinaryReader reader, int length)
    {
        byte[] value = reader.ReadBytes(length);
        if (value.Length != length)
            throw new EndOfStreamException("Unexpected end of source file.");
        return value;
    }

    private static int ReadBigEndianInt32(BinaryReader reader)
    {
        byte[] b = ReadExactly(reader, 4);
        return unchecked(
            (int)(((uint)b[0] << 24) |
                  ((uint)b[1] << 16) |
                  ((uint)b[2] << 8) |
                  b[3]));
    }

    private static int ReadInt32(byte[] data, int offset)
    {
        return BitConverter.ToInt32(data, offset);
    }

    private static string EscapeTsv(string value)
    {
        return value.Replace("\\", "\\\\")
                    .Replace("\t", "\\t")
                    .Replace("\r", "\\r")
                    .Replace("\n", "\\n");
    }

    private static double RingArea(
        byte[] shape, int pointsOffset, int start, int count)
    {
        double area = 0;
        for (int i = 0; i < count; i++)
        {
            int current = start + i;
            int next = start + ((i + 1) % count);
            int currentOffset = pointsOffset + current * 16;
            int nextOffset = pointsOffset + next * 16;
            double x1 = BitConverter.ToDouble(shape, currentOffset);
            double y1 = BitConverter.ToDouble(shape, currentOffset + 8);
            double x2 = BitConverter.ToDouble(shape, nextOffset);
            double y2 = BitConverter.ToDouble(shape, nextOffset + 8);
            area += (x1 * y2) - (x2 * y1);
        }
        return area;
    }

    private static bool ContainsPoint(
        byte[] shape, int pointsOffset, Ring ring, double x, double y)
    {
        bool inside = false;
        int previous = ring.Start + ring.Count - 1;
        for (int i = 0; i < ring.Count; i++)
        {
            int current = ring.Start + i;
            int currentOffset = pointsOffset + current * 16;
            int previousOffset = pointsOffset + previous * 16;
            double currentX = BitConverter.ToDouble(shape, currentOffset);
            double currentY = BitConverter.ToDouble(shape, currentOffset + 8);
            double previousX = BitConverter.ToDouble(shape, previousOffset);
            double previousY = BitConverter.ToDouble(shape, previousOffset + 8);

            if ((currentY > y) != (previousY > y) &&
                x < ((previousX - currentX) * (y - currentY) /
                     (previousY - currentY)) + currentX)
                inside = !inside;
            previous = current;
        }
        return inside;
    }

    private static byte[] ToMultiPolygonWkb(
        byte[] shape, int partCount, int pointCount, int pointsOffset,
        int[] partStarts)
    {
        List<List<Ring>> polygons = new List<List<Ring>>();
        List<Ring> holes = new List<Ring>();

        for (int i = 0; i < partCount; i++)
        {
            int start = partStarts[i];
            int end = i + 1 < partCount ? partStarts[i + 1] : pointCount;
            int count = end - start;
            if (count < 4)
                throw new InvalidDataException("A polygon ring has fewer than 4 points.");

            double area = RingArea(shape, pointsOffset, start, count);
            if (area == 0)
                throw new InvalidDataException("A polygon ring has zero area.");

            Ring ring = new Ring();
            ring.Start = start;
            ring.Count = count;
            ring.Area = Math.Abs(area);

            if (area < 0)
            {
                List<Ring> polygon = new List<Ring>();
                polygon.Add(ring);
                polygons.Add(polygon);
            }
            else
                holes.Add(ring);
        }

        foreach (Ring hole in holes)
        {
            int pointOffset = pointsOffset + hole.Start * 16;
            double x = BitConverter.ToDouble(shape, pointOffset);
            double y = BitConverter.ToDouble(shape, pointOffset + 8);
            int containingPolygon = -1;
            double smallestExterior = double.MaxValue;

            for (int i = 0; i < polygons.Count; i++)
            {
                Ring exterior = polygons[i][0];
                if (exterior.Area < smallestExterior &&
                    ContainsPoint(shape, pointsOffset, exterior, x, y))
                {
                    containingPolygon = i;
                    smallestExterior = exterior.Area;
                }
            }

            if (containingPolygon < 0)
                throw new InvalidDataException(
                    "A hole ring is not contained by an exterior ring.");
            polygons[containingPolygon].Add(hole);
        }

        using (MemoryStream stream = new MemoryStream())
        using (BinaryWriter writer = new BinaryWriter(stream))
        {
            writer.Write((byte)1);
            writer.Write((uint)6);
            writer.Write((uint)polygons.Count);

            foreach (List<Ring> polygon in polygons)
            {
                writer.Write((byte)1);
                writer.Write((uint)3);
                writer.Write((uint)polygon.Count);
                foreach (Ring ring in polygon)
                {
                    writer.Write((uint)ring.Count);
                    for (int i = 0; i < ring.Count; i++)
                    {
                        int point = ring.Start + ring.Count - 1 - i;
                        int offset = pointsOffset + point * 16;
                        writer.Write(BitConverter.ToDouble(shape, offset));
                        writer.Write(BitConverter.ToDouble(shape, offset + 8));
                    }
                }
            }

            writer.Flush();
            return stream.ToArray();
        }
    }

    public static long Export(
        string shpPath, string dbfPath, string outputPath, long maxRows)
    {
        string[] requiredNames = new string[] {
            "N03_001", "N03_002", "N03_003",
            "N03_004", "N03_005", "N03_007"
        };
        Encoding utf8 = new UTF8Encoding(false, true);
        long written = 0;
        long shapeRecords = 0;

        using (FileStream dbf = File.OpenRead(dbfPath))
        using (BinaryReader dbfReader = new BinaryReader(dbf))
        using (FileStream shp = File.OpenRead(shpPath))
        using (BinaryReader shpReader = new BinaryReader(shp))
        using (StreamWriter output = new StreamWriter(
            outputPath, false, new UTF8Encoding(false), 1048576))
        {
            byte[] dbfHeader = ReadExactly(dbfReader, 32);
            int dbfRecords = BitConverter.ToInt32(dbfHeader, 4);
            int headerLength = BitConverter.ToUInt16(dbfHeader, 8);
            int recordLength = BitConverter.ToUInt16(dbfHeader, 10);
            if (dbfRecords < 0 || headerLength < 33 || recordLength < 1)
                throw new InvalidDataException("Invalid DBF header.");
            if ((headerLength - 33) % 32 != 0)
                throw new InvalidDataException("Invalid DBF field descriptor area.");

            List<Field> fields = new List<Field>();
            int offset = 1;
            int fieldCount = (headerLength - 33) / 32;
            for (int i = 0; i < fieldCount; i++)
            {
                byte[] descriptor = ReadExactly(dbfReader, 32);
                Field field = new Field();
                field.Name = Encoding.ASCII.GetString(
                    descriptor, 0, 11).TrimEnd('\0');
                field.Offset = offset;
                field.Length = descriptor[16];
                fields.Add(field);
                offset += field.Length;
            }
            dbfReader.BaseStream.Position = headerLength;
            if (offset != recordLength)
                throw new InvalidDataException("DBF record length mismatch.");

            Dictionary<string, Field> fieldMap =
                new Dictionary<string, Field>(StringComparer.OrdinalIgnoreCase);
            foreach (Field field in fields)
                fieldMap.Add(field.Name, field);
            foreach (string name in requiredNames)
                if (!fieldMap.ContainsKey(name))
                    throw new InvalidDataException("Missing DBF field " + name);

            byte[] shpHeader = ReadExactly(shpReader, 100);
            if (BitConverter.ToInt32(shpHeader, 32) != 5)
                throw new InvalidDataException("Expected Polygon shapefile type 5.");

            while (shp.Position < shp.Length && written < maxRows)
            {
                ReadBigEndianInt32(shpReader);
                int contentWords = ReadBigEndianInt32(shpReader);
                if (contentWords < 2)
                    throw new InvalidDataException("Invalid SHP record length.");
                int contentLength = checked(contentWords * 2);
                if (contentLength > shp.Length - shp.Position)
                    throw new InvalidDataException("SHP record exceeds file length.");

                byte[] shape = ReadExactly(shpReader, contentLength);
                byte[] dbfRecord = ReadExactly(dbfReader, recordLength);
                shapeRecords++;
                if (dbfRecord[0] == 0x2a)
                    continue;

                int shapeType = ReadInt32(shape, 0);
                if (shapeType != 5)
                    throw new InvalidDataException(
                        "Expected Polygon record type 5, got " + shapeType);

                int partCount = ReadInt32(shape, 36);
                int pointCount = ReadInt32(shape, 40);
                if (partCount < 1 || pointCount < 4)
                    throw new InvalidDataException("Invalid polygon dimensions.");
                int partsOffset = 44;
                int pointsOffset = checked(partsOffset + partCount * 4);
                long expectedLength = (long)pointsOffset + ((long)pointCount * 16);
                if (expectedLength > contentLength)
                    throw new InvalidDataException("Truncated polygon coordinates.");

                int[] partStarts = new int[partCount];
                for (int i = 0; i < partCount; i++)
                {
                    partStarts[i] = ReadInt32(shape, partsOffset + i * 4);
                    if (partStarts[i] < 0 || partStarts[i] >= pointCount)
                        throw new InvalidDataException("Invalid polygon part offset.");
                    if (i == 0 && partStarts[i] != 0)
                        throw new InvalidDataException("First polygon part must start at 0.");
                    if (i > 0 && partStarts[i] <= partStarts[i - 1])
                        throw new InvalidDataException("Polygon part offsets are unordered.");
                }

                byte[] wkb = ToMultiPolygonWkb(
                    shape, partCount, pointCount, pointsOffset, partStarts);
                for (int i = 0; i < requiredNames.Length; i++)
                {
                    Field field = fieldMap[requiredNames[i]];
                    string value = utf8.GetString(
                        dbfRecord, field.Offset, field.Length).TrimEnd('\0', ' ');
                    output.Write(EscapeTsv(value));
                    output.Write('\t');
                }
                output.Write(Convert.ToBase64String(wkb));
                output.Write('\n');
                written++;
            }

            if (maxRows == long.MaxValue &&
                (shapeRecords != dbfRecords || dbfReader.BaseStream.Position !=
                 headerLength + ((long)dbfRecords * recordLength)))
                throw new InvalidDataException("SHP and DBF record counts differ.");
        }

        return written;
    }
}
'@

if (-not ('N03ShapefileExporter' -as [type])) {
    Add-Type -TypeDefinition $typeDefinition -Language CSharp
}

function Invoke-MySql {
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

function New-N03TableSql {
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

function New-N03LoadSql {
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

function Get-N03Validation {
    param([Parameter(Mandatory = $true)][string]$TableName)

    $result = Invoke-MySql @"
SELECT COUNT(*),
       COALESCE(SUM(ST_SRID(geom) <> 6668), 0),
       COALESCE(SUM(ST_IsValid(geom) = 0), 0)
FROM prefdb.$TableName;
"@
    return (($result | Select-Object -Last 1) -split "`t")
}

if (-not (Test-Path -LiteralPath $mysqlExe -PathType Leaf)) {
    throw "MySQL client not found: $mysqlExe"
}
if (-not (Test-Path -LiteralPath $sourceRoot -PathType Container)) {
    throw "Source directory not found: $sourceRoot"
}
if (-not (Test-Path -LiteralPath $uploadRoot -PathType Container)) {
    throw "MySQL secure upload directory not found: $uploadRoot"
}

$hadPassword = -not [string]::IsNullOrEmpty($env:MYSQL_PWD)
$savedPassword = $env:MYSQL_PWD
$securePassword = $null
$passwordPointer = [IntPtr]::Zero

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

    if ($TestOnly) {
        foreach ($layer in @(
            @{
                Name = 'admin'
                Stem = 'N03-20260101'
            },
            @{
                Name = 'prefecture'
                Stem = 'N03-20260101_prefecture'
            }
        )) {
            $id = [guid]::NewGuid().ToString('N')
            $table = "n03_probe_$id"
            $tsv = Join-Path $uploadRoot "n03-probe-$id.tsv"
            $rows = [N03ShapefileExporter]::Export(
                (Join-Path $sourceRoot ($layer.Stem + '.shp')),
                (Join-Path $sourceRoot ($layer.Stem + '.dbf')),
                $tsv,
                25
            )
            try {
                Invoke-MySql (New-N03TableSql $table 'N03 import validation') |
                    Out-Null
                Invoke-MySql (New-N03LoadSql $tsv $table) | Out-Host
                $values = Get-N03Validation $table
                if ([long]$values[2] -ne 0) {
                    $invalid = Invoke-MySql @"
SELECT feature_id, n03_001, n03_007, ST_NumGeometries(geom),
       ST_IsValid(ST_GeometryN(geom, 1)),
       ST_NumInteriorRings(ST_GeometryN(geom, 1)),
       LEFT(ST_AsText(geom), 500)
FROM prefdb.$table
WHERE ST_IsValid(geom) = 0
LIMIT 1;
"@
                    Write-Output ($invalid -join [Environment]::NewLine)
                }
                if ([long]$values[0] -ne $rows -or
                    [long]$values[1] -ne 0) {
                    $format = (
                        'N03 validation failed for {0}: rows={1}, wrong SRID={2}.'
                    )
                    $message = $format -f `
                        $layer.Name, $values[0], $values[1], $values[2]
                    throw $message
                }
                if ([long]$values[2] -gt 0) {
                    Write-Warning (
                        '{0}: MySQL reports {1} invalid sample geometry.' -f
                        $layer.Name, $values[2]
                    )
                }
                Write-Output (
                    '{0}: {1} sample polygons loaded, SRID 6668' -f
                    $layer.Name, $rows
                )
            } finally {
                Invoke-MySql "DROP TABLE IF EXISTS prefdb.$table;" |
                    Out-Null
                if (Test-Path -LiteralPath $tsv) {
                    Remove-Item -LiteralPath $tsv -Force
                }
            }
        }
        return
    }

    $layers = @(
        @{
            Name = 'admin'
            Stem = 'N03-20260101'
            Stage = 'tbl_n03_admin_boundary_20260101_load'
            Final = 'tbl_n03_admin_boundary_20260101'
            Comment = '2026年1月1日時点の自治体行政区域'
        },
        @{
            Name = 'prefecture'
            Stem = 'N03-20260101_prefecture'
            Stage = 'tbl_n03_prefecture_boundary_20260101_load'
            Final = 'tbl_n03_prefecture_boundary_20260101'
            Comment = '2026年1月1日時点の都道府県行政区域'
        }
    )

    $tableNames = @()
    foreach ($layer in $layers) {
        $tableNames += $layer.Stage
        $tableNames += $layer.Final
    }
    $quotedNames = "'" + ($tableNames -join "','") + "'"
    $existing = Invoke-MySql @"
SELECT COUNT(*)
FROM information_schema.tables
WHERE table_schema = 'prefdb'
  AND table_name IN ($quotedNames);
"@
    if ([int](($existing | Select-Object -Last 1).Trim()) -ne 0) {
        throw 'An N03 target or staging table already exists; refusing to overwrite.'
    }

    $files = @{}
    foreach ($layer in $layers) {
        $shp = Join-Path $sourceRoot ($layer.Stem + '.shp')
        $dbf = Join-Path $sourceRoot ($layer.Stem + '.dbf')
        if (-not (Test-Path -LiteralPath $shp -PathType Leaf) -or
            -not (Test-Path -LiteralPath $dbf -PathType Leaf)) {
            throw "Missing SHP/DBF pair for layer $($layer.Name)."
        }
        $tsv = Join-Path $uploadRoot (
            'n03-' + $layer.Name + '-20260101-' +
            [guid]::NewGuid().ToString('N') + '.tsv'
        )
        $rows = [N03ShapefileExporter]::Export(
            $shp, $dbf, $tsv, [long]::MaxValue
        )
        $files[$layer.Name] = @{
            Path = $tsv
            Rows = $rows
            Table = $layer.Stage
        }
        Write-Output (
            'Prepared {0}: {1} rows, {2} bytes' -f
            $layer.Name, $rows, (Get-Item -LiteralPath $tsv).Length
        )
    }

    foreach ($layer in $layers) {
        Invoke-MySql (New-N03TableSql $layer.Stage $layer.Comment) |
            Out-Null
    }

    foreach ($layer in $layers) {
        Invoke-MySql (
            New-N03LoadSql $files[$layer.Name].Path $layer.Stage
        ) | Out-Host
        $values = Get-N03Validation $layer.Stage
        if ([long]$values[0] -ne $files[$layer.Name].Rows -or
            [long]$values[1] -ne 0) {
            throw "N03 row-count or SRID validation failed for $($layer.Name)."
        }
        if ([long]$values[2] -gt 0) {
            Write-Warning (
                '{0}: MySQL reports {1} invalid geometries; not repaired.' -f
                $layer.Name, $values[2]
            )
        }
    }

    foreach ($layer in $layers) {
        Invoke-MySql @"
ALTER TABLE prefdb.$($layer.Stage)
    ADD INDEX ix_n03_code (n03_007),
    ADD SPATIAL INDEX sx_n03_geom (geom);
"@ | Out-Null
    }

    Invoke-MySql @"
RENAME TABLE
    prefdb.$($layers[0].Stage) TO prefdb.$($layers[0].Final),
    prefdb.$($layers[1].Stage) TO prefdb.$($layers[1].Final);
"@ | Out-Null

    foreach ($layer in $layers) {
        $values = Get-N03Validation $layer.Final
        Write-Output (
            '{0}: {1} rows, wrong SRID={2}, invalid geometries={3}' -f
            $layer.Final, $values[0], $values[1], $values[2]
        )
    }

    foreach ($entry in $files.Values) {
        Remove-Item -LiteralPath $entry.Path -Force
    }
}
finally {
    if ($passwordPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    }
    if ($hadPassword) {
        $env:MYSQL_PWD = $savedPassword
    } else {
        Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
    }
}
