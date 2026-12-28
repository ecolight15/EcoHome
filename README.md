# EcoHome

EcoHomeは、EcoFrameworkを使用するBukkit/Spigot/Paper向けのホーム管理プラグインです。プレイヤーUUIDごとに複数のホームをDBへ保存し、権限に応じた登録数制限を設定できます。

## 概要

- **バージョン**: 1.0.0
- **対応Minecraft**: 1.20.4
- **作者**: ecolight
- **依存プラグイン**: EcoFramework 0.29 (必須)

## 主な機能

###  ホーム管理
- ホーム名の有無にかかわらず、プレイヤーUUIDごとにホームを保存
- ワールド、X/Y/Z座標、Yaw、Pitchを保存し、テレポート時に復元
- テレポート成功時、移動元にパーティクルと音、移動先に音を再生
- プレイヤーまたはコンソールからホーム位置の情報を表示

###  プレイヤー管理
- オンライン・オフラインプレイヤーの名前指定に対応
- 管理者が自分の現在位置を指定プレイヤーのホームとして保存

###  データ・上限管理
- SQLiteまたはMySQLでホームを永続化
- サーバー全体およびワールド単位のホーム数上限を設定
- 権限によりプレイヤーごとの上限を変更
- EcoFrameworkのDatabaseFrameを使用したDB初期化・バージョン管理

## インストール

1. **前提条件**:
   - Java 17以上
   - Spigot/Paper 1.20.4
   - EcoFramework 0.29 (必須)
   - EcoMQTTServerLog 0.7 (オフラインプレイヤーの名前からUUIDを逆引きする場合に任意)
   - ビルドする場合はMaven 3.9以上

2. **ビルド**: プロジェクトのルートで `mvn clean package` を実行します。生成された `target/EcoHome-1.0.0.jar` をサーバーのプラグインフォルダへ配置してください。SQLite・MySQLのJDBCドライバー、SQLiteのネイティブライブラリ、Protobufは同梱されません。

3. **プラグイン配置**:
   `plugins`フォルダに`EcoFramework.jar`と`EcoHome-1.0.0.jar`を配置します。オフラインプレイヤーの名前検索履歴を共有する場合は、`EcoMQTTServerLog.jar`も配置します。

4. サーバーを起動し、生成された `plugins/EcoHome/config.yml` を必要に応じて編集して再起動します。

## 設定

設定ファイル: `plugins/EcoHome/config.yml`

```yaml
database:
  # sqlite または mysql
  type: sqlite
  # SQLiteファイル。相対パスはplugins/EcoHomeからの相対パス
  file: homes.db
  # MySQL使用時のみ。接続するDBは事前に作成してください
  name: ecohome
  server: localhost:3306
  user: minecraft
  pass: ''
limits:
  # プレイヤーごとのサーバー全体・ワールド単位の既定上限
  total: 1
  per-world: 1
```

### データベース設定

- `database.type`: `sqlite`または`mysql`。
- SQLite使用時は、サーバー実行環境から`org.sqlite.JDBC`をロードできる必要があります。サーバー側などでSQLite JDBCが提供されない場合は、使用するサーバーの方式に従ってドライバーを用意してください。ドライバーには実行環境に対応するネイティブライブラリが必要です。単にJDBCのJARを`plugins`フォルダに置くだけでは利用できません。
- SQLiteの`file`は相対パスまたは絶対パスです。相対パスは`plugins/EcoHome`を基準にします。Windowsで絶対パスを指定する場合は、プラグインフォルダと同じドライブを使用してください。
- MySQL使用時は`name`、`server`（ホスト名:ポート）、`user`、`pass`を設定し、EcoHome専用のデータベースを事前に作成してください。接続先と認証情報には適切なアクセス制限を設定してください。
- MySQL使用時は、サーバー実行環境からEcoFramework 0.29が指定する`com.mysql.jdbc.Driver`をロードできる必要があります。MySQL JDBCドライバーが提供されない場合は、使用するサーバーの方式に従って互換性のあるドライバーと必要な依存ライブラリを用意してください。単にJDBCのJARを`plugins`フォルダに置くだけでは利用できません。
- EcoFrameworkの設定・バージョン管理テーブルを利用するため、DBはEcoHome専用にしてください。
- 既存の`database.file`とホームデータはそのまま引き継ぎます。DB初期化に失敗すると、プラグインは無効になります。
- SQLiteファイルのバックアップはサーバー停止中に行い、同一DBを複数サーバーから同時に書き換えないでください。

## コマンド一覧

`[設定名]`を省略すると名前なしホームを指定します。ホーム名は日本語を含む32文字以内で、空白・制御文字・`§`は使用できません。大文字小文字は区別しません。

### プレイヤーコマンド

| コマンド | 説明 | 権限 |
|---|---|---|
| `/sethome [設定名]` | 自分の現在位置をホームに保存 | `ecohome.sethome` |
| `/home [設定名]` | 自分のホームへテレポート | `ecohome.home` |
| `/delhome [設定名]` | 自分のホーム設定を削除 | `ecohome.delhome` |
| `/infohome [設定名]` | 自分のホーム情報を表示 | `ecohome.infohome` |

`/infohome`は保存先のワールド・座標とともに、全ワールド合計および実行者が現在いるワールドのホーム件数、上限、残り設定可能数を表示します。上限は実行者の有効な上限権限（なければconfigの既定値）から計算します。

### 管理コマンド

| コマンド | 説明 | 権限 |
|---|---|---|
| `/setplhome <Player名> [設定名]` | 実行者の現在位置を対象プレイヤーのホームに保存 | `ecohome.setplhome` |
| `/plhome <Player名> [設定名]` | 実行者が対象プレイヤーのホームへテレポート | `ecohome.plhome` |
| `/delplhome <Player名> [設定名]` | 対象プレイヤーのホーム設定を削除 | `ecohome.delplhome` |
| `/infoplhome <Player名> [設定名]` | 対象プレイヤーのホーム情報を表示 | `ecohome.infoplhome` |

プレイヤー指定コマンドの第1引数ではオンラインプレイヤーを補完します。オンラインプレイヤー、EcoMQTTServerLogのUUID履歴、Bukkitのオフラインプレイヤー履歴の順で名前を検索します。EcoMQTTServerLogがない場合は、Bukkitが保持している過去の参加履歴から検索します。

`setplhome`はコンソール・コマンドブロックから実行できません。オンラインのコマンド実行者の位置と向きを保存先として使います。対象はオフラインでも指定できます。`plhome`、`delplhome`、`infoplhome`もオフライン対象に対応します。`delplhome`と`infoplhome`はコンソール・コマンドブロックから実行できます。ホームへのテレポートはプレイヤーのみ実行でき、保存先ワールドが読み込まれていない場合は移動しません。

## 権限システム

### 基本権限

- `ecohome.sethome`、`ecohome.home`、`ecohome.delhome`、`ecohome.infohome`: 既定で全員に許可
- `ecohome.setplhome`、`ecohome.plhome`、`ecohome.delplhome`、`ecohome.infoplhome`: 既定でOPに許可

### ホーム数上限権限

`limits.total`はプレイヤーごとの全ワールド合計、`limits.per-world`はプレイヤーごとの各ワールドの既定上限です。両方の上限を満たす必要があります。0は新規ホームを保存できない設定です。名前なしホームも1件として数えます。`setplhome`対象がオンラインの場合はそのプレイヤーの有効権限を使い、オフラインの場合はconfigの既定上限を使います。

権限プラグインで対象プレイヤーに次の権限を付与すると、設定ファイルの既定値を上書きできます。`N`は0〜2147483647の整数です。複数ある場合は有効な上限値の最大値を採用し、無効（false）の権限は無視します。候補としてplugin.ymlに宣言している数値は`1`、`2`、`3`、`5`、`10`、`20`で、いずれも既定では無効です。別の数値を使う場合も、権限プラグインでノードを直接入力すれば利用できますが、候補に表示するにはplugin.ymlへの追加が必要です。カスタムワールド用ノードも同様に直接入力できます。

- `ecohome.limit.total.N`: 全ワールド合計上限
- `ecohome.limit.world.N`: 各ワールド共通の上限
- `ecohome.limit.world.<ワールド名>.N`: 指定ワールドの上限（共通上限より優先）

例: `ecohome.limit.total.5`と`ecohome.limit.world.2`で合計5件、各ワールド2件までになります。さらに`ecohome.limit.world.world_nether.1`を付与すると、`world_nether`のみ1件までです。`setplhome`では、実行者ではなく対象プレイヤーの上限を適用します。既存ホームを同じワールド内で上書きする場合は、現在の上限を超過していても保存できます。別ワールドへ移す場合は移動先ワールドの上限を確認します。

## 依存関係

### 必須依存

- **EcoFramework 0.29**: コマンド、設定、データベースフレームワーク

### オプション依存

- **EcoMQTTServerLog 0.7**: オフラインプレイヤーの最後に記録された名前とUUIDの検索。`plugin.yml`では`softdepend`として宣言しているため、未導入でもEcoHomeは動作します。


## ライセンス

LGPL-3.0-onlyです。詳細は[LICENSE](LICENSE)を参照してください。本プロジェクトのLGPL本文と、LGPLが参照するGPL本文はJAR内に含まれます。

## サポート・貢献

バグ報告や機能要望は[GitHub Issues](https://github.com/ecolight15/EcoHome/issues)へお願いします。プルリクエストも歓迎します。

## 更新履歴

- **v1.0.0**: 初版。SQLite/MySQL保存、名前付きホーム、権限ベースのホーム数制限に対応。

---

**作者**: ecolight

**GitHub**: [ecolight15/EcoHome](https://github.com/ecolight15/EcoHome)
