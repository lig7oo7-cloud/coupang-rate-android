package com.lig7o.coupangrate

import android.content.Context
import com.lig7o.coupangrate.core.Retention

/**
 * 보관 기간 정리: 기간(기본 3일)이 지난 배달 기록의 가게 이름·주소·주문번호를 지우고,
 * 화면 배우기·진단 기록에서도 지난 줄을 지운다. 금액·거리·시간은 남긴다.
 * 앱을 열 때와 하루 한 번(세기 서비스가 돌고 있을 때) 한다.
 */
object Cleanup {
    private const val K_LAST = "cleanup_last"

    data class Result(val trips: Int, val learnBytes: Long, val diagBytes: Long)

    @Synchronized
    fun run(ctx: Context, now: Long = System.currentTimeMillis()): Result {
        val store = Store(ctx)
        val days = store.retentionDays
        val trips = runCatching { TripRepo.scrubOld(ctx, days, now) }.getOrDefault(0)
        val learn = runCatching { LearnLog.purgeOld(ctx, days, now) }.getOrDefault(0L)
        val diag = runCatching { DiagLog.purgeOld(ctx, days, now) }.getOrDefault(0L)
        store.prefs.edit().putLong(K_LAST, now).apply()
        if (trips > 0 || learn > 0 || diag > 0) {
            DiagLog.add(ctx, "보관 기간(${days}일) 정리: 배달 ${trips}건 주소·주문번호 지움, 기록 ${(learn + diag) / 1024}KB 지움")
        }
        return Result(trips, learn, diag)
    }

    /** 마지막 정리 뒤 하루가 지났으면 정리한다. */
    fun maybeRun(ctx: Context, now: Long = System.currentTimeMillis()) {
        val last = Store(ctx).prefs.getLong(K_LAST, 0)
        if (now - last >= Retention.DAY_MS) run(ctx, now)
    }
}
