package com.locksight.guard

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.TimeUnit

class DailyFeedWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val WORK_NAME = "locksight_daily_feed_work"
        private const val FEED_URL = "https://raw.githubusercontent.com/Techie-irfu/LockSight/main/daily_feed.json"

        fun scheduleDailyFeed(ctx: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<DailyFeedWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = PolicyController.prefs(ctx)

        // 1. Fetch fresh daily_feed.json from your GitHub repo (zero backend cost)
        var rawJson = prefs.getString("cached_cloud_daily_feed", "") ?: ""
        try {
            val conn = (URL(FEED_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "LockSight-Android/1.5.0")
            }
            if (conn.responseCode == 200) {
                val downloaded = conn.inputStream.bufferedReader().use { it.readText() }.trim()
                if (downloaded.startsWith("[")) {
                    rawJson = downloaded
                    prefs.edit().putString("cached_cloud_daily_feed", downloaded).apply()
                }
            }
            conn.disconnect()
        } catch (_: Exception) {
            // Offline: falls back smoothly to cached feed
        }

        // 2. Send one clean morning notification per calendar day (if enabled & not in Minimal mode)
        val pushEnabled = prefs.getBoolean("daily_push_enabled", true)
        val faith = prefs.getString("tradition_filter", "Universal") ?: "Universal"
        if (!pushEnabled || faith == "Hidden") return Result.success()

        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val todayStamp = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        val lastSent = prefs.getString("last_daily_notif_stamp", "") ?: ""

        if (hour in 6..21 && lastSent != todayStamp && rawJson.startsWith("[")) {
            try {
                val arr = JSONArray(rawJson)
                val matching = mutableListOf<Triple<String, String, String>>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val trad = obj.optString("tradition", "Universal")
                    if (faith == "All" || trad.equals(faith, ignoreCase = true)) {
                        matching.add(
                            Triple(
                                obj.optString("title", "Daily Reflection"),
                                obj.optString("quote", ""),
                                obj.optString("source", "")
                            )
                        )
                    }
                }
                if (matching.isNotEmpty()) {
                    val pick = matching[cal.get(Calendar.DAY_OF_YEAR) % matching.size]
                    val body = if (pick.third.isNotBlank()) "${pick.second} - ${pick.third}" else pick.second
                    PolicyController.sendTimerNotification(
                        ctx,
                        "LockSight: ${pick.first}",
                        body,
                        1088
                    )
                    prefs.edit().putString("last_daily_notif_stamp", todayStamp).apply()
                }
            } catch (_: Exception) {}
        }

        return Result.success()
    }
}