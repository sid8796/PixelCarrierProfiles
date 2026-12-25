package com.example.simregionswitcher

import android.app.*
import android.content.*
import android.os.SystemClock
import java.util.UUID

/** Only explicit notification PendingIntents can reach this unexported receiver. */
class LocalAdbPairReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REPLY) return
        val token = intent.getStringExtra(EXTRA_TOKEN)
        if (!LocalAdbPairingNotice.isCurrent(token)) {
            LocalAdbPairingNotice.result(context, context.getString(R.string.adb_pair_expired)); return
        }
        val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.toString()?.trim().orEmpty()
        if (!LocalAdbRules.pairingCode(code)) {
            LocalAdbPairingNotice.prompt(context, context.getString(R.string.adb_notification_invalid)); return
        }
        if (!LocalAdbPairingNotice.consume(token)) return
        try {
            context.startForegroundService(Intent(context, LocalAdbPairService::class.java).putExtra(KEY_CODE, code))
        } catch (_: RuntimeException) {
            LocalAdbPairingNotice.result(context, context.getString(R.string.adb_pair_start_failed))
        }
    }
    companion object {
        const val ACTION_REPLY = "com.example.simregionswitcher.v2.LOCAL_ADB_PAIR_REPLY"
        const val EXTRA_TOKEN = "pairing_prompt"
        const val KEY_CODE = "pairing_code"
    }
}

object LocalAdbPairingNotice {
    const val ID = 6170
    private const val CHANNEL = "local_adb_pairing"
    private var token: String? = null
    private var deadline = 0L
    @Synchronized fun begin(context: Context) {
        token = UUID.randomUUID().toString(); deadline = SystemClock.elapsedRealtime() + 300_000
        prompt(context, context.getString(R.string.adb_notification_help))
    }
    @Synchronized fun isCurrent(candidate: String?) =
        LocalAdbRules.acceptPairingPrompt(token, candidate, deadline, SystemClock.elapsedRealtime())
    @Synchronized fun consume(candidate: String?): Boolean {
        if (!isCurrent(candidate)) return false
        token=null; deadline=0; return true
    }
    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(context,6172,
        Intent(context,RegionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun builder(context: Context, message: String, connected: Boolean=false): Notification.Builder {
        val manager=context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
            context.getString(R.string.adb_notification_channel), NotificationManager.IMPORTANCE_HIGH))
        val open=if(connected) openApp(context) else PendingIntent.getActivity(context, 6170, Intent(context,LocalAdbActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(context.getString(R.string.adb_notification_title))
            .setContentText(message)
            .setContentIntent(open).setLocalOnly(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_SERVICE)
    }
    @Synchronized fun prompt(context: Context, message: String) {
        val current=token ?: return
        val reply=Intent(context,LocalAdbPairReceiver::class.java)
            .setAction(LocalAdbPairReceiver.ACTION_REPLY).putExtra(LocalAdbPairReceiver.EXTRA_TOKEN,current)
        val pending=PendingIntent.getBroadcast(context,6171,reply,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val input=RemoteInput.Builder(LocalAdbPairReceiver.KEY_CODE)
            .setLabel(context.getString(R.string.adb_pair_code)).build()
        val action=Notification.Action.Builder(null,context.getString(R.string.adb_notification_enter),pending)
            .addRemoteInput(input).setAllowGeneratedReplies(false)
            .setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).build()
        context.getSystemService(NotificationManager::class.java).notify(ID,
            builder(context,message).setOngoing(true).setTimeoutAfter(300_000).addAction(action).build())
    }
    fun progress(context: Context): Notification = builder(context,context.getString(R.string.adb_connecting))
        .setOngoing(true).setOnlyAlertOnce(true).build()
    fun result(context: Context, message: String, connected: Boolean=false) {
        val notification=builder(context,message,connected).setAutoCancel(true).setOnlyAlertOnce(true)
        if(!connected) notification.setStyle(Notification.BigTextStyle().bigText(message))
        if(connected) notification.addAction(Notification.Action.Builder(null,
            context.getString(R.string.adb_return_app),openApp(context)).build())
        context.getSystemService(NotificationManager::class.java).notify(ID,
            notification.build())
    }
}
