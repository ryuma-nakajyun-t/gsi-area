# GSI Area - MySQL Ansible

WindowsまたはLinuxの新規ホストへMySQL Community Server 8.4 LTSをインストールし、同じリポジトリの `sql-generator` が生成したスキーマとSQLを適用するAnsibleプロジェクトです。

## 対応範囲

- Windows: Chocolatey経由でMySQL Community Server 8.4.13.1をインストールします。
- Linux: MySQL公式リポジトリを使い、Debian/UbuntuまたはRHEL/Fedora系へMySQL 8.4 LTSをインストールします。
- SQL適用時はMySQLをlocalhostのみにバインドします。リモートクライアントからの接続は設定しません。

AnsibleコントロールノードにはLinuxまたはWSLを使います。Windows対象にはWinRM over HTTPS、Linux対象にはSSHで接続します。

## ファイル構成

```text
ansible.cfg
requirements.yml
inventory/
  hosts.ini.example
  group_vars/
    mysql_windows.yml.example
playbooks/
  install-mysql-linux.yml
  install-mysql-windows.yml
```

## 準備

WSL/Linux上でAnsibleとWindows接続用依存関係をインストールします。

```bash
cd /mnt/c/git/gsi-area/ansible
python3 -m venv .venv
source .venv/bin/activate
python3 -m pip install ansible-core 'pywinrm[ntlm]'
ansible-galaxy collection install -r requirements.yml
cp inventory/hosts.ini.example inventory/hosts.ini
cp inventory/group_vars/mysql_windows.yml.example inventory/group_vars/mysql_windows.yml
```

`inventory/hosts.ini` のIPアドレスとユーザー名を環境に合わせて変更してください。WindowsのAnsibleユーザーには管理者権限が必要です。WinRM over HTTPSを構成し、信頼できる証明書を用意します。接続パスワードは環境変数で渡し、ファイルには保存しません。LinuxのAnsibleユーザーにはsudo権限が必要です。

```bash
read -rsp 'Windows password: ' ANSIBLE_WINDOWS_PASSWORD
export ANSIBLE_WINDOWS_PASSWORD
echo
```

MySQLのrootパスワードは各Playbookの実行時に非表示で入力します。初回インストール用に32文字以上の16進数パスワードを指定してください。たとえばコントロールノード上で `openssl rand -hex 32` を実行して生成し、以後の実行でも同じ値を使います。Playbookはroot認証情報をWindowsのACL制限付きオプションファイル、またはLinuxの `/root/.my.cnf`（権限 `0600`）に保存します。

## 実行

Playbookの既定値は、リポジトリ内の `../sql-generator` にある以下のファイルです。

- スキーマ: `database/01_create_tbl_area.sql`
- 面積データ: `output/insert_tbl_area_20260701.sql`

```bash
ansible-playbook playbooks/install-mysql-linux.yml
ansible-playbook playbooks/install-mysql-windows.yml
```

生成SQLのファイルを変更する場合は、コントロールノード上のパスを指定できます。

```bash
ansible-playbook playbooks/install-mysql-linux.yml \
  -e sql_file=/mnt/c/git/gsi-area/sql-generator/output/insert_tbl_area_20260701.sql
```

インストール後にPlaybookを再実行し、SQLを再適用しない場合は `-e apply_area_sql=false` を指定します。面積データのINSERTは同一調査日分を再実行すると主キー重複になるため、同じSQLを繰り返し適用しないでください。

## 事前条件と注意

- MySQLを新規導入するホスト向けです。既存MySQLのroot認証情報を自動検出・変更しません。
- `tbl_area` 作成SQLは `tbl_prefecture` を参照します。対象MySQLには、`prefdb.tbl_prefecture` と都道府県データを事前に用意してください。このプロジェクトにはその作成・データ投入SQLは含まれていません。
- LinuxはDebian/UbuntuとRHEL/Fedora系を対象とします。MySQL公式リポジトリがそのOSリリースをサポートしている必要があります。
- WindowsはChocolateyのMySQLパッケージを使います。パッケージは公式MySQL ZIPを取得してインストールします。
- SQLファイルは対象ホストに一時コピーし、処理後に削除します。
