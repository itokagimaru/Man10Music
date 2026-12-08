# Man10Music

## 初めに
- 本レポジトリはMinecraft,Man10サーバー向けのプラグインであるMan10Musicのレポジトリです
- ご利用いただくことでのトラブルは一切負いかねます

## コンセプト
- Minecraft従来の音楽コンテンツには音域の制限やレッドストーンの使用の強制,作成コストなどがあります
- 本プラグインを導入することで簡単にそして広音域での作曲,再生などの音楽コンテンツを追加可能です

## プラグイン概要
- 本プラグインはMinecraftに作曲,再生などの音楽コンテンツを追加,拡張することができるプラグインです
- 追加されるアイテムを使用することで、作曲や楽曲の再生、アイテムへの楽譜データの保存などが可能になります。
- サーバーとクライアント側でラグがあると楽曲の再生が不安定になるのはやさしい心で許してください
## 環境
- 開発言語: graalvm-jdk-21
- アプリケーション Minecraft 1.21.8
- サーバー paper 1.21.8
- DB \t mysql
- 依存プラグイン Man10FunctionalEquipment
- リソースパック [Man10MusicTex](https://github.com/itokagimaru/Man10MusicTex)

## 利用方法
- gradle shadowJarなどで、本プラグインのfat Jarを作成してください
- 導入したいサーバーの「plugins」フォルダに先ほど作成したfat Jarファイルを追加してください
- サーバーを起動後、「plugins」フォルダ内に作成された「Man10Music」フォルダ内のconfig.yml[設定項目の詳細はこちら](https://github.com/itokagimaru/Man10Music/edit/main/README.md#コンフィグconfigyml)に設定を書き込んでください
- 書き込み保存後サーバーを再起動もしくは、サーバー内で「/mmusic relode」とコマンドを実行してください
- サーバーへログイン後「/mmusic get <ItemName>」で任意のアイテムを取得できます

## コマンド

- `/mmusic get daw`  
  DAWアイテムを取得します。

- `/mmusic get playItem`  
  再生アイテムを取得します。

- `/mmusic help`  
  管理者用コマンド一覧を表示します。

- `/mmusicfurnitures`  
  家具連携用コマンドです。Man10系の家具プラグイン導入が必要です。
  - `workspace <player>`: ワークスペースGUIを開きます。
  - `radio play <player> <x> <y> <z>`: 指定座標のラジオ用アーマースタンドで再生GUIを開きます。
  - `radio remove <player> <x> <y> <z>`: 指定座標のラジオ用アーマースタンドを削除します。

  

## コンフィグ（`config.yml`）

### `mysql`
- `host`: MySQLホスト名
- `port`: MySQLポート
- `database`: データベース名
- `user`: 接続ユーザー名
- `password`: 接続パスワード

### `musicConfig.musics`
- `maxLength`: 楽曲データの最大長

### `musicConfig.volume`
- `default`: 通常再生の音量
- `autoPlay`: 自動再生の音量
- `radius`: 公開再生時の可聴範囲

### `items`
各アイテムの `material` と `cmd` を定義します。  
例: `keyBoard`, `walkMan`, `cassette`, `cassetteWorkspace`, `radio`

### `icons`
GUIアイコンの `material` と `cmd` を定義します。  
例: `triangle.*`, `sheetMusic.scale.*`, `sheetMusic.note.*`

## 制約
- 使用可能なトラックは最大4トラック
- 使用可能な音源はGameBoy風音源
- クライアントがリソースパックを導入していないと音が聞こえない,アイテムの見た目GUIの表示が崩れる

## 実装予定の機能
- ドラムトラックの追加
- 音源の追加
