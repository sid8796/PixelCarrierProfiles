package com.example.simregionswitcher

import android.content.Context
import android.net.Uri
import android.os.*
import org.lsposed.hiddenapibypass.LSPass

/** Executed by the paired local ADB shell using the installed APK, never as an app service. */
object LocalAdbBootstrap {
    @JvmStatic fun main(args: Array<String>) {
        check(Process.myUid() == 2000 && args.size == 2)
        Looper.prepareMainLooper()
        check(LSPass.setHiddenApiExemptions(""))
        val thread = Class.forName("android.app.ActivityThread").getMethod("systemMain").invoke(null)
        val system = thread.javaClass.getMethod("getSystemContext").invoke(thread) as Context
        val context = system.createPackageContext(args[0], Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY)
        val packet = Bundle().apply {
            putInt("protocol", 1)
            putBinder(ReaderUserService::class.java.name, ReaderUserService(context))
            putBinder(ApnBridgeService::class.java.name, ApnBridgeService(context))
            putBinder(DelegatedCarrierService::class.java.name, DelegatedCarrierService(context))
            putBinder(NativeCarrierService::class.java.name, NativeCarrierService(context))
            putBinder(CarrierTrialService::class.java.name, CarrierTrialService(context))
        }
        // A system Context retains opPackageName="android". Use the external-provider
        // API with the actual shell attribution instead of claiming Android's UID.
        val authority = "${args[0]}.localadb"
        val user = context.applicationInfo.uid / 100000
        val am = PlatformTransportReader.service("activity", "android.app.IActivityManager\$Stub")
        val amType = Class.forName("android.app.IActivityManager")
        val holderToken = Binder()
        val holder = amType.getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType,
            IBinder::class.java, String::class.java).invoke(am, authority, user, holderToken, "PixelCarrierProfiles")
        val provider = requireNotNull(holder).javaClass.getField("provider").get(holder)
        val source = android.content.AttributionSource.Builder(2000).setPackageName("com.android.shell").build()
        val result = try {
            Class.forName("android.content.IContentProvider").getMethod("call", android.content.AttributionSource::class.java,
                String::class.java, String::class.java, String::class.java, Bundle::class.java)
                .invoke(provider, source, authority, "bootstrap", args[1], packet) as? Bundle
        } finally {
            amType.getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java,
                Int::class.javaPrimitiveType).invoke(am, authority, holderToken, user)
        }
        val lifetime = requireNotNull(result?.getBinder("lifetime"))
        lifetime.linkToDeath({ kotlin.system.exitProcess(0) }, 0)
        Looper.loop()
    }
}
