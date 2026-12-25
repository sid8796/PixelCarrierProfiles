package com.example.simregionswitcher

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*

/** A bounded user-initiated pairing task; no boot work or profile writes. */
class LocalAdbPairService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification=LocalAdbPairingNotice.progress(this)
        if(Build.VERSION.SDK_INT>=34) startForeground(LocalAdbPairingNotice.ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        else startForeground(LocalAdbPairingNotice.ID,notification)
        val code=intent?.getStringExtra(LocalAdbPairReceiver.KEY_CODE).orEmpty()
        intent?.removeExtra(LocalAdbPairReceiver.KEY_CODE)
        if(!LocalAdbRules.pairingCode(code)) { finishPairing(getString(R.string.adb_notification_invalid));return START_NOT_STICKY }
        LocalAccess.connect(code=code) { error ->
            if(error==null) LocalAccess.returnToApp { returned ->
                finishPairing(getString(if(returned) R.string.adb_connected else R.string.adb_return_notification),true)
            } else finishPairing(getString(R.string.adb_failed,error))
        }
        return START_NOT_STICKY
    }
    private fun finishPairing(message: String, connected: Boolean=false) {
        stopForeground(STOP_FOREGROUND_DETACH)
        LocalAdbPairingNotice.result(this,message,connected)
        stopSelf()
    }
    override fun onTimeout(startId: Int) { finishPairing(getString(R.string.adb_pair_start_failed)) }
    override fun onTimeout(startId: Int, fgsType: Int) { finishPairing(getString(R.string.adb_pair_start_failed)) }
}
