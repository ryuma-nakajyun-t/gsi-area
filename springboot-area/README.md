# springboot-area

国土地理院の面積調に基づく、都道府県・市区町村の面積一覧を表示するSpring Bootアプリです。

## 構成

- Java 21
- Spring Boot 3.5.6
- Spring MVC / Thymeleaf
- Spring JDBC
- MySQL

## データベース準備

Windows上のMySQLを起動し、MySQLクライアントで `prefdb` を選択してください。
面積テーブルの外部キーが `tbl_prefecture.prefecture_code` を参照するため、
既存の `tbl_prefecture` と47都道府県のレコードが必要です。

新規データベースでは、次の順で実行します。

1. `database/01_create_tbl_area.sql` で自治体マスター・調査出典・面積履歴テーブルを作成します。
2. `database/02_seed_area_20260701.sql` で2026年7月1日時点の面積データを登録します。

旧スキーマの `tbl_area` がすでにある場合は、先に
`database/migrate_area_history.sql` を一度だけ実行してください。
移行元のテーブルは `tbl_area_legacy` として保持されます。
移行後に旧データをシードSQLで再登録しないでください。

テーブルの役割:

- `tbl_prefecture`: 都道府県マスター
- `tbl_prefecture_capital`: 都道府県庁所在地の市区名・座標
- `tbl_local_government`: 自治体コード・所属都道府県・区分・名称
- `tbl_area_survey`: 調査日ごとの出典情報
- `tbl_area`: 自治体と調査日の組み合わせごとの面積・備考

全テーブルを準備したあと、テーブル名・全カラムに説明コメントを付ける場合は次を一度実行します。

```sql
SOURCE C:/git/gsi-area/springboot-area/database/comment_prefdb_schema.sql;
```

このSQLの最後に表示される`tables_missing_comments`と`columns_missing_comments`がどちらも`0`なら完了です。

MySQLの `mysql>` プロンプトでの実行例:

```sql
SOURCE C:/git/gsi-area/springboot-area/database/01_create_tbl_area.sql;
SOURCE C:/git/gsi-area/springboot-area/database/02_seed_area_20260701.sql;
```

既存データの移行:

```sql
SOURCE C:/git/gsi-area/springboot-area/database/migrate_area_history.sql;
```

移行SQLは、同じ自治体コードに複数の基本情報がある場合や、同じ調査日に
複数の出典情報がある場合、主キー重複で停止します。元の`tbl_area`は
リネーム前なので保持されます。状態を確認してから再試行してください。

シードSQLは47都道府県と市区町村1,918件を登録します。再実行すると主キー重複になります。

アプリ用ユーザーには、対象テーブルの読み取り権限だけを付与できます。
N03行政区域図を利用する場合は、N03境界テーブルにも読み取り権限を付与してください。

```sql
CREATE USER 'pref_app'@'localhost' IDENTIFIED BY '自分で設定するパスワード';
GRANT SELECT ON prefdb.tbl_area TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_area_survey TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_local_government TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_prefecture TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_n03_admin_boundary_20260101 TO 'pref_app'@'localhost';
```

既にユーザーがある場合は `CREATE USER` を再実行せず、権限設定を確認してください。

N03行政区域テーブルがまだない場合は、プロジェクトルートの
`tools/n03/gml/import-n03-gml.ps1` を一度実行して作成してください。
スクリプトはMySQLサーバーとJava 21を必要とします。実行後、ブラウザーで
<http://localhost:8080/map> を開くと、都道府県を選択して市区町村境界を表示できます。

## 起動

PowerShellでプロジェクトフォルダーへ移動し、接続設定を環境変数で渡して起動します。
パスワードはソースコードやGitに保存しないでください。

```powershell
Set-Location C:\git\gsi-area\springboot-area
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/prefdb"
$env:DB_USERNAME = "pref_app"
$env:DB_PASSWORD = "MySQLに設定したパスワード"
mvn spring-boot:run
```

ブラウザーで <http://localhost:8080/areas> を開くと、DB内の最新調査日の面積一覧を表示します。

## データ出典

- 国土地理院「令和8年全国都道府県市区町村別面積調（令和8年7月1日時点）」
- <https://www.gsi.go.jp/KOKUJYOHO/MENCHO/backnumber/GSI-menseki20260701.pdf>
