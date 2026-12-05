# 📦 置き配ボックス 自動解錠システム (Delivery Box Auto-Unlocker)

ESP32 と Android アプリを Bluetooth Low Energy (BLE) で連携させ、スマホを持って近づくだけで置き配ボックスを自動解錠するシステムです。

## ✨ 特徴
* **完全ハンズフリー:** スマホをポケットに入れたままボックスに近づくだけで自動解錠します。
* **チャレンジ＆レスポンス認証:** 固定パスワードの垂れ流しではなく、秘密鍵（`SECRET_KEY`）を用いた認証によりセキュリティを確保しています。
* **PC不要でアプリ作成:** Android Studio をインストールしなくても、GitHub Actions を使ってブラウザ上だけで自分専用の APK ファイルをビルドできます。

---

## 🛠️ 必要なもの
* **マイコン:** ESP32 開発ボード
* **ロック機構:** 電磁ロック（ソレノイドロック）＋ リレーモジュール等
* **スマホ:** Android スマートフォン

---

## 🚀 導入手順（自分専用アプリの作り方）

セキュリティ確保のため、**このリポジトリのファイルをそのまま使うのではなく、ご自身のアカウントにコピー（Fork）して秘密鍵を書き換えてからビルドしてください。**

### 1. リポジトリを Fork（コピー）する
1. このページ右上の **「Fork」** ボタンをクリックし、ご自身の GitHub アカウントにリポジトリをコピーします。
2. 実際に玄関で運用する場合は、Fork したリポジトリの **「Settings」＞「General」＞「Danger Zone」** から **Private（非公開）** に変更することを強くおすすめします。

### 2. 秘密鍵（SECRET_KEY）と UUID を変更する
初期設定のままでは他の人と鍵が同じになってしまうため、必ず自分だけの値に書き換えてください。

1. Fork したリポジトリ内の以下のファイルを開き、右上の鉛筆アイコン（Edit）で編集します。
   * `app/src/main/java/com/example/deliverybox/BleScanReceiver.kt`
2. `SECRET_KEY` を任意の推測されにくい文字列に変更します。（他の機器との混線を防ぐため、各種 UUID も新しいものに変更することをおすすめします）

```kotlin
// 例：自分だけの文字列に変更する
const val SERVICE_UUID_STR = "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
val CHALLENGE_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
val RESPONSE_CHAR_UUID: UUID = UUID.fromString("1c95d5e3-d8f7-413a-bf3d-7a2e5d7be87e")
const val SECRET_KEY = "ここを自分だけの秘密の合言葉に変更する"
```

3. 変更内容を **「Commit changes」** で保存します。

### 3. Android アプリ（APK）のビルドとインストール
1. 変更をコミットすると、GitHub Actions が自動的に起動し、アプリのビルドが始まります。
2. リポジトリ上部の **「Actions」** タブを開き、最新のワークフローが完了（緑色のチェックマーク ✅）するまで数分待ちます。
3. 完了したワークフローをクリックし、下部の **「Artifacts」** から `DeliveryBoxApp-APK` をダウンロードします。
4. ダウンロードした ZIP ファイルを解凍し、中の `.apk` ファイルを Android スマホへ転送してインストールします。
   * ※インストール時に「提供元不明のアプリ」や「Play プロテクト」の警告が出た場合は、許可をしてインストールを進めてください。

### 4. ESP32 への書き込み
1. [ESP32側のスケッチ（`esp32/delivery_box.ino` など）] を Arduino IDE 等で開きます。
2. アプリ側で設定したものと **完全に同じ `SERVICE_UUID` / `CHAR_UUID` / `SECRET_KEY`** を記述します。
3. ESP32 にプログラムを書き込み、配線を行えば準備完了です。
