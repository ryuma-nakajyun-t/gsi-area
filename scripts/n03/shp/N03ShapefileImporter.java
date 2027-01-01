import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class N03ShapefileImporter {

    private static final String MYSQL = "C:\\Program Files\\MySQL\\MySQL Server 8.4\\bin\\mysql.exe";
    private static final Path DEFAULT_SOURCE = Path
            .of("C:\\git\\gsi-area\\scripts\\n03\\data\\n03\\20260101\\N03-20260101_GML");
    private static final Path DEFAULT_UPLOAD = Path.of("C:\\ProgramData\\MySQL\\MySQL Server 8.4\\Uploads");

    /**
     * 指定処理を実行する。
     */
    private record Layer(String name, String stem, String stage, String finalName, String comment) {
    }

    /**
     * 指定処理を実行する。
     */
    private record Ring(int start, int count, double area, boolean exterior) {
    }

    /**
     * ユーティリティクラスのため、インスタンス生成を許可しない。
     */
    private N03ShapefileImporter() {
    }

    /**
     * コマンドライン引数を解釈し、検証モードまたは本番インポートを実行する。
     *
     * @param args 入力先、アップロード先、検証モードを指定する引数
     * @throws Exception 実行環境、変換、MySQL処理のいずれかで発生した例外
     */
    public static void main(String[] args) throws Exception {
        Path sourceDirectory = DEFAULT_SOURCE;
        Path uploadDirectory = DEFAULT_UPLOAD;
        boolean testOnly = false;

        // コマンドライン引数を読み、検証モードと入出力先を決定する。
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--source" -> sourceDirectory = Path.of(args[++i]).toAbsolutePath().normalize();
                case "--upload" -> uploadDirectory = Path.of(args[++i]).toAbsolutePath().normalize();
                case "--test-only" -> testOnly = true;
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        if (!Files.isRegularFile(Path.of(MYSQL))) {
            throw new IOException("MySQL client not found: " + MYSQL);
        }
        if (!Files.isDirectory(sourceDirectory)) {
            throw new IOException("Source directory not found: " + sourceDirectory);
        }
        if (!Files.isDirectory(uploadDirectory)) {
            throw new IOException("MySQL secure upload directory not found: " + uploadDirectory);
        }

        String password = System.getenv("MYSQL_PWD");
        if (password == null || password.isBlank()) {
            if (System.console() == null) {
                throw new IOException("MYSQL_PWD is not set and no console is available.");
            }
            char[] secret = System.console().readPassword("MySQL root password: ");
            password = new String(secret);
            java.util.Arrays.fill(secret, '\0');
        }

        try {
            Map<String, String> environment = new LinkedHashMap<>();
            environment.put("MYSQL_PWD", password);

            List<Layer> layers = List.of(
                    new Layer("admin", "N03-20260101",
                            "tbl_n03_admin_boundary_20260101_load",
                            "tbl_n03_admin_boundary_20260101",
                            "2026年1月1日時点の自治体行政区域"),
                    /**
                     * 指定処理を実行する。
                     */
                    new Layer("prefecture", "N03-20260101_prefecture",
                            "tbl_n03_prefecture_boundary_20260101_load",
                            "tbl_n03_prefecture_boundary_20260101",
                            "2026年1月1日時点の都道府県行政区域"));

            if (testOnly) {
                // 本番投入前に各レイヤー25件だけ検証用テーブルへロードする。
                for (Layer layer : layers) {
                    Path shp = sourceDirectory.resolve(layer.stem + ".shp");
                    Path dbf = sourceDirectory.resolve(layer.stem + ".dbf");
                    if (!Files.isRegularFile(shp) || !Files.isRegularFile(dbf)) {
                        throw new IOException("Missing SHP/DBF pair for layer " + layer.name);
                    }
                    String table = "n03_probe_" + java.util.UUID.randomUUID().toString().replace("-", "");
                    Path tsv = uploadDirectory.resolve("n03-probe-" + table.substring(10) + ".tsv");
                    long rows = exportShpDbf(shp, dbf, tsv, 25);
                    try {
                        /**
                         * 指定処理を実行する。
                         */
                        mysql(environment, tableSql(table, "N03 import validation"));
                        /**
                         * 指定処理を実行する。
                         */
                        mysql(environment, loadSql(tsv, table));
                        List<String> validation = validation(environment, table);
                        if (rows != Long.parseLong(validation.get(0))
                                || !"0".equals(validation.get(1))) {
                            throw new IOException("N03 validation failed for " + layer.name);
                        }
                        if (Long.parseLong(validation.get(2)) > 0) {
                            System.out.printf("%s: %s invalid sample geometries%n",
                                    layer.name, validation.get(2));
                        }
                        System.out.printf("%s: %d sample polygons loaded, SRID 6668%n",
                                layer.name, rows);
                    } finally {
                        mysql(environment, "DROP TABLE IF EXISTS prefdb." + table + ";");
                        Files.deleteIfExists(tsv);
                    }
                }
                return;
            }

            // 既存のステージング名または最終テーブルがあれば二重投入を防ぐ。
            String names = layers.stream()
                    .flatMap(layer -> java.util.stream.Stream.of(layer.stage, layer.finalName))
                    .map(name -> "'" + name + "'")
                    .collect(java.util.stream.Collectors.joining(","));
            String existing = mysql(environment,
                    "SELECT COUNT(*) FROM information_schema.tables "
                            + "WHERE table_schema='prefdb' AND table_name IN (" + names + ");");
            if (!existing.trim().endsWith("\t0") && !existing.trim().equals("0")) {
                throw new IOException(
                        "An N03 target or staging table already exists; refusing to overwrite.");
            }

            Map<String, ExportResult> files = new LinkedHashMap<>();
            for (Layer layer : layers) {
                Path shp = sourceDirectory.resolve(layer.stem + ".shp");
                Path dbf = sourceDirectory.resolve(layer.stem + ".dbf");
                if (!Files.isRegularFile(shp) || !Files.isRegularFile(dbf)) {
                    throw new IOException("Missing SHP/DBF pair for layer " + layer.name);
                }
                Path tsv = uploadDirectory.resolve("n03-" + layer.name + "-20260101-"
                        + java.util.UUID.randomUUID().toString().replace("-", "") + ".tsv");
                long rows = exportShpDbf(shp, dbf, tsv, Long.MAX_VALUE);
                files.put(layer.name, new ExportResult(tsv, rows));
                System.out.printf("Prepared %s: %d rows, %d bytes%n",
                        layer.name, rows, Files.size(tsv));
            }

            try {
                for (Layer layer : layers) {
                    /**
                     * 指定処理を実行する。
                     */
                    mysql(environment, tableSql(layer.stage, layer.comment));
                }
                for (Layer layer : layers) {
                    ExportResult result = files.get(layer.name);
                    /**
                     * 指定処理を実行する。
                     */
                    mysql(environment, loadSql(result.path, layer.stage));
                    List<String> validation = validation(environment, layer.stage);
                    if (result.rows != Long.parseLong(validation.get(0))
                            || !"0".equals(validation.get(1))) {
                        throw new IOException(
                                "N03 row-count or SRID validation failed for " + layer.name);
                    }
                    if (Long.parseLong(validation.get(2)) > 0) {
                        System.out.printf("%s: MySQL reports %s invalid geometries; not repaired.%n",
                                layer.name, validation.get(2));
                    }
                }
                for (Layer layer : layers) {
                    mysql(environment,
                            "ALTER TABLE prefdb." + layer.stage
                                    + " ADD INDEX ix_n03_code (n03_007),"
                                    + " ADD SPATIAL INDEX sx_n03_geom (geom);");
                }
                /**
                 * 指定処理を実行する。
                 */
                mysql(environment,
                        "RENAME TABLE prefdb." + layers.get(0).stage + " TO prefdb."
                                + layers.get(0).finalName + ", prefdb." + layers.get(1).stage
                                + " TO prefdb." + layers.get(1).finalName + ";");

                for (Layer layer : layers) {
                    List<String> validation = validation(environment, layer.finalName);
                    System.out.printf("%s: %s rows, wrong SRID=%s, invalid geometries=%s%n",
                            layer.finalName, validation.get(0),
                            validation.get(1), validation.get(2));
                }
            } finally {
                for (ExportResult result : files.values()) {
                    Files.deleteIfExists(result.path);
                }
            }
        } finally {
            // MYSQL_PWDは子プロセスへだけ設定し、このプロセスの環境変数は変更しない。
        }
    }

    /**
     * 対象データを出力する。
     */
    private record ExportResult(Path path, long rows) {
    }

    /**
     * SHP PolygonとDBF属性を読み、MySQL LOAD DATA用のTSVへ変換する。
     *
     * @param shpPath    SHPファイルのパス
     * @param dbfPath    DBFファイルのパス
     * @param outputPath 変換後TSVの出力先
     * @param maxRows    処理する最大レコード数
     * @return TSVへ出力したレコード数
     * @throws IOException ファイル形式が不正または読み書きに失敗した場合
     */
    private static long exportShpDbf(
            Path shpPath, Path dbfPath, Path outputPath, long maxRows) throws IOException {
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (var shp = Files.newByteChannel(shpPath);
                var dbf = Files.newByteChannel(dbfPath);
                var writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            ByteBuffer dbfHeader = readExactly(dbf, 32);
            int dbfRecords = dbfHeader.order(ByteOrder.LITTLE_ENDIAN).getInt(4);
            int headerLength = Short.toUnsignedInt(dbfHeader.order(ByteOrder.LITTLE_ENDIAN).getShort(8));
            int recordLength = Short.toUnsignedInt(dbfHeader.order(ByteOrder.LITTLE_ENDIAN).getShort(10));
            if (dbfRecords < 0 || headerLength < 33 || recordLength < 1
                    || (headerLength - 33) % 32 != 0) {
                throw new IOException("Invalid DBF header.");
            }

            dbf.position(32);
            Map<String, Field> fields = new LinkedHashMap<>();
            int offset = 1;
            int fieldCount = (headerLength - 33) / 32;
            for (int i = 0; i < fieldCount; i++) {
                ByteBuffer descriptor = readExactly(dbf, 32);
                byte[] nameBytes = new byte[11];
                descriptor.position(0);
                descriptor.get(nameBytes);
                String name = StandardCharsets.UTF_8.decode(
                        ByteBuffer.wrap(nameBytes)).toString().trim();
                int length = Byte.toUnsignedInt(descriptor.get(16));
                fields.put(name, new Field(offset, length));
                offset += length;
            }
            if (offset != recordLength) {
                throw new IOException("DBF record length mismatch.");
            }
            dbf.position(headerLength);

            /**
             * 入力データを読み込む。
             */
            readExactly(shp, 100);
            /**
             * 対象データを出力する。
             */
            return exportRecords(shp, dbf, dbfRecords, recordLength, fields,
                    writer, maxRows);
        }
    }

    /**
     * 指定処理を実行する。
     */
    private record Field(int offset, int length) {
    }

    /**
     * SHPレコードとDBFレコードを対応付け、WKBをTSVへ出力する。
     *
     * @param shp          SHP入力チャネル
     * @param dbf          DBF入力チャネル
     * @param dbfRecords   DBFヘッダーに記録されたレコード数
     * @param recordLength DBFの1レコード長
     * @param fields       DBFフィールド名とTSV用オフセット
     * @param writer       TSV出力ライター
     * @param maxRows      処理する最大レコード数
     * @return TSVへ出力したレコード数
     * @throws IOException SHP/DBFが不正またはレコード数が一致しない場合
     */
    /**
     * 対象データを出力する。
     */
    private static long exportRecords(
            java.nio.channels.SeekableByteChannel shp,
            java.nio.channels.SeekableByteChannel dbf,
            int dbfRecords,
            int recordLength,
            Map<String, Field> fields,
            java.io.BufferedWriter writer,
            long maxRows) throws IOException {
        String[] required = { "N03_001", "N03_002", "N03_003", "N03_004", "N03_005", "N03_007" };
        for (String name : required) {
            if (!fields.containsKey(name)) {
                throw new IOException("Missing DBF field " + name);
            }
        }

        shp.position(100);
        long written = 0;
        long shapeRecords = 0;
        while (shp.position() < shp.size() && written < maxRows) {
            /**
             * 入力データを読み込む。
             */
            readBigEndianInt32(shp);
            int contentWords = readBigEndianInt32(shp);
            int contentLength = contentWords * 2;
            if (contentLength < 4 || contentLength > shp.size() - shp.position()) {
                throw new IOException("Invalid SHP record length.");
            }
            ByteBuffer shape = readExactly(shp, contentLength);
            ByteBuffer dbfRecord = readExactly(dbf, recordLength);
            shapeRecords++;
            if (dbfRecord.get(0) == 0x2a) {
                continue;
            }
            int shapeType = shape.order(ByteOrder.LITTLE_ENDIAN).getInt(0);
            if (shapeType != 5) {
                throw new IOException("Expected Polygon record type 5, got " + shapeType);
            }
            int partCount = shape.order(ByteOrder.LITTLE_ENDIAN).getInt(36);
            int pointCount = shape.order(ByteOrder.LITTLE_ENDIAN).getInt(40);
            if (partCount < 1 || pointCount < 4) {
                throw new IOException("Invalid polygon dimensions.");
            }
            int pointsOffset = 44 + partCount * 4;
            if (pointsOffset + pointCount * 16L > contentLength) {
                throw new IOException("Truncated polygon coordinates.");
            }

            List<Ring> rings = new ArrayList<>();
            int[] partStarts = new int[partCount];
            for (int i = 0; i < partCount; i++) {
                partStarts[i] = shape.order(ByteOrder.LITTLE_ENDIAN).getInt(44 + i * 4);
                int end = i + 1 < partCount ? partStarts[i + 1] : pointCount;
                double area = ringArea(shape, pointsOffset, partStarts[i], end - partStarts[i]);
                if (area == 0) {
                    throw new IOException("A polygon ring has zero area.");
                }
                rings.add(new Ring(partStarts[i], end - partStarts[i], Math.abs(area), area < 0));
            }

            byte[] wkb = toMultiPolygonWkb(shape, pointsOffset, rings);
            for (String name : required) {
                Field field = fields.get(name);
                dbfRecord.position(field.offset);
                byte[] valueBytes = new byte[field.length];
                dbfRecord.get(valueBytes);
                String value = StandardCharsets.UTF_8.decode(
                        ByteBuffer.wrap(valueBytes)).toString().trim();
                writer.write(escapeTsv(value));
                writer.write('\t');
            }
            writer.write(Base64.getEncoder().encodeToString(wkb));
            writer.write('\n');
            written++;
        }
        if (maxRows == Long.MAX_VALUE
                && (shapeRecords != dbfRecords || dbf.position() < dbf.size())) {
            throw new IOException("SHP and DBF record counts differ.");
        }
        return written;
    }

    /**
     * 指定リングの外積面積を計算し、外環と内環を判別できる符号付き値を返す。
     *
     * @param shape        SHPレコードのバイナリデータ
     * @param pointsOffset 座標列の開始オフセット
     * @param start        リングの開始点インデックス
     * @param count        リングに含まれる点数
     * @return リングの符号付き平面面積
     */
    private static double ringArea(ByteBuffer shape, int pointsOffset, int start, int count) {
        double area = 0;
        for (int i = 0; i < count; i++) {
            int current = start + i;
            int next = start + (i + 1) % count;
            int currentOffset = pointsOffset + current * 16;
            int nextOffset = pointsOffset + next * 16;
            double x1 = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(currentOffset);
            double y1 = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(currentOffset + 8);
            double x2 = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(nextOffset);
            double y2 = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(nextOffset + 8);
            area += x1 * y2 - x2 * y1;
        }
        return area;
    }

    /**
     * 外環と内環をMySQLが解釈できるEWKBではないMultiPolygon WKBへ変換する。
     *
     * @param shape        SHPレコードのバイナリデータ
     * @param pointsOffset 座標列の開始オフセット
     * @param rings        外環・内環を含むリング一覧
     * @return バイナリのMultiPolygon WKB
     */
    private static byte[] toMultiPolygonWkb(
            ByteBuffer shape, int pointsOffset, List<Ring> rings) {
        // 外環と内環を一つのMultiPolygon形式へまとめる。
        List<List<Ring>> polygons = new ArrayList<>();
        List<Ring> holes = new ArrayList<>();
        for (Ring ring : rings) {
            if (ring.exterior) {
                polygons.add(new ArrayList<>(List.of(ring)));
            } else {
                holes.add(ring);
            }
        }
        for (Ring hole : holes) {
            double x = shape.order(ByteOrder.LITTLE_ENDIAN)
                    .getDouble(pointsOffset + hole.start * 16);
            double y = shape.order(ByteOrder.LITTLE_ENDIAN)
                    .getDouble(pointsOffset + hole.start * 16 + 8);
            int containing = -1;
            double smallest = Double.MAX_VALUE;
            for (int i = 0; i < polygons.size(); i++) {
                Ring exterior = polygons.get(i).get(0);
                if (exterior.area < smallest && containsPoint(
                        shape, pointsOffset, exterior, x, y)) {
                    containing = i;
                    smallest = exterior.area;
                }
            }
            if (containing < 0) {
                throw new IllegalArgumentException(
                        "A hole ring is not contained by an exterior ring.");
            }
            polygons.get(containing).add(hole);
        }

        int size = 9;
        for (List<Ring> polygon : polygons) {
            size += 9;
            for (Ring ring : polygon) {
                size += (int) (4L + ring.count * 16L);
            }
        }
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(size);
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.put((byte) 1);
        buffer.putInt(6);
        buffer.putInt(polygons.size());
        for (List<Ring> polygon : polygons) {
            buffer.put((byte) 1);
            buffer.putInt(3);
            buffer.putInt(polygon.size());
            for (Ring ring : polygon) {
                buffer.putInt(ring.count);
                for (int i = 0; i < ring.count; i++) {
                    int point = ring.start + ring.count - 1 - i;
                    int offset = pointsOffset + point * 16;
                    buffer.putDouble(shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(offset));
                    buffer.putDouble(shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(offset + 8));
                }
            }
        }
        byte[] result = new byte[buffer.position()];
        buffer.flip();
        buffer.get(result);
        return result;
    }

    /**
     * 指定点がリング内に含まれるか、レイキャスト方式で判定する。
     *
     * @param shape        SHPレコードのバイナリデータ
     * @param pointsOffset 座標列の開始オフセット
     * @param ring         判定対象のリング
     * @param x            判定点のX座標
     * @param y            判定点のY座標
     * @return 点がリング内にある場合はtrue
     */
    private static boolean containsPoint(
            ByteBuffer shape, int pointsOffset, Ring ring, double x, double y) {
        boolean inside = false;
        int previous = ring.start + ring.count - 1;
        for (int i = 0; i < ring.count; i++) {
            int current = ring.start + i;
            int currentOffset = pointsOffset + current * 16;
            int previousOffset = pointsOffset + previous * 16;
            double currentX = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(currentOffset);
            double currentY = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(currentOffset + 8);
            double previousX = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(previousOffset);
            double previousY = shape.order(ByteOrder.LITTLE_ENDIAN).getDouble(previousOffset + 8);
            if ((currentY > y) != (previousY > y)
                    && x < (previousX - currentX) * (y - currentY)
                            / (previousY - currentY) + currentX) {
                inside = !inside;
            }
            previous = current;
        }
        return inside;
    }

    /**
     * TSVフィールドで区切り文字として解釈される記号をエスケープする。
     *
     * @param value エスケープ前のDBF文字列
     * @return TSVで安全に使用できる文字列
     */
    private static String escapeTsv(String value) {
        return value.replace("\\", "\\\\")
                .replace("\t", "\\t")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
    }

    /**
     * N03行政区域テーブルを作成するSQLを生成する。
     *
     * @param tableName 作成するテーブル名
     * @param comment   テーブルへ設定する説明
     * @return CREATE TABLE文
     */
    private static String tableSql(String tableName, String comment) {
        return """
                CREATE TABLE prefdb.%s (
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='%s';
                """.formatted(tableName, comment);
    }

    /**
     * TSVをテーブルへロードし、WKBをMySQL空間型へ変換するSQLを生成する。
     *
     * @param file      LOAD DATA INFILEで読み込むTSVパス
     * @param tableName 読み込み先テーブル名
     * @return LOAD DATA文
     */
    private static String loadSql(Path file, String tableName) {
        String path = file.toString().replace("\\", "/");
        return """
                LOAD DATA INFILE '%s'
                INTO TABLE prefdb.%s
                CHARACTER SET utf8mb4
                FIELDS TERMINATED BY '\\t' ESCAPED BY '\\\\'
                LINES TERMINATED BY '\\n'
                (@n03_001, @n03_002, @n03_003, @n03_004, @n03_005, @n03_007, @wkb)
                SET n03_001=@n03_001, n03_002=@n03_002, n03_003=@n03_003,
                    n03_004=@n03_004, n03_005=@n03_005, n03_007=@n03_007,
                    geom=ST_GeomFromWKB(FROM_BASE64(@wkb), 6668, 'axis-order=long-lat');
                """.formatted(path, tableName);
    }

    /**
     * 行数、SRID、ジオメトリ妥当性を確認する集計値を取得する。
     *
     * @param environment mysqlコマンドへ渡す環境変数
     * @param table       検証対象テーブル名
     * @return 行数、SRID不正数、無効ジオメトリ数
     * @throws IOException          MySQL実行または出力取得に失敗した場合
     * @throws InterruptedException mysqlプロセス待機中に割り込まれた場合
     */
    private static List<String> validation(Map<String, String> environment, String table)
            throws IOException, InterruptedException {
        String output = mysql(environment,
                "SELECT COUNT(*), COALESCE(SUM(ST_SRID(geom) <> 6668),0), "
                        + "COALESCE(SUM(ST_IsValid(geom)=0),0) FROM prefdb." + table + ";");
        String last = output.strip().lines().reduce((first, second) -> second).orElse("");
        return List.of(last.split("\\t"));
    }

    /**
     * MySQL CLIへSQLを渡し、終了コードが成功でない場合は例外を送出する。
     *
     * @param environment mysqlコマンドへ渡す環境変数
     * @param sql         実行するSQL
     * @return 標準出力と標準エラーを結合した結果
     * @throws IOException          mysqlの起動または終了コードが異常な場合
     * @throws InterruptedException プロセス待機中に割り込まれた場合
     */
    private static String mysql(Map<String, String> environment, String sql)
            throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(
                MYSQL, "--no-defaults", "--protocol=tcp",
                "--host=127.0.0.1", "--port=3306", "--user=root", "--database=prefdb",
                "--default-character-set=utf8mb4", "--batch", "--skip-column-names",
                "--execute=" + sql);
        builder.redirectErrorStream(true);
        builder.environment().putAll(environment);
        Process process = builder.start();
        String output;
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (BufferedReader reader = new BufferedReader(
                new java.io.InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            output = reader.lines().collect(java.util.stream.Collectors.joining("\n"));
        }
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("MySQL command failed: " + output);
        }
        return output;
    }

    /**
     * 指定バイト数を読み切るまでチャネルからデータを取得する。
     *
     * @param channel 読み取り対象チャネル
     * @param length  読み取るバイト数
     * @return 指定長の読み取りバッファ
     * @throws IOException ファイル終端を先に検出した場合
     */
    private static ByteBuffer readExactly(
            java.nio.channels.ReadableByteChannel channel, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) {
                throw new IOException("Unexpected end of source file.");
            }
        }
        buffer.flip();
        return buffer;
    }

    /**
     * SHPヘッダー仕様のビッグエンディアン32ビット整数を読み取る。
     *
     * @param channel 読み取り対象チャネル
     * @return 変換後の符号付き32ビット整数
     * @throws IOException 読み取りに必要な4バイトが存在しない場合
     */
    private static int readBigEndianInt32(
            java.nio.channels.SeekableByteChannel channel) throws IOException {
        ByteBuffer buffer = readExactly(channel, 4);
        buffer.order(ByteOrder.BIG_ENDIAN);
        return buffer.getInt();
    }
}
