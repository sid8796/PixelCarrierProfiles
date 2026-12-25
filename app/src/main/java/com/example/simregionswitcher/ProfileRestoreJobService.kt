package com.example.simregionswitcher

import android.Manifest
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager

/** One-shot, non-foreground boot job used to restore the saved local profile. */
class ProfileRestoreJobService : JobService() {
    private val main = Handler(Looper.getMainLooper())
    private var params: JobParameters? = null
    private var deadline = 0L
    private val finishPoll = object : Runnable {
        override fun run() {
            val p = params ?: return
            if (!RegionSession.busy || System.currentTimeMillis() >= deadline) {
                jobFinished(p, false)
                params = null
            } else main.postDelayed(this, 500)
        }
    }

    override fun onStartJob(parameters: JobParameters): Boolean {
        params = parameters
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return finish(parameters)
        RegionSession.initialize(this)
        ReaderSession.initialize(this)
        ApnSession.initialize(this)
        val subscriptions: List<SubscriptionInfo> = try {
            getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
        } catch (_: RuntimeException) { emptyList() }
        if (subscriptions.isEmpty()) return finish(parameters)
        deadline = System.currentTimeMillis() + 90_000L
        LocalAccess.reconnectIfPaired { error ->
            if (error == null) RegionSession.autoRestoreAfterReboot(this, subscriptions)
            main.post(finishPoll)
        }
        return true
    }

    override fun onStopJob(parameters: JobParameters): Boolean {
        main.removeCallbacks(finishPoll); params = null
        return false
    }

    private fun finish(parameters: JobParameters): Boolean {
        jobFinished(parameters, false); params = null
        return false
    }
}
