# Job Application Manager
**Version 1.0.0**

日本での就職活動を一元管理するWebアプリケーションです。

企業情報、応募状況、選考スケジュール、タスク、面接体験、
ノート、応募関連ファイルをまとめて管理できます。

## 1. 開発背景

就職活動では、複数の企業への応募、面接日程、提出書類、
選考結果など、多くの情報を同時に管理する必要があります。

本システムは、これらの情報を一元管理することで、
就職活動の進捗を把握しやすくし、
予定や提出期限の見落としを防ぐことを目的としています。

大学院のマスタープロジェクトとして開発しています。

## 2. 主な機能

| 機能 | 内容 |
| --- | --- |
| ダッシュボード | 応募状況、今後の予定、タスクの確認 |
| 応募管理 | 企業情報、応募情報、選考ステップの管理 |
| カレンダー | 面接、説明会、試験などの予定管理 |
| タスク | 提出期限、準備事項、完了状況の管理 |
| 選考体験 | 面接内容、質問、回答、振り返りの記録 |
| 匿名共有 | 選考体験の一部を選択して匿名で共有 |
| ノート | 企業研究、志望動機、面接対策などの記録 |
| ファイル | 応募関連資料の保存、ダウンロード、画像プレビュー |
| ユーザー設定 | 表示名、パスワード、保存容量の管理 |
| データ出力 | 応募一覧CSV、個人データのZIPエクスポート |

複数ユーザーに対応し、各ユーザーの就職活動データは
原則として他のユーザーから閲覧できないようにしています。

匿名共有は、ユーザーが明示的に選択した内容のみを対象とします。

## 3. 使用技術

| 分類 | 技術 |
| --- | --- |
| プログラミング言語 | Java 25 |
| Webフレームワーク | Spring Boot 4.1.2 |
| Web MVC | Spring MVC |
| テンプレートエンジン | Thymeleaf |
| フロントエンド | HTML、CSS、JavaScript |
| 認証・認可 | Spring Security |
| データアクセス | Spring Data JPA、Hibernate、JdbcTemplate |
| データベース | MySQL 8.4 |
| DBマイグレーション | Flyway |
| ビルドツール | Maven Wrapper |
| 実行環境 | Docker Compose、ローカルJVM |
| テスト | JUnit、Mockito、HTTP統合テスト |

ファイルストレージの整合性確認ツールには
Python 3の標準ライブラリを使用しています。

## 4. システム構成

```mermaid
flowchart TD
    Browser[Web Browser]
    Security[Spring Security]
    Controller[Spring MVC Controller]
    Service[Service Layer]
    Repository[Repository / JdbcTemplate]
    Database[(MySQL)]
    Storage[Local File Storage]

    Browser --> Security
    Security --> Controller
    Controller --> Service
    Service --> Repository
    Repository --> Database
    Service --> Storage
    Controller -->|Thymeleaf / HTML| Browser
```

サーバーサイドレンダリングを採用し、
Spring MVCとThymeleafでWebページを生成します。

データベースには業務データとファイルのメタデータを保存し、
ファイル本体はWeb公開ディレクトリとは別の場所に保存します。

## 5. ディレクトリ構成

```text
job-application-manager/
├── docs/
│   └── OPERATIONS.md
├── scripts/
│   ├── check_attachment_storage.py
│   └── test_attachment_storage.py
├── src/
│   ├── main/
│   │   ├── java/com/togeki/jobmanager/
│   │   └── resources/
│   │       ├── db/migration/
│   │       ├── static/
│   │       ├── templates/
│   │       ├── application.properties
│   │       ├── application-migration.properties
│   │       └── application-dev.properties
│   └── test/
├── .env.example
├── compose.yaml
├── compose.migration.yaml
├── compose.multi-user.yaml
├── compose.security-test.yaml
├── mvnw
├── mvnw.cmd
└── pom.xml
```

## 6. 起動方法

### 6.1 必要な環境

- JDK 25
- DockerおよびDocker Compose v2
- Git
- Python 3（ストレージ確認ツールを使用する場合）

Maven Wrapperを使用するため、
Mavenを別途インストールする必要はありません。

### 6.2 環境変数の設定

プロジェクトのルートディレクトリで実行します。

```bash
cp -n .env.example .env
chmod 600 .env
```

`.env`を編集し、MySQLのパスワードと
初期ユーザーの情報を設定してください。

既存の`.env`がある場合は上書きしないでください。

初期ユーザーのパスワードには12文字以上、
UTF-8で72バイト以内の値を設定してください。

実際のパスワードをGitにコミットしないでください。

### 6.3 MySQLの起動

```bash
docker compose -f compose.multi-user.yaml -p jobmanager-multi-user up -d
```

MySQLの初期化が完了してからWebアプリケーションを起動します。

### 6.4 Webアプリケーションの起動

```bash
./mvnw spring-boot:run
```

ブラウザで以下のURLを開いてください。

http://127.0.0.1:8080

デフォルトでは`dev`プロファイルが使用され、
ポート3308の開発用MySQLに接続します。

初回起動時にFlywayがデータベースを初期化します。

ユーザーが存在しない場合に限り、
環境変数に設定された初期ユーザーが作成されます。

既存の旧バージョンのデータベースを直接接続しないでください。

## 7. データベース環境

| 用途 | ポート | Composeプロジェクト |
| --- | --- | --- |
| 旧バージョン | 3307 | job-application-manager |
| 開発環境 | 3308 | jobmanager-multi-user |
| 統合テスト | 3309 | jobmanager-security-test |
| 移行検証 | 3310 | jobmanager_migration_test |

各環境は独立したDockerボリュームを使用します。

3307および3308のデータベースに対して、
ボリュームの削除を伴う操作を実行しないでください。

詳細は[運用ガイド](docs/OPERATIONS.md)を参照してください。

## 8. セキュリティ

現在実装している主な対策は以下のとおりです。

- BCryptによるパスワードのハッシュ化
- Spring Securityによる認証と認可
- CSRF対策
- ユーザー単位のデータアクセス制御
- パスワード変更後の旧セッションの無効化
- 添付ファイルへのアクセス制御
- ファイル形式、サイズ、保存容量の制限
- ランダムな保存オブジェクト名の使用
- PNG、JPEG画像の再エンコードによるプレビュー
- CSVのエスケープと数式インジェクション対策

添付ファイルは1ファイル10MiBまで、
1ユーザー合計500MiBまで保存できます。

本システムは現在、ローカル環境での利用を想定しています。

インターネットへの公開には、HTTPS、アクセス制限、
レート制限、コンテンツ管理、バックアップ管理、
追加のセキュリティ検証などが必要です。

## 9. テスト

単体テスト：

```bash
./mvnw '-Dtest=*Test' test
```

統合テストには、独立したテスト用MySQLが必要です。

テスト環境の準備方法および実行方法は
[運用ガイド](docs/OPERATIONS.md)を参照してください。

## 10. データエクスポート

応募管理ページでは、検索・絞り込み結果をCSVとして出力できます。

ユーザー設定ページでは、自分の業務データを
9種類のCSVファイルに分けてZIP形式でダウンロードできます。

CSVはUTF-8 BOM付きで出力します。

ファイル本体、パスワード、内部ストレージキー、
他のユーザーのデータは含まれません。

CSVエクスポートは完全なシステムバックアップではありません。

## 11. 今後の開発予定

- 基礎機能の最終検証とバージョン整理
- LangChain4jを利用したAI連携
- 求人情報や採用関連メールの整理支援
- 面接対策や就職活動の準備支援

AI関連機能は現在の基礎バージョンには含まれていません。

## 12. 開発者

TAO GEQI

京都情報大学院大学
