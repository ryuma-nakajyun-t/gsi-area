# GSI Area

国土地理院の面積データのSQL生成・Web表示、気象データ取得、行政区域データのMySQL登録をまとめたリポジトリです。

## プロジェクト構成

- `ansible/` — Windows/LinuxへのMySQL導入とスキーマ・面積SQLの適用
- `sql-generator/` — 面積SQL生成と気象庁データ取得のSpring Boot MVCアプリ
- `springboot-area/` — 都道府県・市区町村の面積を表示するSpring Bootアプリ
- `tools/n03/gml/` — Java GML取込ツール、実行スクリプト、Javadoc
- `tools/n03/shp/` — 旧SHP取込スクリプト
- `data/n03/20260101/` — N03 GML原本ZIPと展開データ（ローカル専用）

Mavenプロジェクトは `sql-generator/` と `springboot-area/` に分かれています。
JavaソースやSQLは各プロジェクト・ツールの役割別ディレクトリに置き、ダウンロードデータや生成物はアプリのソースと分離しています。

## 前提環境

- Java 21、Apache Maven
- MySQL 8.4
- Ansibleを実行するLinuxまたはWSL環境（Ansible用）
- SQL生成時はインターネット接続

## SQL生成

Spring MVCアプリを起動します。面積SQL生成と気象データ取得の使い方は [SQL Generator手順](sql-generator/README.md) を参照してください。

```powershell
Set-Location C:\git\gsi-area\sql-generator
mvn test
mvn spring-boot:run
```

ブラウザーで <http://localhost:8080/> を開き、調査日を指定して面積SQLをダウンロードします。気象データ画面は `/weather` と `/weather/national` です。

生成したSQLをSpring Boot側の初期データファイルへ同期する場合:

```powershell
$source = Join-Path `
  'C:\git\gsi-area\sql-generator\output' `
  'insert_tbl_area_20260701.sql'
$destination = Join-Path `
  'C:\git\gsi-area\springboot-area\database' `
  '02_seed_area_20260701.sql'
Copy-Item -LiteralPath $source -Destination $destination -Force
```

## Spring Bootアプリ

アプリのDB接続情報を環境変数で設定して起動します。

```powershell
Set-Location C:\git\gsi-area\springboot-area
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/prefdb"
$env:DB_USERNAME = "pref_app"
$env:DB_PASSWORD = "MySQLに設定したパスワード"
mvn test
mvn spring-boot:run
```

都道府県マスターと47件のデータを含む `prefdb.tbl_prefecture` が必要です。詳細なDB準備手順は `springboot-area/README.md` を参照してください。

両方のSpring Bootアプリは既定でポート8080を使用します。同時に起動する場合は、片方のポートを変更してください。

## MySQLの導入

AnsibleをWSL/Linuxから実行します。接続情報と対象ホストの準備後、`ansible/README.md` に従ってPlaybookを実行してください。Windows/Linuxのインベントリ、パスワードなどのローカル設定ファイルはGitへ登録しないでください。

## 行政区域GMLのMySQL登録

Java 21とMySQL 8.4がインストール済みで、GML一式を `data/n03/20260101/N03-20260101_GML` に展開した状態で実行します。ZIP原本も同じディレクトリに保管します。最初に各レイヤー25件を検証し、問題がなければ全件を登録します。

```powershell
& 'C:\git\gsi-area\tools\n03\gml\import-n03-gml.ps1' -TestOnly
& 'C:\git\gsi-area\tools\n03\gml\import-n03-gml.ps1' -ReplaceExisting
```

スクリプトはJavaのストリームXML解析とXPathで属性を読み、GMLの曲線・面参照からMySQL用の空間データを生成します。パスワードはプロンプトで非表示入力します。MySQLが無効と判定する形状は自動修復せず、件数を警告・報告します。

既存テーブルがある場合は `-ReplaceExisting` が必要です。旧テーブルは `*_shp_backup` 名へ退避し、検証が済むまで削除しません。
従来のSHP方式スクリプト [import-n03.ps1](tools/n03/shp/import-n03.ps1) は、今回のGML再構成には使用しません。

Java APIのJavadoc:
[N03GmlExporter.html](tools/n03/gml/docs/javadoc/jp/gsi/area/n03/N03GmlExporter.html)

Javadocを再生成する場合:

```powershell
$javadoc = Join-Path `
  'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin' `
  'javadoc.exe'
$sourceRoot = Join-Path `
  'C:\git\gsi-area\tools\n03\gml' `
  'src\main\java\jp\gsi\area\n03'
$javaSource = Join-Path $sourceRoot 'N03GmlExporter.java'
& $javadoc -Xdoclint:all -encoding UTF-8 -charset UTF-8 `
  -docencoding UTF-8 `
  -d 'C:\git\gsi-area\tools\n03\gml\docs\javadoc' `
  $javaSource
```

## 各プロジェクトの詳細

- [Ansible手順](ansible/README.md)
- [SQL Generator手順](sql-generator/README.md)
- [Spring Boot手順](springboot-area/README.md)
