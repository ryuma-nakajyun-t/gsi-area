# GSI Area SQL Generator / JMA Weather Downloader

国土地理院の面積CSVから指定日の都道府県・市区町村データを読み込み、MySQL登録用SQLをダウンロードできるSpring Bootアプリです。

PDFの表を画像認識するのではなく、国土地理院が公開しているCSVを使います。面積調の掲載ページを調べ、指定日の列を含むCSVを取得します。

## 構成

- Java 21
- Spring Boot 3.5.6
- Spring MVC / Thymeleaf
- Apache Commons CSV / jsoup

## 起動

JDK 21、Apache Maven、インターネット接続が必要です。PowerShellでプロジェクトフォルダーへ移動し、次を実行します。

```powershell
Set-Location C:\git\gsi-area\sql-generator
mvn spring-boot:run
```

ブラウザーで <http://localhost:8080/> を開き、調査日と登録者名を入力して「SQLを生成してダウンロード」を選びます。SQLファイル名は `insert_tbl_area_YYYYMMDD.sql` です。

初期表示の調査日は2026年7月1日、登録者名は`master`です。対応する調査日は令和元年5月1日以降です。対象日のCSVが存在しない場合、SQLは生成されず、画面にエラーが表示されます。

### 気象庁の過去データ

<http://localhost:8080/weather> を開くと、東京の観測地点について期間と日別項目を指定できます。初期値は1875年6月1日から昨日までで、気温・降水量・日照・風の主要項目を選択しています。

気象庁の1回あたりのデータ量上限に対応するため、40年を超える期間は複数回に分けて取得し、個別CSVをZIPにまとめて返します。分割CSVは品質・均質性情報を保つため結合せず、取得リクエストの間に1秒待機します。ダウンロード処理はユーザーが送信したときだけ実行します。

全国の観測所を使う場合は <http://localhost:8080/weather/national> を開き、気象庁の地域と観測所を選択します。観測所単位でCSVを取得でき、「MySQLに登録」を選ぶと取得したCSVまたはZIPを `prefdb.tbl_jma_weather_download` に保存します。同じ観測所・期間・気象項目の登録は上書きします。元ファイルをそのまま保存するため、気象庁の複数ヘッダーや品質情報も保持されます。

DB登録を使うには、MySQLで次のテーブルを作成し、Spring Bootの起動環境に接続情報を設定してください。接続情報が未設定でも、CSVダウンロードと面積SQL生成は利用できます。

```sql
SOURCE C:/git/gsi-area/sql-generator/database/03_create_tbl_jma_weather_download.sql;
```

```powershell
$env:WEATHER_DB_URL = "jdbc:mysql://localhost:3306/prefdb?serverTimezone=Asia/Tokyo"
$env:WEATHER_DB_USERNAME = "root"
$env:WEATHER_DB_PASSWORD = "your-password"
mvn spring-boot:run
```

## SQLの処理内容

- 郡・振興局の集計行や全国合計は除外し、都道府県と市区町村の行を出力します。
- 公式備考と面積調PDFの出典情報を保持します。
- SQLは文字コードUTF-8、`prefdb`データベースを対象にし、トランザクションと分割INSERTを含みます。
- SQLを生成するだけで、データベースへの登録は行いません。

## データベースへの登録

`database/01_create_tbl_area.sql` は `prefdb.tbl_local_government`、
`prefdb.tbl_area_survey`、`prefdb.tbl_area` を作成します。
既存の `tbl_prefecture` と47都道府県のレコードが必要です。
テーブル名とカラムには説明コメントが含まれます。

```sql
SOURCE C:/git/gsi-area/sql-generator/database/01_create_tbl_area.sql;
SOURCE C:/git/gsi-area/sql-generator/output/insert_tbl_area_20260701.sql;
```

旧スキーマの `tbl_area` があるデータベースは、DDLを作り直す代わりに移行SQLを一度実行します。移行元テーブルは `tbl_area_legacy` として保持されます。

```sql
SOURCE C:/git/gsi-area/sql-generator/database/migrate_area_history.sql;
```

MySQLへファイルをリダイレクトして実行する場合は、UTF-8を指定してください。

```powershell
mysql --default-character-set=utf8mb4 -u root -p prefdb < C:\git\gsi-area\sql-generator\output\insert_tbl_area_20260701.sql
```

生成したSQLをSpring Boot側の初期データファイルへ反映する場合:

```powershell
Copy-Item -LiteralPath 'C:\git\gsi-area\sql-generator\output\insert_tbl_area_20260701.sql' `
  -Destination 'C:\git\gsi-area\springboot-area\database\02_seed_area_20260701.sql' -Force
```

生成SQLは通常の `INSERT` 文です。重複登録を避けるため一度だけ実行し、同じ調査日・自治体コードの登録がある場合はデータの状態を先に確認してください。

## テスト

```powershell
mvn test
```

## 出典

- [国土地理院「過去の面積調・CSV形式」](https://www.gsi.go.jp/KOKUJYOHO/OLD-MENCHO-title.htm)
- 生成SQLの各行には該当する面積調PDFの出典名・URLを記録します。
