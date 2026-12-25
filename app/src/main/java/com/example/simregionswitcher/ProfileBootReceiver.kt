package com.example.simregionswitcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName

/** Starts the one-shot restore worker after Android has completed a reboot. */
class ProfileBootReceiver : BroadcastReceiver() {
    companion object { const val JOB_ID = 9102 }
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_USER_UNLOCKED) return
        val trial = context.getSharedPreferences("a1_trial", Context.MODE_PRIVATE)
        val paired = context.getSharedPreferences("local_adb", Context.MODE_PRIVATE)
            .getBoolean("paired", false)
        val hasProfile = trial.getString("slot_0_plan", null) != null ||
            trial.getString("slot_1_plan", null) != null
        if (!paired || !hasProfile) return
        try {
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, ProfileRestoreJobService::class.java))
                .setMinimumLatency(10_000L)
                .setOverrideDeadline(120_000L)
                .build()
            context.getSystemService(JobScheduler::class.java)?.schedule(job)
        } catch (_: RuntimeException) {
            // A boot-time scheduling restriction must never crash the launcher.
        }
    }
}
