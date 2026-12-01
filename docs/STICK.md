# 付箋の約束（STICK：Memo → Home）

Home 1.28.0 から。正本は Theta.Hatch.Series の spec §6.2 に移す。

- 送り方：`sendBroadcast(Intent("app.thetahatch.action.STICK").setPackage("app.thetahatch.home"))`
  - 受け口は **BroadcastReceiver**（画面を出さない）。送る前に `queryBroadcastReceivers` で確かめ、無ければウィジェットに戻す
  - 受け口の権限：`app.thetahatch.permission.SHARE`（シリーズの鍵のアプリだけが送れる）
- extras：`source`（"memo"）・`id`（必須）・`title`・`text`（200 字まで）・`color`（"#RRGGBB"、無ければ空）・
  `image`（content:// のみ）・`action`（`toUri(URI_INTENT_SCHEME)`、`intent:` で始まるもののみ）
- 同じ `id` をもう一度送ると、貼ってある付箋の中身だけ新しくする（大きさ・並びはそのまま）
- Home は `content://<memo>.theta/shelf` を id で探して中身を最新にし、notifyChange を見張る。棚に無ければ薄くして「押すとはがす」
- はがしても Memo のメモは消さない
