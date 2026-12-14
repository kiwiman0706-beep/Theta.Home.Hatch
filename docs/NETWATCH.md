# 通信みまもり（netwatch）

LINE などが止まったときに、原因を記録して知らせる。初めはオフで、設定 → つながり から始める。

## 使う人が外す

画面の「この機能を片づける」。記録を止め、記録・設定・アプリの一覧のアイコンを消して、使う前の状態に戻す。

## 見分けるもの

| 記録の名前 | 意味 |
|---|---|
| JAM | 大きな送信で回線が詰まっている（1 秒 50KB を超えて送っていて、遅いか届かない） |
| VPN_DNS | VPN の名前解決だけが止まっている |
| DNS | VPN なしで名前解決だけが止まっている |
| NO_INTERNET | つながっているのに届かない |
| LINE | LINE のサーバーだけ届かない |
| SLOW | 大きな送信は無いのに 1.5 秒を超える |
| NO_NETWORK | 未接続（知らせない） |

続けて 2 回おかしいときだけ知らせる。Doze の間は測らない。
アプリごとの量は「使用状況へのアクセス」があるときだけ。VPN を通った分は送信量に二重に入ることがある。

記録は `adb pull /sdcard/Android/data/app.thetahatch.home/files/netwatch`（タブ区切り。列の順は `NetLog.format`）。

## コードから外す

1. 消す：`app/src/main/java/app/thetahatch/home/netwatch/`、`res/drawable/ic_netwatch.xml`・`ic_netwatch_note.xml`、`NetWatchTest.kt`・`NetWatchScreenTest.kt`、この文書
2. `NETWATCH` を探して戻す：`AndroidManifest.xml`（権限と「ここから・ここまで」）、`strings.xml`、`HomeApp.kt`・`SettingsPanel.kt` の 1 行ずつ
3. `data/Apps.kt` の `.filter` は、`it.activityInfo.packageName != context.packageName` だけに戻す

ほかの設定とは別の置き場所（SharedPreferences の `netwatch`）なので、外しても影響しない。
