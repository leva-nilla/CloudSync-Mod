# Cloud World Sync (CloudSync)

クラウドストレージ（Google Drive、OneDrive、Dropboxなど）を経由して、Minecraftのローカルワールドデータを自動で同期・バックアップ・排他制御（ロック）するForge 1.20.1用MODです。
サーバーを立てずに、友人と非同期で同じワールドを遊びたい（交代プレイをしたい）時に便利です。

## ✨ 主な機能

* **自動ダウンロード**: マイクラ起動時に、クラウド上の最新Zipファイルからワールドを自動で復元します。
* **自動アップロード**: ワールドを閉じた瞬間に、自動でZip圧縮してクラウドへ保存します。
* **排他制御（ロック機能）**: 誰かがワールドをプレイ中の場合、クラウド上に `playing.lock` が生成されます。
* **警告システム**: 他の人がプレイ中の場合、タイトル画面の左上やワールド入室時のチャット欄に警告が表示され、データの競合による破損を防ぎます。

## 📥 動作環境

* Minecraft 1.20.1
* Minecraft Forge 47.4.x 以上
* **必須環境**: PCのローカルフォルダと同期するクラウドストレージアプリ（Google Drive パソコン版など）がインストールされていること。

## ⚙️ 導入・設定方法

1. このMOD (`cloudsync-1.0.0.jar`) を `mods` フォルダに入れてマイクラを一度起動します。
2. 起動後、マイクラを閉じて `.minecraft/config/cloudsync-common.toml` をテキストエディタで開きます。
3. 以下の項目を自分のPC環境に合わせて書き換えます。

```toml
[General_Settings]
    # クラウドストレージの同期フォルダの絶対パス
    # ※区切り文字は「/」または「\\」を使用してください。
    cloudPath = "C:/Users/あなたの名前/Google Drive/Minecraft_Sync"

    # 同期するワールドのフォルダ名（savesフォルダ内の名前）
    worldName = "SharedWorld"

 ---
# Cloud World Sync (CloudSync) - English

A Minecraft Forge 1.20.1 mod designed to automatically synchronize, back up, and lock your world data via cloud storage (Google Drive, OneDrive, Dropbox, etc.). 
Perfect for friends who want to share and play the same world asynchronously (taking turns) without hosting a dedicated server.

## ✨ Features

* **Auto-Download**: Automatically restores the latest world data from a cloud-hosted ZIP file when you launch Minecraft.
* **Auto-Upload**: Compresses and uploads your world to the cloud the moment you close it.
* **Mutual Exclusion (Locking)**: Generates a `playing.lock` file while someone is playing to prevent data conflicts.
* **Alert System**: Displays a warning on the title screen and in-game chat if another player is currently using the world, protecting your data from being overwritten.

## 📥 Requirements

* Minecraft 1.20.1
* Forge 47.4.x or higher
* **Essential**: A cloud storage desktop app (e.g., Google Drive for Desktop) installed and synced to a local folder on your PC.

## ⚙️ Setup & Configuration

1. Place the mod (`cloudsync-1.0.0.jar`) into your `mods` folder and launch Minecraft once.
2. Close the game and open `.minecraft/config/cloudsync-common.toml` with a text editor.
3. Update the following fields to match your environment:

```toml
[General_Settings]
    # The absolute path to your cloud storage sync folder.
    # Use "/" or "\\" as delimiters.
    cloudPath = "C:/Users/YourName/Google Drive/Minecraft_Sync"
    
    # The folder name of the world to sync (must match the folder name in /saves).
    worldName = "SharedWorld"