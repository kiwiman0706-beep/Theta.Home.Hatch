package app.thetahatch.home.memo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.thetahatch.home.HomeApp
import app.thetahatch.home.data.Stickies

/**
 * MemoHatch の「メモして貼る」を受けて、ホーム画面に付箋を貼る（画面は出さない）。
 * 約束：app.thetahatch.action.STICK、権限 app.thetahatch.permission.SHARE（シリーズの鍵のアプリだけ）。
 */
class StickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = Stickies.fromIntent(intent) ?: return
        (context.applicationContext as HomeApp).model.stick(s)
    }
}
