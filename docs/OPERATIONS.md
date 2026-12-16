# 運用・開発ガイド

## 1. 適用範囲

本ドキュメントは、Job Application Managerの
ローカル開発環境およびテスト環境の運用手順をまとめたものです。

現在のシステムは、インターネットへの公開を前提とした
本番運用環境ではありません。

以下のコマンドは、特に記載がない限り、
プロジェクトのルートディレクトリで実行してください。

## 2. データベース環境

| 用途 | ホストポート | DB名 | Composeプロジェクト |
| --- | --- | --- | --- |
| 旧バージョン | 3307 | jobmanager | job-application-manager |
| 開発環境 | 3308 | jobmanager | jobmanager-multi-user |
| 統合テスト | 3309 | jobmanager_security_test | jobmanager-security-test |
| 移行検証 | 3310 | jobmanager_migration_test | jobmanager-migration-rehearsal |

### 重要な注意事項

- 3307の旧データベースは移行完了まで保持します。
- 3308には実際の開発データが保存されています。
- 3309のみ、テストのために初期化できる環境です。
- 3307および3308で`docker compose down -v`を実行しないでください。
- Dockerボリュームの一括削除を実行しないでください。
- 環境の操作時はComposeファイルとプロジェクト名を明示してください。

## 3. 環境変数

| 変数名 | 内容 |
| --- | --- |
| MYSQL_ROOT_PASSWORD | MySQL管理者パスワード |
| MYSQL_PASSWORD | アプリケーション用DBパスワード |
| JOBMANAGER_BOOTSTRAP_EMAIL | 初期ユーザーのメールアドレス |
| JOBMANAGER_BOOTSTRAP_PASSWORD | 初期ユーザーのパスワード |
| JOBMANAGER_STORAGE_ROOT | 添付ファイルの保存先（任意） |
| SECURITY_TEST_ROOT_PASSWORD | テストDB管理者パスワード |
| SECURITY_TEST_DB_PASSWORD | テストDB接続パスワード |
| JOBMANAGER_OWNERSHIP_TEST | HTTP統合テストの有効化 |

開発用の環境変数は`.env`で管理します。

`.env.example`には実際の秘密情報を記載しないでください。

Docker ComposeとSpring Bootの双方で読み込めるように、
環境変数ファイルは単純な`KEY=VALUE`形式で管理します。

DBパスワードには十分な長さのランダムな英数字を推奨します。

既存のDBボリュームがある場合、
環境変数を変更しただけではDB内部のパスワードは変更されません。

初期ユーザーの環境変数も、
既に登録されているユーザーのパスワードを変更するものではありません。

## 4. 開発環境の起動と停止

### 4.1 MySQLの起動

```bash
docker compose -f compose.multi-user.yaml -p jobmanager-multi-user up -d
```

コンテナの状態確認：

```bash
docker compose -f compose.multi-user.yaml -p jobmanager-multi-user ps
```

### 4.2 アプリケーションの起動

```bash
./mvnw spring-boot:run
```

または明示的にdevプロファイルを指定します。

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

アクセス先：

http://127.0.0.1:8080

### 4.3 停止

アプリケーションはCtrl+Cで停止します。

DBコンテナも停止する場合：

```bash
docker compose -f compose.multi-user.yaml -p jobmanager-multi-user stop
```

データボリュームは保持されます。

### 4.4 ビルド

```bash
./mvnw clean package
```

生成されたJARファイルを起動する場合は、
プロジェクトのルートディレクトリで実行します。

```bash
java -jar target/job-application-manager-1.0.0.jar
```

ルートディレクトリで起動する理由は、
現在の設定が相対パスの`.env`を読み込むためです。

通常のpackage実行だけでは、
専用DBを必要とするHTTP統合テストの完了を保証しません。
リリース前には以下の統合テストを別途実行してください。

## 5. テスト

### 5.1 単体テスト

```bash
./mvnw '-Dtest=*Test' test
```

単体テストでは通常、実際の開発用MySQLを使用しません。

### 5.2 統合テスト用DBの準備

統合テストは既存データのない専用DBを使用します。

テストを再実行する場合も、
毎回3309のテスト環境を初期化してください。

アプリケーションを停止してから実行します。

```bash
SECURITY_TEST_ROOT_PASSWORD=cleanup-only SECURITY_TEST_DB_PASSWORD=cleanup-only \
docker compose -f compose.security-test.yaml -p jobmanager-security-test down -v

export SECURITY_TEST_ROOT_PASSWORD="$(openssl rand -hex 24)"
export SECURITY_TEST_DB_PASSWORD="$(openssl rand -hex 24)"

docker compose -f compose.security-test.yaml -p jobmanager-security-test up -d
```

削除対象は`jobmanager-security-test`の
テスト用ボリュームに限定されます。

3307または3308のComposeプロジェクトに
上記の削除操作を適用しないでください。

### 5.3 MySQLの準備完了確認

```bash
docker compose -f compose.security-test.yaml -p jobmanager-security-test exec -T mysql \
  sh -c 'export MYSQL_PWD="$MYSQL_PASSWORD"; exec mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" -e "SELECT DATABASE(), VERSION();"'
```

`jobmanager_security_test`と表示されることを確認します。

接続に失敗した場合は、MySQLの初期化状態を確認してから
テストを実行してください。

### 5.4 全Javaテスト

```bash
JOBMANAGER_OWNERSHIP_TEST=true ./mvnw '-Dtest=*Test,MultiUserIsolationIT' test
```

HTTP統合テストは、以下の内容を検証します。

- ログインとユーザー登録
- CSRF対策
- 他ユーザーの業務データへのアクセス制御
- 選考体験の匿名共有
- ノートおよびファイルの管理
- ファイル容量制限とトランザクション補償
- 画像プレビュー
- ユーザー設定とパスワード変更
- CSVおよびZIPエクスポート

統合テスト用の添付ファイルは、
通常の開発用ストレージとは別の一時ディレクトリに保存されます。

### 5.5 Python維持管理ツールのテスト

```bash
python3 -m unittest discover -s scripts -p 'test_attachment_storage.py' -v
```

PythonのテストはMySQLを必要としません。

## 6. Flywayマイグレーション

DBスキーマの変更はFlywayで管理します。

| バージョン | 内容 |
| --- | --- |
| V1 | 基本業務テーブル |
| V2 | 選考ステップと予定・タスクの関連付け |
| V3 | 履歴互換性のためのマイグレーション |
| V4 | ユーザーテーブル |
| V5 | データ所有権 |
| V6 | 選考体験と質問・回答 |
| V7 | 選考体験の匿名共有 |

Hibernateは`ddl-auto=validate`を使用し、
テーブルの自動更新を行いません。

適用済みのマイグレーションファイルは変更しないでください。

新しいマイグレーションを作成する前には、
アプリケーションを停止し、必要なバックアップを取得します。

旧バージョンのV2データベースを
現行のアプリケーションに直接接続しないでください。

V5では既存データをユーザーに割り当てるための
前提条件が設定されています。

旧DBの移行は独立したコピーを用いて検証し、
正式な移行手順を確定した後に実施します。

## 7. 添付ファイルの保存

デフォルトの保存ディレクトリ：

```text
~/jobmanager-storage/attachments/
```

保存先は`JOBMANAGER_STORAGE_ROOT`で変更できます。

本体ファイルはランダムなUUID形式のキーで保存します。

元のファイル名、保存キー、ファイル形式、
サイズ、関連する応募やノートなどはMySQLで管理します。

ファイル本体の保存先をWeb公開ディレクトリに設定しないでください。

## 8. ストレージ整合性チェック

DBと実ファイルの不整合が疑われる場合、
またはバックアップ・復元時に使用します。

すべてのアプリケーションインスタンスを停止してから実行します。

```bash
python3 scripts/check_attachment_storage.py \
  --storage-root "$HOME/jobmanager-storage/attachments" \
  --offline
```

保存先を変更している場合は、
実際に使用しているディレクトリを指定してください。

このツールは3308の開発用DBを対象とします。

確認項目：

- DBに存在するが実ファイルが存在しない記録
- DBに対応する記録が存在しない孤立ファイル
- 記録されたファイルサイズと実サイズの相違
- 不正なオブジェクトキー
- 不整合なノートの関連付け
- 想定外のディレクトリエントリ

終了コード：

| コード | 意味 |
| --- | --- |
| 0 | 不整合なし |
| 1 | 不整合あり |
| 2 | 検査実行エラー |

このツールは読み取り専用であり、
ファイルやDBレコードを自動削除しません。

`--offline`は実行者による確認フラグであり、
稼働中のアプリケーションを自動検出するものではありません。

## 9. バックアップ

### 9.1 方針

完全なバックアップには、以下の両方が必要です。

1. MySQLの全業務テーブルとFlyway履歴
2. 添付ファイルの実体

CSV・ZIPエクスポートは完全なバックアップではありません。

DBと添付ファイルを同じ時点でバックアップするため、
すべてのアプリケーションとデータ更新処理を停止します。

DBコンテナは稼働した状態で実行します。

### 9.2 開発環境のバックアップ

以下は3308の開発環境専用です。

保存先を変更している場合は、
`STORAGE_ROOT`を実際の保存ディレクトリに変更してください。

```bash
(
  set -eu
  umask 077

  STORAGE_ROOT="$HOME/jobmanager-storage/attachments"

  python3 scripts/check_attachment_storage.py \
    --storage-root "$STORAGE_ROOT" \
    --offline

  mkdir -p "$HOME/Desktop/jobmanager-backups"

  BACKUP_DIR="$(mktemp -d "$HOME/Desktop/jobmanager-backups/jobmanager_$(date +%Y%m%d_%H%M%S)_XXXXXX")"

  docker compose -f compose.multi-user.yaml -p jobmanager-multi-user exec -T mysql \
    sh -c 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; exec mysqldump -u root --single-transaction --quick --no-tablespaces --set-gtid-purged=OFF --hex-blob jobmanager' \
    > "$BACKUP_DIR/database.sql"

  test -s "$BACKUP_DIR/database.sql"

  if [ -d "$STORAGE_ROOT" ]; then
    tar -czf "$BACKUP_DIR/attachments.tar.gz" \
      -C "$STORAGE_ROOT" .
  else
    mkdir "$BACKUP_DIR/empty-storage"
    tar -czf "$BACKUP_DIR/attachments.tar.gz" \
      -C "$BACKUP_DIR/empty-storage" .
    rmdir "$BACKUP_DIR/empty-storage"
  fi

  tar -tzf "$BACKUP_DIR/attachments.tar.gz" > /dev/null

  (
    cd "$BACKUP_DIR"
    shasum -a 256 database.sql attachments.tar.gz > SHA256SUMS
    shasum -a 256 -c SHA256SUMS
  )

  printf '%s\n' "Backup completed: $BACKUP_DIR"
)
```

バックアップにはパスワードハッシュや
個人の就職活動情報が含まれます。

Gitリポジトリに追加したり、
公開ディレクトリに配置したりしないでください。

必要に応じて暗号化されたバックアップ媒体へ保存します。

### 9.3 バックアップの確認

バックアップディレクトリには以下のファイルが生成されます。

```text
database.sql
attachments.tar.gz
SHA256SUMS
```

バックアップディレクトリで実行します。

```bash
shasum -a 256 -c SHA256SUMS
```

チェックサムはファイルの変化を検出するためのものです。
復元可能性の保証には実際の復元テストが必要です。

## 10. 復元方針

復元作業は既存DBを直接上書きせず、
新しい隔離環境で実施します。

1. バックアップのチェックサムを確認する。
2. 独立したComposeプロジェクトとDBボリュームを準備する。
3. 空の復元用DBに`database.sql`を読み込む。
4. 新しい空の保存ディレクトリに添付ファイルを復元する。
5. 復元用DBと復元用ストレージを指定して起動する。
6. Flyway履歴、データ件数、ログイン、
   データ所有権、添付ファイルの動作を確認する。
7. 検証完了後に正式な切替方法を決定する。

バックアップSQLには既存テーブルを置き換える命令が
含まれる可能性があるため、
稼働中のDBに直接読み込まないでください。

3307、3308のデータは、
検証中に削除・上書きしないでください。

## 11. Git管理

開発中はfeatureブランチを使用します。

コミット前の確認：

```bash
git status --short
git add .
git diff --cached --check
git diff --cached --stat
```

以下をコミットに含めないでください。

- `.env`などの秘密情報
- 実際の履歴書や応募関連ファイル
- DBバックアップ
- 個人データのCSV・ZIPエクスポート
- IDEのローカル設定
- ビルド生成物

mainブランチへの統合は、
回帰テストおよび移行検証が完了した後に実施します。

## 12. 現時点の制約

- Webアプリケーションはlocalhostでの利用を想定する。
- 添付ファイルの保存はローカルファイルシステムを使用する。
- ストレージ検査は自動削除や完全な内容検証を行わない。
- WebPファイルは保存・ダウンロードできるが、
  画像プレビューには対応していない。
- CSV・ZIPエクスポートは未圧縮合計32MiBまでとする。
- CSVインポート機能は未実装である。
- メールアドレス変更、パスワード再発行、
  アカウント削除機能は未実装である。
- インターネット公開用の追加セキュリティ対策は別途必要である。
- AI機能は基礎バージョンの検証完了後に追加する。

## 13. 旧バージョンからの移行検証

### 13.1 検証環境

| 項目 | 設定 |
| --- | --- |
| MySQLポート | 3310 |
| DB名 | jobmanager_migration_test |
| Composeプロジェクト | jobmanager-migration-rehearsal |
| Spring Profile | migration |
| Webポート | 8081 |

### 13.2 移行手順

1. 旧V2データベースのバックアップを取得する。
2. 独立した移行検証用DBにバックアップを復元する。
3. FlywayでV4までマイグレーションする。
4. BCryptで保護された移行用ユーザーを作成する。
5. FlywayでV5からV7までマイグレーションする。
6. 既存データの件数、フィールド値、関連情報を比較する。
7. データ所有権とFlyway履歴を検証する。
8. migrationプロファイルで起動し、画面上で確認する。

### 13.3 検証用ファイル

- compose.migration.yaml
- application-migration.properties
- LegacyMigrationIT.java

移行検証用DBを準備し、必要な環境変数を設定した上で、
以下のコマンドを実行する。

```bash
JOBMANAGER_LEGACY_MIGRATION_TEST=true ./mvnw -Dtest=LegacyMigrationIT test
```

移行完了後のアプリケーション起動：

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=migration
```

アクセス先：

http://127.0.0.1:8081

### 13.4 検証結果

2026年12月16日、旧V2データベースのコピーを使用して、
V7への移行検証を実施した。

以下の項目を確認した。

- Flywayマイグレーションの正常終了
- 既存7業務テーブルのデータ保持
- 企業情報と応募情報のユーザー所有権の設定
- 移行後のログインおよび主要画面の動作
- 新規ユーザーと移行ユーザー間のデータ分離

旧データベースおよび通常の開発用データベースは、
移行検証の対象として直接更新していない。

なお、本検証は旧データベースの移行可能性を確認するものであり、
本番環境への移行や異なるDB間のデータ統合を行うものではない。
