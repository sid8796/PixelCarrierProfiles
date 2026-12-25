package com.example.simregionswitcher

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.*

/** Local pairing UI. Carrier profiles are never applied from this screen. */
class LocalAdbActivity : Activity() {
    private lateinit var palette: PixelPalette
    private lateinit var status: TextView
    private lateinit var statusTitle: TextView
    private lateinit var statusHint: TextView
    private lateinit var statusIcon: TextView
    private lateinit var statusCard: LinearLayout
    private lateinit var setupCard: LinearLayout
    private lateinit var developerCard: LinearLayout
    private lateinit var returnButton: Button
    private lateinit var openSettings: Button
    private lateinit var pairPort: EditText
    private lateinit var code: EditText
    private lateinit var connectPort: EditText
    private lateinit var connect: Button
    private lateinit var pair: Button
    private lateinit var manual: LinearLayout
    private var pendingAction=0
    private var returnAfterConnect=false
    private var resumed=false
    private var reconnectAttempted=false
    private fun developerStepConfirmed()=getSharedPreferences("local_adb",0).getBoolean("developer_step_confirmed",false)
    private val listener=LocalAccess.OnBinderReceivedListener { if(!isDestroyed) refresh() }
    private val deadListener=LocalAccess.OnBinderDeadListener { if(!isDestroyed) refresh() }
    override fun attachBaseContext(base: Context) { super.attachBaseContext(AppearanceContext.wrap(base)) }
    private fun dp(value: Int)=(value*resources.displayMetrics.density+0.5f).toInt()
    private fun params(top: Int=0)=LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(top) }
    private fun shape(color: Int,radius: Int=28)=GradientDrawable().apply {
        setColor(color);cornerRadius=dp(radius).toFloat()
    }
    private fun text(parent: LinearLayout,value: String,size: Float=14f,bold: Boolean=false,color: Int=palette.ink)=
        TextView(this).apply {
            text=value;textSize=size;setTextColor(color);setLineSpacing(dp(2).toFloat(),1f)
            if(bold) setTypeface(Typeface.DEFAULT,Typeface.BOLD)
            parent.addView(this,params())
        }
    private fun card(parent: LinearLayout)=LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(20),dp(20),dp(20));background=shape(palette.surface)
        parent.addView(this,params(16))
    }
    private fun button(parent: LinearLayout,title: Int,primary: Boolean=false,action: ()->Unit)=Button(this).apply {
        setText(title);textSize=15f;isAllCaps=false;transformationMethod=null;minimumHeight=dp(54)
        setPadding(dp(18),dp(10),dp(18),dp(10));setTextColor(if(primary) palette.onPrimary else palette.ink)
        background=RippleDrawable(ColorStateList.valueOf(Color.argb(40,128,128,128)),shape(if(primary) palette.primary else palette.tonal),null)
        parent.addView(this,params(14));setOnClickListener { action() }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingAction=savedInstanceState?.getInt("pending_action") ?: 0
        returnAfterConnect=savedInstanceState?.getBoolean("return_after_connect") ?: false
        val dynamic=getSharedPreferences("pixel_appearance",MODE_PRIVATE).getBoolean("dynamic",true)
        if(!dynamic) theme.applyStyle(R.style.RegionFixedAccent,true)
        palette=PixelPalette.from(this,dynamic)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        window.setDecorFitsSystemWindows(false)
        val bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if(palette.dark) 0 else bars,bars)
        val outer=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setBackgroundColor(palette.page) }
        outer.setOnApplyWindowInsetsListener { view,insets ->
            val system=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val keyboard=insets.getInsets(WindowInsets.Type.ime())
            view.setPadding(system.left,system.top,system.right,maxOf(system.bottom,keyboard.bottom));insets
        }
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(10),dp(16),dp(24)) }
        outer.addView(ScrollView(this).apply { isFillViewport=true;addView(root) },LinearLayout.LayoutParams(-1,-1))
        setContentView(outer);outer.requestApplyInsets()
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        root.addView(header,params())
        Button(this).apply {
            text="‹";textSize=28f;setTextColor(palette.ink);background=shape(palette.tonal,24)
            contentDescription=getString(R.string.adb_return_app)
            header.addView(this,LinearLayout.LayoutParams(dp(48),dp(48)).apply { marginEnd=dp(12) })
            setOnClickListener { returnToHome() }
        }
        val titles=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        header.addView(titles,LinearLayout.LayoutParams(0,-2,1f))
        text(titles,getString(R.string.adb_ui_title),25f,true).setAccessibilityHeading(true)
        text(titles,getString(R.string.adb_ui_subtitle),12f,color=palette.secondary)
        statusCard=card(root)
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        statusCard.addView(line)
        statusIcon=TextView(this).apply {
            gravity=Gravity.CENTER;textSize=23f
            line.addView(this,LinearLayout.LayoutParams(dp(48),dp(48)).apply { marginEnd=dp(14) })
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val labels=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        line.addView(labels,LinearLayout.LayoutParams(0,-2,1f))
        statusTitle=text(labels,"",18f,true)
        statusHint=text(labels,"",13f,color=palette.secondary)
        status=text(statusCard,"",13f,color=palette.error).apply {
            layoutParams=params(12);accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        returnButton=button(statusCard,R.string.adb_return_app,true) { returnToHome() }
        developerCard=card(root)
        text(developerCard,getString(R.string.adb_dev_title),19f,true)
        text(developerCard,getString(R.string.adb_dev_help),14f,color=palette.secondary).layoutParams=params(10)
        button(developerCard,R.string.adb_dev_open,true) {
            if(!LocalAdbSettings.openBuildNumber(this)) feedback(R.string.adb_settings_unavailable)
        }
        button(developerCard,R.string.adb_dev_done) {
            // This records the user's confirmation, not a claimed system setting read.
            getSharedPreferences("local_adb",0).edit().putBoolean("developer_step_confirmed",true).apply()
            refresh()
        }
        setupCard=card(root)
        val paired=getSharedPreferences("local_adb",0).getBoolean("paired",false)
        text(setupCard,getString(if(paired) R.string.adb_ui_saved_title else R.string.adb_ui_first_title),19f,true)
        if(paired) {
            text(setupCard,getString(R.string.adb_ui_saved_hint),14f,color=palette.secondary).layoutParams=params(8)
        } else {
            step(setupCard,1,R.string.adb_ui_step_wifi,R.string.adb_ui_step_wifi_hint)
            step(setupCard,2,R.string.adb_ui_step_code,R.string.adb_ui_step_code_hint)
            step(setupCard,3,R.string.adb_ui_step_notice,R.string.adb_ui_step_notice_hint)
        }
        connect=button(setupCard,R.string.adb_ui_reconnect,true) { start(false) }.apply { visibility=if(paired) View.VISIBLE else View.GONE }
        openSettings=button(setupCard,R.string.adb_open_settings,!paired) { beginPairing() }
        text(setupCard,getString(R.string.adb_ui_return_hint),12f,color=palette.secondary).layoutParams=params(12)
        // The normal flow uses the system pairing notification and automatic port
        // discovery. Keep the legacy recovery controls in code for compatibility,
        // but do not expose them on the connection screen.
        val advanced=card(root).apply { visibility=View.GONE }
        button(advanced,R.string.adb_dev_repeat) {
            getSharedPreferences("local_adb",0).edit().putBoolean("developer_step_confirmed",false).apply()
            refresh()
        }.apply { layoutParams=params();minimumHeight=dp(48);gravity=Gravity.START or Gravity.CENTER_VERTICAL }
        button(advanced,R.string.adb_manual) {
            manual.visibility=if(manual.visibility==View.GONE) View.VISIBLE else View.GONE
        }.apply { layoutParams=params();minimumHeight=dp(48);gravity=Gravity.START or Gravity.CENTER_VERTICAL }
        manual=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;visibility=if(savedInstanceState?.getBoolean("manual")==true) View.VISIBLE else View.GONE }
        advanced.addView(manual,params())
        fun input(title: Int,idValue: Int)=EditText(this).apply {
            text(manual,getString(title),12f,color=palette.secondary).layoutParams=params(14)
            id=idValue;setHint(title);textSize=15f;setTextColor(palette.ink);setHintTextColor(palette.secondary)
            inputType=InputType.TYPE_CLASS_NUMBER;setSingleLine();minimumHeight=dp(52)
            background=shape(palette.tonal,14);setPadding(dp(14),dp(10),dp(14),dp(10));manual.addView(this,params(6))
        }
        pairPort=input(R.string.adb_pair_port,6101)
        code=input(R.string.adb_pair_code,6102).apply {
            inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
        }
        connectPort=input(R.string.adb_connect_port,6103)
        text(manual,getString(R.string.adb_port_help),12f,color=palette.secondary).layoutParams=params(12)
        pair=button(manual,R.string.adb_pair) { start(true) }
        text(root,getString(R.string.adb_ui_footer),12f,color=palette.secondary).apply {
            layoutParams=params(18);gravity=Gravity.CENTER
        }
        LocalAccess.addBinderReceivedListenerSticky(listener);LocalAccess.addBinderDeadListener(deadListener)
        refresh()
    }
    private fun step(parent: LinearLayout,number: Int,title: Int,hint: Int) {
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.TOP }
        parent.addView(row,params(18))
        TextView(this).apply {
            text=number.toString();textSize=13f;gravity=Gravity.CENTER;setTextColor(palette.primary);background=shape(palette.tonal,16)
            row.addView(this,LinearLayout.LayoutParams(dp(30),dp(30)).apply { marginEnd=dp(12) })
        }
        val labels=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        row.addView(labels,LinearLayout.LayoutParams(0,-2,1f))
        text(labels,getString(title),14f,true);text(labels,getString(hint),12f,color=palette.secondary)
    }
    private fun feedback(resource: Int) { status.setText(resource);status.visibility=View.VISIBLE }
    private fun permissions(action: Int): Boolean {
        pendingAction=action
        if(action==1 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),6105);return false
        }
        val localPermission="android.permission.ACCESS_LOCAL_NETWORK"
        if(android.os.Build.VERSION.SDK_INT>=37 && checkSelfPermission(localPermission)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(localPermission),6104);return false
        }
        pendingAction=0;return true
    }
    private fun beginPairing() {
        if(LocalAccess.busy || !permissions(1)) return
        if(!getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
            feedback(R.string.adb_notifications_required);return
        }
        returnAfterConnect=true
        LocalAdbPairingNotice.begin(this)
        if(!LocalAdbSettings.open(this)) feedback(R.string.adb_settings_unavailable)
    }
    private fun start(pairing: Boolean) {
        if(!permissions(if(pairing) 2 else 3)) return
        val connectionText=connectPort.text.toString().trim()
        val connection=if(connectionText.isEmpty()) null else LocalAdbRules.port(connectionText)
        if(connectionText.isNotEmpty() && connection==null) { connectPort.error=getString(R.string.adb_invalid_port);return }
        val port=LocalAdbRules.port(pairPort.text.toString().trim())
        val pairingCode=code.text.toString().trim()
        if(pairing && (port==null || !LocalAdbRules.pairingCode(pairingCode))) { feedback(R.string.adb_invalid_pairing);return }
        returnAfterConnect=true;code.text.clear()
        LocalAccess.connect(if(pairing) port else null,if(pairing) pairingCode else null,connection) { error ->
            if(!isDestroyed) {
                refresh()
                if(error==null && resumed) returnToHome()
            }
        }
        refresh()
    }
    private fun refresh() {
        if(!::pair.isInitialized) return
        val ready=LocalAccess.pingBinder();val busy=LocalAccess.busy
        val failed=LocalAccess.lastError.isNotEmpty() && !ready
        val fill=if(ready) palette.successSurface else if(failed) palette.errorSurface else palette.surface
        val accent=if(ready) palette.success else if(failed) palette.error else palette.primary
        statusCard.background=shape(fill)
        statusIcon.text=if(ready) "✓" else if(busy) "…" else "↔"
        statusIcon.setTextColor(accent);statusIcon.background=shape(palette.tonal,24)
        statusTitle.setText(when { ready -> R.string.adb_ui_ready;busy -> R.string.adb_ui_connecting;else -> R.string.adb_ui_disconnected })
        statusTitle.setTextColor(accent)
        statusHint.setText(if(ready) R.string.adb_ui_ready_hint else R.string.adb_ui_status_hint)
        if(failed) { status.text=getString(R.string.adb_failed,LocalAccess.lastError);status.visibility=View.VISIBLE }
        else status.visibility=View.GONE
        returnButton.visibility=if(ready) View.VISIBLE else View.GONE
        developerCard.visibility=if(!ready && !developerStepConfirmed()) View.VISIBLE else View.GONE
        setupCard.visibility=if(ready || !developerStepConfirmed()) View.GONE else View.VISIBLE
        listOf(pair,connect,openSettings).forEach { it.isEnabled=!busy;it.alpha=if(busy) 0.55f else 1f }
    }
    private fun returnToHome() {
        returnAfterConnect=false
        startActivity(Intent(this,RegionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
    override fun onResume() {
        super.onResume();resumed=true;refresh()
        // Pairing is persistent, while the shell helper is intentionally tied to
        // the app process. Recreate that helper once when a paired app is opened.
        if(!reconnectAttempted && getSharedPreferences("local_adb",0).getBoolean("paired",false) && !LocalAccess.pingBinder()) {
            reconnectAttempted=true
            start(false)
        }
        if(returnAfterConnect && LocalAccess.pingBinder()) returnToHome()
    }
    override fun onPause() { resumed=false;super.onPause() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("pending_action",pendingAction);outState.putBoolean("return_after_connect",returnAfterConnect)
        outState.putBoolean("manual",::manual.isInitialized && manual.visibility==View.VISIBLE);super.onSaveInstanceState(outState)
    }
    override fun onRequestPermissionsResult(requestCode: Int,permissions: Array<out String>,results: IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,results)
        if(requestCode !in setOf(6104,6105)) return
        val action=pendingAction;pendingAction=0
        if(results.isEmpty() || results.any { it!=PackageManager.PERMISSION_GRANTED }) {
            feedback(if(requestCode==6105) R.string.adb_notifications_required else R.string.adb_network_required);return
        }
        when(action) { 1 -> beginPairing();2 -> start(true);3 -> start(false) }
    }
    override fun onDestroy() {
        LocalAccess.removeBinderReceivedListener(listener);LocalAccess.removeBinderDeadListener(deadListener);super.onDestroy()
    }
}
