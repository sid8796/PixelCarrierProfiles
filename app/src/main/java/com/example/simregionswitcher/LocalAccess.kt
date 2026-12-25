package com.example.simregionswitcher

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.*
import java.util.UUID
import java.util.concurrent.Executors

/** Local, authenticated ADB bootstrap. This API never applies a profile on connection. */
object LocalAccess {
    fun interface OnBinderReceivedListener { fun onBinderReceived() }
    fun interface OnBinderDeadListener { fun onBinderDead() }
    fun interface OnRequestPermissionResultListener { fun onRequestPermissionResult(request: Int, result: Int) }
    class UserServiceArgs(val component: ComponentName) {
        fun tag(value: String) = this
        fun version(value: Int) = this
        fun daemon(value: Boolean) = this
        fun debuggable(value: Boolean) = this
        fun processNameSuffix(value: String) = this
    }
    private lateinit var app: Application
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val received = mutableSetOf<OnBinderReceivedListener>()
    private val dead = mutableSetOf<OnBinderDeadListener>()
    private val permissions = mutableSetOf<OnRequestPermissionResultListener>()
    private val waiting = mutableListOf<Pair<UserServiceArgs, ServiceConnection>>()
    private val bound = mutableListOf<Pair<ComponentName, ServiceConnection>>()
    private val lifetime = Binder()
    private var services = emptyMap<String, IBinder>()
    private var nonce: String? = null
    private var deadline = 0L
    @Volatile var busy = false; private set
    @Volatile var lastError = ""; private set
    fun initialize(application: Application) { app = application }
    fun pingBinder() = synchronized(this) { services.isNotEmpty() && services.values.all { it.pingBinder() } }
    fun isPreV11() = false
    fun getVersion() = 13
    fun checkSelfPermission() = if (pingBinder()) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
    fun shouldShowRequestPermissionRationale() = false
    fun requestPermission(request: Int) { openSetup(app) }
    fun openSetup(context: Context) {
        context.startActivity(Intent(context, LocalAdbActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun addBinderReceivedListenerSticky(listener: OnBinderReceivedListener) { received.add(listener); if (pingBinder()) listener.onBinderReceived() }
    fun removeBinderReceivedListener(listener: OnBinderReceivedListener) { received.remove(listener) }
    fun addBinderDeadListener(listener: OnBinderDeadListener) { dead.add(listener) }
    fun removeBinderDeadListener(listener: OnBinderDeadListener) { dead.remove(listener) }
    fun addRequestPermissionResultListener(listener: OnRequestPermissionResultListener) { permissions.add(listener) }
    fun removeRequestPermissionResultListener(listener: OnRequestPermissionResultListener) { permissions.remove(listener) }
    fun bindUserService(args: UserServiceArgs, connection: ServiceConnection) {
        // ReaderSession may request the already-authenticated local binder from
        // its worker thread immediately after an automatic reconnect. This is a
        // local binder lookup, not an Android service bind, so it must not reject
        // that path with an IllegalStateException.
        val binder = synchronized(this) { services[args.component.className] }
        if (binder?.pingBinder() == true) {
            bound.add(args.component to connection)
            connection.onServiceConnected(args.component, binder)
        } else {
            waiting.add(args to connection)
            connection.onNullBinding(args.component)
        }
    }
    @Synchronized fun accept(token: String?, protocol: Int, incoming: Bundle): Bundle {
        check(Binder.getCallingUid() == 2000) { "SHELL_ONLY" }
        check(LocalAdbRules.acceptHandshake(nonce, token, deadline, SystemClock.elapsedRealtime(), protocol)) { "BOOTSTRAP_NOT_AUTHORIZED" }
        val names = serviceNames()
        val candidate = names.associateWith { requireNotNull(incoming.getBinder(it)) }
        check(candidate.values.all { it.pingBinder() })
        nonce = null; deadline = 0
        candidate.values.first().linkToDeath({ disconnected() }, 0)
        services = candidate
        main.post {
            busy = false; lastError = ""
            val pending = waiting.toList(); waiting.clear()
            pending.forEach { (args, connection) -> bindUserService(args, connection) }
            received.toList().forEach { it.onBinderReceived() }
        }
        return Bundle().apply { putBinder("lifetime", lifetime) }
    }
    private fun disconnected() {
        synchronized(this) { services = emptyMap(); nonce = null; deadline = 0 }
        main.post {
            bound.toList().forEach { (name, connection) -> connection.onServiceDisconnected(name) }; bound.clear()
            dead.toList().forEach { it.onBinderDead() }
        }
    }
    fun connect(pairPort: Int? = null, code: String? = null, connectPort: Int? = null, finished: (String?) -> Unit) {
        if (busy) { finished("OPERATION_RUNNING"); return }
        busy = true; lastError = ""
        worker.execute {
            var failure: String? = null
            try {
                check(!ReaderSession.state.running && !RegionSession.busy && !ApnSession.busy) { "OPERATION_RUNNING" }
                if (code != null) {
                    require(LocalAdbRules.pairingCode(code)) { "INVALID_PAIRING_CODE" }
                    val port = pairPort ?: LocalAdbDiscovery.find(app, LocalAdbDiscovery.PAIRING, 8000)
                    require(port in 1024..65535) { "PAIRING_PORT_NOT_FOUND" }
                    LocalAdbTransport.pair(app, port, code)
                }
                if (!pingBinder()) {
                    val token = UUID.randomUUID().toString()
                    synchronized(this) { nonce = token; deadline = SystemClock.elapsedRealtime() + 30_000 }
                    LocalAdbTransport.startHelper(app, connectPort, token)
                    val end = SystemClock.elapsedRealtime() + 15_000
                    while (!pingBinder() && SystemClock.elapsedRealtime() < end) Thread.sleep(100)
                    check(pingBinder()) { "HELPER_NOT_CONNECTED" }
                }
            } catch (error: Exception) {
                synchronized(this) { nonce = null; deadline = 0 }
                failure = error.javaClass.simpleName + ": " + (error.message ?: "CONNECTION_FAILED")
            }
            main.post { busy = false; lastError = failure.orEmpty(); finished(failure) }
        }
    }
    /** Recreates the shell helper after a phone reboot using the saved ADB key. */
    fun reconnectIfPaired(finished: (String?) -> Unit = {}) {
        if (!app.getSharedPreferences("local_adb", 0).getBoolean("paired", false) || pingBinder() || busy) {
            finished(null); return
        }
        if (Build.VERSION.SDK_INT >= 37 &&
            app.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK") != PackageManager.PERMISSION_GRANTED) {
            finished("LOCAL_NETWORK_PERMISSION_REQUIRED"); return
        }
        connect(finished = finished)
    }
    fun returnToApp(finished: (Boolean) -> Unit) {
        worker.execute {
            val success=runCatching {
                val binder=synchronized(this) { services[ReaderUserService::class.java.name] }
                binder?.let { IReadOnlyBridge.Stub.asInterface(it).returnToApp() } == true
            }.getOrDefault(false)
            main.post { finished(success) }
        }
    }
    fun serviceNames() = listOf(ReaderUserService::class.java, ApnBridgeService::class.java,
        DelegatedCarrierService::class.java, NativeCarrierService::class.java, CarrierTrialService::class.java).map { it.name }
}
