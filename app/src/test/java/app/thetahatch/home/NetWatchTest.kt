package app.thetahatch.home

import app.thetahatch.home.netwatch.AppTraffic
import app.thetahatch.home.netwatch.NetLog
import app.thetahatch.home.netwatch.NetProbe
import app.thetahatch.home.netwatch.NetWatchService
import app.thetahatch.home.netwatch.Sample
import app.thetahatch.home.netwatch.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 通信みまもり：原因の見分け・記録の読み書き・異常のまとめ。 */
class NetWatchTest {
    private val ok = Sample(
        at = 0, net = "mobile", validated = true, vpn = true, signal = 3, reachMs = 40, directDnsMs = 30, systemDnsMs = 30, lineMs = 120,
        upKb = 10, downKb = 10, seconds = 60, screenOn = true, battery = 80, milliVolt = 4100,
    )

    @Test fun 原因を見分ける() {
        assertEquals(Verdict.OK, NetLog.judge(ok))
        assertEquals(Verdict.NO_NETWORK, NetLog.judge(ok.copy(net = "none", reachMs = -1, directDnsMs = -1, systemDnsMs = -1, lineMs = -1)))
        assertEquals(Verdict.NO_INTERNET, NetLog.judge(ok.copy(reachMs = -1, directDnsMs = -1, systemDnsMs = -1, lineMs = -1)))
        assertEquals(Verdict.VPN_DNS, NetLog.judge(ok.copy(systemDnsMs = -1, lineMs = -1)))
        assertEquals(Verdict.DNS, NetLog.judge(ok.copy(vpn = false, systemDnsMs = -1, lineMs = -1)))
        assertEquals(Verdict.LINE, NetLog.judge(ok.copy(lineMs = -1)))
        assertEquals(Verdict.SLOW, NetLog.judge(ok.copy(reachMs = 3000)))
    }

    @Test fun 大きな送信で遅いか届かないときは回線詰まり() {
        val busy = ok.copy(upKb = 12_000)
        assertEquals(Verdict.OK, NetLog.judge(busy))
        assertEquals(Verdict.JAM, NetLog.judge(busy.copy(lineMs = 4000)))
        assertEquals(Verdict.JAM, NetLog.judge(busy.copy(lineMs = -1)))
        assertEquals(Verdict.JAM, NetLog.judge(busy.copy(reachMs = -1, directDnsMs = -1, systemDnsMs = -1, lineMs = -1)))
    }

    @Test fun 記録を書いて読み直せる() {
        val s = ok.copy(verdict = Verdict.JAM, apps = listOf(AppTraffic("みてね", 40_000, 20), AppTraffic("a\tb;c|d", 1, 2)))
        val back = NetLog.parse(NetLog.format(s))!!
        assertEquals(s.copy(apps = listOf(AppTraffic("みてね", 40_000, 20), AppTraffic("a b c d", 1, 2))), back)
        assertEquals(ok, NetLog.parse(NetLog.format(ok)))
        assertNull(NetLog.parse("123\tOK\twifi"))
    }

    @Test fun 続いた異常は一つにまとめる() {
        val m = 60_000L
        fun s(min: Long, v: Verdict, up: Long = 0) = ok.copy(at = min * m, verdict = v, apps = if (up > 0) listOf(AppTraffic("みてね", up, 0)) else emptyList())
        val list = NetLog.incidents(listOf(s(0, Verdict.OK), s(1, Verdict.SLOW), s(2, Verdict.JAM, 3000), s(3, Verdict.JAM, 4000), s(4, Verdict.OK), s(5, Verdict.LINE), s(60, Verdict.LINE)))
        assertEquals(3, list.size)
        assertEquals(60 * m, list[0].from)
        assertEquals(Verdict.JAM, list[2].verdict)
        assertEquals(1 * m to 3 * m, list[2].from to list[2].to)
        assertEquals(AppTraffic("みてね", 7000, 0), list[2].app)
    }

    @Test fun 詰まりの説明は送っているアプリから() {
        val jam = ok.copy(verdict = Verdict.JAM, apps = listOf(AppTraffic("みてね", 40_960, 0)))
        assertTrue(NetWatchService.describe(jam).startsWith("「みてね」が 40MB 送信中です。"))
        assertEquals(Verdict.LINE.advice, NetWatchService.describe(jam.copy(verdict = Verdict.LINE)))
    }

    @Test fun 名前解決の問い合わせの形() {
        val q = NetProbe.dnsQuery("a.bc")
        assertEquals(12 + 2 + 3 + 1 + 4, q.size)
        assertEquals(listOf<Byte>(1, 'a'.code.toByte(), 2, 'b'.code.toByte(), 'c'.code.toByte(), 0, 0, 1, 0, 1), q.drop(12))
    }
}
