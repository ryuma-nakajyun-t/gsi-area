# GSI Area

国土地理院の都道府県座標・面積・位置参照・行政区域データと気象データを扱う統合Webシステムです。

## プロジェクト構成

- `scripts/ansible/` — Windows/LinuxへのMySQL導入とスキーマ・面積SQLの適用
- `springboot-area/` — すべてのWeb画面をまとめた統合Spring Bootアプリ
- `scripts/sql-generator/` — 統合前のSQL生成・気象機能ソース、関連SQL、生成SQL
- `scripts/n03/gml/` — Java GML取込ツール、実行スクリプト、Javadoc
- `scripts/n03/shp/` — 旧SHP取込スクリプト
- `scripts/n03/data/n03/20260101/` — N03 GML原本ZIPと展開データ（ローカル専用）
- `scripts/menseki/data/menseki-pdf/` — 過去の面積調PDF（ローカル専用）

Webシステムは `springboot-area/` から起動します。以前別アプリだった面積SQL生成・気象データ画面もここに統合されています。
`scripts/sql-generator/` には統合前の実装とSQL資材を残しています。ダウンロードデータや生成物はアプリのソースと分離しています。

### アプリ内部の構成

Javaコードは業務機能ごとにまとめ、`area` と GSI関連機能は `jp.co.demo.gsi` 配下に配置しています。

```text
src/main/java/jp/co/demo/
├── AreaApplication.java
├── common/                 # 共通設定、ホーム画面
└── gsi/
    ├── area/               # 面積、面積SQL生成、都道府県座標
    ├── isj/                # 位置参照情報
    ├── n03/                # 行政区域
    ├── operations/         # 操作履歴
    └── weather/             # 気象データ
```

画面資材は共通分と機能別に分けています。

```text
src/main/resources/static/
├── common/                 # 共通CSS、画面遷移処理
├── area/                   # 都道府県座標画面
├── isj/
├── n03/
└── weather/
```

## 前提環境

- Java 21、Apache Maven
- MySQL 8.4
- Ansibleを実行するLinuxまたはWSL環境（Ansible用）
- SQL生成時はインターネット接続

## 過去の面積調PDF

国土地理院の掲載ページから、昭和63年以降の面積調本編PDFと掲載されている概要PDFをダウンロードできます。PDFは `scripts/menseki/data/menseki-pdf/` に保存されます。既に有効なPDFは再ダウンロードしません。

```powershell
Set-Location C:\git\gsi-area\scripts\menseki
mvn -q compile exec:java "-Dexec.mainClass=jp.co.demo.gsi.menseki.HistoricalPdfDownloader" "-Dexec.args=--list-only"
mvn -q compile exec:java "-Dexec.mainClass=jp.co.demo.gsi.menseki.HistoricalPdfDownloader"
```

保存先を指定する場合は、`-Dexec.args=<保存先>` を指定してください。取得元は [国土地理院「過去の面積調（昭和63年以降）」](https://www.gsi.go.jp/KOKUJYOHO/OLD-MENCHO-title.htm) です。

PDFから過去データのSQLを生成する場合は、面積調本編PDFを取得したあとに実行します。
文字データのないPDF（昭和平成期の一部）はWindowsの日本語OCRで読み取り、
PDFの日付・自治体コード・面積を検証してからSQLを出力します。
スキャンPDFはOCR誤認識が残ることがあるため、生成されたSQLを適用する前に
抽出データを原本PDFと照合してください。読み取れない面積がある場合、SQL生成は停止します。

```powershell
Set-Location C:\git\gsi-area\scripts\menseki
mvn -q compile exec:java "-Dexec.mainClass=jp.co.demo.gsi.menseki.HistoricalMensekiImport"
```

生成した `springboot-area\database\03_import_historical_area.sql` は、
`01_create_tbl_area.sql` と `02_seed_area_20260701.sql` の実行後に一度だけ適用します。
令和8年7月1日のデータは既存シードを使用するため、生成SQLには重複登録しません。
行番号も一緒に保存するため、同じ調査日・自治体コードに異なる自治体名が記載された
過去資料も区別できます。

生成したSQLをSpring Boot側の初期データファイルへ同期する場合:

```powershell
$source = Join-Path `
  'C:\git\gsi-area\scripts\sql-generator\output' `
  'insert_tbl_area_20260701.sql'
$destination = Join-Path `
  'C:\git\gsi-area\springboot-area\database' `
  '02_seed_area_20260701.sql'
Copy-Item -LiteralPath $source -Destination $destination -Force
```

## 統合Webシステム

MySQLの接続情報を設定し、統合アプリを起動します。気象データをMySQLに保存する場合は、`WEATHER_DB_*` も設定してください。

```powershell
Set-Location C:\git\gsi-area\springboot-area
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/prefdb"
$env:DB_USERNAME = "pref_app"
$env:DB_PASSWORD = "MySQLに設定したパスワード"
mvn test
mvn spring-boot:run
```

気象データをMySQLへ保存する場合だけ、追加で設定します。

```powershell
$env:WEATHER_DB_URL = "jdbc:mysql://127.0.0.1:3306/prefdb?serverTimezone=Asia/Tokyo"
$env:WEATHER_DB_USERNAME = "pref_app"
$env:WEATHER_DB_PASSWORD = "MySQLに設定したパスワード"
```

ブラウザーで <http://localhost:8080/> を開くと、各画面へのリンクが表示されます。
位置参照情報、面積、行政区域図、面積SQL生成、気象データ取得・履歴を共通メニューから利用できます。
データベースの準備は「データベース準備」節を参照してください。
気象データを保存する場合は、`scripts/sql-generator/database/03_create_tbl_jma_weather_download.sql` を実行し、
`pref_app` にそのテーブルの `SELECT`、`INSERT`、`UPDATE` 権限も付与してください。

## 画面一覧

統合アプリの共通メニューから、次の画面を利用できます。

- `/` — 統合ホーム
- `/pref` — 都道府県代表地点と座標（旧URL `/index` でも表示）
- `/isj` — 位置参照情報の取得・登録・検索
- `/areas` — 都道府県・市区町村の面積一覧と詳細
- `/areas.csv` — 面積一覧のCSVダウンロード
- `/map` — N03行政区域図
- `/area-sql` — 面積データ登録用SQLの生成
- `/weather/national` — 東京を初期選択した全国の気象データ取得画面
- `/weather` — `/weather/national` へ転送する旧URL
- `/weather/downloads`、`/weather/operations` — 気象データの登録履歴・運用状況
- `/operations/logs` — 位置参照情報と気象データの操作履歴

## データベース準備

以下のSQLはMySQLの管理者ユーザーで実行します。`prefdb.tbl_prefecture` と47都道府県のレコードが既に必要です。

面積データの新規セットアップ:

```sql
SOURCE C:/git/gsi-area/springboot-area/database/01_create_tbl_area.sql;
SOURCE C:/git/gsi-area/springboot-area/database/02_seed_area_20260701.sql;
```

旧スキーマの `tbl_area` が既にある場合は、新規作成SQLの代わりに移行SQLを一度実行します。
元テーブルは `tbl_area_legacy` として保持されます。データの状態を確認してから再実行してください。

```sql
SOURCE C:/git/gsi-area/springboot-area/database/migrate_area_history.sql;
```

過去データを取り込む場合は「過去の面積調PDF」の手順で生成した
`springboot-area/database/03_import_historical_area.sql` を一度だけ実行します。
令和8年7月1日のデータはシードSQLに含まれるため、過去データSQLには含まれません。
全テーブルを作成したあと、テーブル名・カラムの説明コメントを付ける場合:

```sql
SOURCE C:/git/gsi-area/springboot-area/database/comment_prefdb_schema.sql;
```

実行結果の `tables_missing_comments` と `columns_missing_comments` がどちらも `0` なら完了です。
シードSQLは47都道府県と市区町村1,918件を登録します。同じシードを重複して実行しないでください。

位置参照情報を新規作成する場合:

```sql
SOURCE C:/git/gsi-area/springboot-area/database/05_create_tbl_isj.sql;
```

平坦テーブルから移行する場合は、代わりに次を一度実行します。移行元は
`tbl_isj_address_legacy` として保持され、既存行を重複登録しません。

```sql
SOURCE C:/git/gsi-area/springboot-area/database/07_normalize_tbl_isj.sql;
```

気象データの保存・履歴表示を使う場合:

```sql
SOURCE C:/git/gsi-area/scripts/sql-generator/database/03_create_tbl_jma_weather_download.sql;
```

アプリ用ユーザー `pref_app` の作成例と権限設定です。既存ユーザーには `CREATE USER` を再実行せず、必要な権限だけを付与してください。N03境界テーブルがない場合は、N03の取込手順を実行してからその権限を付与します。

```sql
CREATE USER 'pref_app'@'localhost' IDENTIFIED BY '自分で設定するパスワード';
GRANT SELECT ON prefdb.tbl_area TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_area_snapshot TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_area_survey TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_local_government TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_prefecture TO 'pref_app'@'localhost';
GRANT SELECT ON prefdb.tbl_n03_admin_boundary_20260101 TO 'pref_app'@'localhost';
GRANT SELECT, INSERT ON prefdb.tbl_isj_prefecture TO 'pref_app'@'localhost';
GRANT SELECT, INSERT ON prefdb.tbl_isj_municipality TO 'pref_app'@'localhost';
GRANT SELECT, INSERT ON prefdb.tbl_isj_address TO 'pref_app'@'localhost';
GRANT SELECT, INSERT ON prefdb.tbl_isj_location TO 'pref_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON prefdb.tbl_isj_download TO 'pref_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON prefdb.tbl_jma_weather_download TO 'pref_app'@'localhost';
```

面積・位置参照データのDB接続は `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` で設定します。
気象データの保存先は `WEATHER_DB_URL`、`WEATHER_DB_USERNAME`、`WEATHER_DB_PASSWORD` で設定します。
気象データのMySQL保存を使わない場合、`WEATHER_DB_*` は不要です。

## 面積SQL生成

`/area-sql` は国土地理院が公開する面積CSVから指定日のMySQL登録用SQLを生成し、ダウンロードします。
PDFを画像認識するのではなく、公開CSVの対象日列を使用します。対応する調査日は令和元年5月1日以降です。
対象日のCSVがない場合は生成できません。郡・振興局の集計行や全国合計を除外し、
公式備考と出典情報をSQLに記録します。初期調査日は2026年7月1日、登録者名は `master` です。
出力ファイル名は `insert_tbl_area_YYYYMMDD.sql` です。SQL生成だけを行い、DBへの登録は自動では行いません。

```sql
SOURCE C:/git/gsi-area/scripts/sql-generator/database/01_create_tbl_area.sql;
SOURCE C:/git/gsi-area/scripts/sql-generator/output/insert_tbl_area_20260701.sql;
```

`tbl_area` が旧スキーマの場合は、作成SQLの代わりに次の移行SQLを一度実行します。

```sql
SOURCE C:/git/gsi-area/scripts/sql-generator/database/migrate_area_history.sql;
```

生成SQLは通常の `INSERT` 文です。重複登録を避けるため一度だけ適用してください。
ファイルを `mysql` にリダイレクトする場合はUTF-8を指定します。

```powershell
mysql --default-character-set=utf8mb4 -u root -p prefdb < C:\git\gsi-area\scripts\sql-generator\output\insert_tbl_area_20260701.sql
```

生成SQLを統合アプリのシードファイルへ反映する場合:

```powershell
Copy-Item -LiteralPath 'C:\git\gsi-area\scripts\sql-generator\output\insert_tbl_area_20260701.sql' `
  -Destination 'C:\git\gsi-area\springboot-area\database\02_seed_area_20260701.sql' -Force
```

## 位置参照情報

`/isj` では国土交通省の位置参照情報をURLからダウンロードするか、取得済みZIPをアップロードして登録できます。
ダウンロード履歴、登録件数、元ファイル、エラー内容を表示し、住所・市区町村名・標準地域コードで検索できます。
検索結果は最大500件、ダウンロード履歴は直近100件を表示します。
一覧の列見出しで昇順・降順に並べ替えでき、画面には日本時間の時計を表示します。
整備年度とデータレベルを選択し、必須項目を入力すると登録できます。
公式サイトの全整備年度から選択条件に合うZIP直リンクを生成でき、URLを1行ずつ貼り付けて最大20件をまとめて取得できます。
ダウンロード先は `data/isj` 配下の相対フォルダーで指定し、保存ファイル名には整備年度を付けます。
取得中は進捗率と処理状況を表示します。ZIPの上限は1ファイルあたり200MBです。

正規化テーブルは `tbl_isj_prefecture`、`tbl_isj_municipality`、`tbl_isj_address`、
`tbl_isj_location`、`tbl_isj_download` で構成されます。
市区町村コードを照合して移行し、元の住所テーブルは退避します。

取得元: <https://nlftp.mlit.go.jp/cgi-bin/isj/dls/_choose_method.cgi>

## 気象データ取得

気象データ登録機能と一覧表示

`/weather/national` で気象庁の地域・観測所を選んで日別データを取得します。
東京を初期選択し、同じ画面から全国の観測所へ切り替えられます。
旧URLの`/weather`は統合画面へ転送します。
40年を超える期間は複数回に分けて取得し、個別CSVをZIPにまとめます。
分割CSVは品質・均質性情報を保つため結合せず、取得リクエストの間に1秒待機します。
ダウンロードは画面から送信した場合だけ実行します。

MySQLに保存したファイルは `/weather/downloads` から詳細確認・再ダウンロードできます。
`/weather/operations` ではDB接続状態、登録件数、最終登録日時を確認し、
観測所名・コードや対象期間で絞り込めます。同じ観測所・期間・気象項目の登録は上書きされます。
`/operations/logs` では位置参照情報と気象データの直近100件ずつを日時順に確認し、システムと状態で絞り込めます。
気象データの履歴はDBに登録されたファイルのみで、取得失敗の履歴は保存されません。
DB保存を使わない場合もCSVのダウンロードと面積SQL生成は利用できます。

## データ出典

- 国土地理院「令和8年全国都道府県市区町村別面積調（令和8年7月1日時点）」  
  <https://www.gsi.go.jp/KOKUJYOHO/MENCHO/backnumber/GSI-menseki20260701.pdf>
- 国土地理院「過去の面積調・CSV形式」  
  <https://www.gsi.go.jp/KOKUJYOHO/OLD-MENCHO-title.htm>
- 国土交通省「位置参照情報ダウンロードサービス」  
  <https://nlftp.mlit.go.jp/cgi-bin/isj/dls/_choose_method.cgi>

## MySQLの導入

AnsibleのコントロールノードにはLinuxまたはWSLを使います。Windows対象にはWinRM over HTTPS、
Linux対象にはSSHで接続します。SQL適用時はMySQLをlocalhostのみにバインドし、リモート接続は設定しません。

WSL/Linux上でAnsibleとWindows接続用依存関係をインストールし、サンプル設定をコピーします。

```bash
cd /mnt/c/git/gsi-area/scripts/ansible
python3 -m venv .venv
source .venv/bin/activate
python3 -m pip install ansible-core 'pywinrm[ntlm]'
ansible-galaxy collection install -r requirements.yml
cp inventory/hosts.ini.example inventory/hosts.ini
cp inventory/group_vars/mysql_windows.yml.example inventory/group_vars/mysql_windows.yml
```

`inventory/hosts.ini` のIPアドレスとユーザー名を環境に合わせて変更します。
WindowsのAnsibleユーザーには管理者権限、Linuxユーザーにはsudo権限が必要です。
Windows接続ではWinRM over HTTPSと信頼できる証明書を用意します。
接続パスワードはファイルへ保存せず環境変数で渡します。

```bash
read -rsp 'Windows password: ' ANSIBLE_WINDOWS_PASSWORD
export ANSIBLE_WINDOWS_PASSWORD
echo
```

MySQLのrootパスワードはPlaybook実行時に非表示で入力します。
初回用に32文字以上の16進数パスワードを用意し、以後の実行でも同じ値を使います。
例: `openssl rand -hex 32`
PlaybookはWindowsのACL制限付きオプションファイル、またはLinuxの `/root/.my.cnf`（権限 `0600`）にroot認証情報を保存します。

Playbookの既定値は `scripts/sql-generator` にあるスキーマと面積SQLです。

```bash
ansible-playbook playbooks/install-mysql-linux.yml
ansible-playbook playbooks/install-mysql-windows.yml
```

適用する生成SQLを指定する場合:

```bash
ansible-playbook playbooks/install-mysql-linux.yml \
  -e sql_file=/mnt/c/git/gsi-area/scripts/sql-generator/output/insert_tbl_area_20260701.sql
```

MySQLを再インストールせず、SQLを再適用しない場合は `-e apply_area_sql=false` を指定します。
同じ調査日の面積INSERTを繰り返すと主キー重複になるため、同じSQLを重複して適用しないでください。

Playbookは新規導入向けです。既存MySQLのroot認証情報は自動検出・変更しません。
適用する面積SQLは `tbl_prefecture` を参照するため、都道府県マスターは事前に用意してください。
LinuxはDebian/UbuntuおよびRHEL/Fedora系、WindowsはChocolateyのMySQLパッケージが対象です。
SQLファイルは対象ホストへ一時コピーされ、処理後に削除されます。

## 行政区域GMLのMySQL登録

Java 21とMySQL 8.4がインストール済みで、GML一式を `scripts/n03/data/n03/20260101/N03-20260101_GML` に展開した状態で実行します。ZIP原本も同じディレクトリに保管します。最初に各レイヤー25件を検証し、問題がなければ全件を登録します。

```powershell
& 'C:\git\gsi-area\scripts\n03\gml\import-n03-gml.ps1' -TestOnly
& 'C:\git\gsi-area\scripts\n03\gml\import-n03-gml.ps1' -ReplaceExisting
```

スクリプトはJavaのストリームXML解析とXPathで属性を読み、GMLの曲線・面参照からMySQL用の空間データを生成します。パスワードはプロンプトで非表示入力します。MySQLが無効と判定する形状は自動修復せず、件数を警告・報告します。

既存テーブルがある場合は `-ReplaceExisting` が必要です。旧テーブルは `*_shp_backup` 名へ退避し、検証が済むまで削除しません。
従来のSHP方式はJava版 [N03ShapefileImporter.java](scripts/n03/shp/N03ShapefileImporter.java) に移行します。

```powershell
Set-Location C:\git\gsi-area
$env:MYSQL_PWD = Read-Host "MySQL root password"
java -encoding UTF-8 scripts/n03/shp/N03ShapefileImporter.java --test-only
java -encoding UTF-8 scripts/n03/shp/N03ShapefileImporter.java
```

Java APIのJavadoc:
[N03GmlExporter.html](scripts/n03/gml/docs/javadoc/jp/gsi/area/n03/N03GmlExporter.html)

Javadocを再生成する場合:

```powershell
$javadoc = Join-Path `
  'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin' `
  'javadoc.exe'
$sourceRoot = Join-Path `
  'C:\git\gsi-area\scripts\n03\gml' `
  'src\main\java\jp\gsi\area\n03'
$javaSource = Join-Path $sourceRoot 'N03GmlExporter.java'
& $javadoc -Xdoclint:all -encoding UTF-8 -charset UTF-8 `
  -docencoding UTF-8 `
  -d 'C:\git\gsi-area\scripts\n03\gml\docs\javadoc' `
  $javaSource
```

## GitHubへの接続とpush

初回だけGitが導入されていることを確認します。

```powershell
git --version
```

未導入の場合はインストールします。

```powershell
winget install --id Git.Git -e
```

インストール後はPowerShellを開き直してください。

### GitHubでリポジトリを作成

GitHubの画面で次の手順を実行します。

1. GitHubへログインします。
2. 右上の「+」から「New repository」を選択します。
3. Repository nameにリポジトリ名を入力します。例: `gsi-area`
4. PublicまたはPrivateを選択します。
5. README、`.gitignore`、ライセンスは追加せずに「Create repository」を選択します。

リポジトリ名はローカルフォルダー名と同じでも異なっても構いません。

GitHubでリポジトリを作成した後、リポジトリのHTTPS URLをコピーします。

```text
https://github.com/ユーザー名/gsi-area.git
```

### ローカルリポジトリを初期化して接続

プロジェクトフォルダーへ移動し、ローカルリポジトリを初期化します。

```powershell
Set-Location C:\git\gsi-area
git init
git branch -M main
```

GitHubリポジトリを`origin`として登録します。

```powershell
git remote add origin https://github.com/ユーザー名/gsi-area.git
git remote -v
```

すでに`origin`が登録されている場合はURLを変更します。

```powershell
git remote set-url origin https://github.com/ユーザー名/gsi-area.git
git remote get-url origin
```

### コミットしてpush

Gitのユーザー情報を設定します。初回だけで構いません。

```powershell
git config --global user.name "あなたの名前"
git config --global user.email "GitHubに登録したメールアドレス"
```

秘密情報や不要ファイルをpushしないよう確認します。

```powershell
git status
git add .
git diff --cached --stat
git diff --cached
```

実パスワード、アクセストークン、秘密鍵、ローカルデータが含まれていないことを確認してコミットします。

```powershell
git commit -m "初回コミット"
git push -u origin main
```

ブラウザ認証が開いた場合はGitHubへログインします。認証方式にトークンが必要な場合は、
GitHubのログインパスワードではなくPersonal Access Tokenを使用し、コマンド履歴やソースへ
トークンを残さないでください。

### GitHub CLIを使用する方法

GitHub CLIでもリポジトリ作成、リモート登録、pushをまとめて実行できます。

```powershell
winget install --id GitHub.cli
gh auth login
Set-Location C:\git\gsi-area
gh repo create gsi-area --private --source . --remote origin --push
```

Publicリポジトリの場合は`--private`を外して実行します。

```powershell
gh repo create gsi-area --public --source . --remote origin --push
```

パスワード、アクセストークン、秘密鍵はコミットしないでください。
実行時の接続情報は環境変数、`.env`、Ansible Vaultなどで管理します。
ローカル専用ファイルはルートの`.gitignore`で除外します。

## 開発テスト

統合Webアプリのテストは次のコマンドで実行します。

```powershell
Set-Location C:\git\gsi-area\springboot-area
mvn test
```
