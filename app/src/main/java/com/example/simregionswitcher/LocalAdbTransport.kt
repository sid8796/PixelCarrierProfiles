package com.example.simregionswitcher

import android.content.Context
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import kotlinx.coroutines.runBlocking
import java.io.File
import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate

/** Uses the established kadb pairing/TLS implementation; all sockets terminate at loopback. */
object LocalAdbTransport {
    @Volatile private var pairing = false
    private var pin: ByteArray? = null
    @JvmStatic @Synchronized fun verifyOrPinServerCert(cert: X509Certificate) {
        if (pairing) return // Pairing is authenticated by the Android pairing-code protocol.
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)
        val previous = pin
        if (previous != null && !MessageDigest.isEqual(previous, digest)) throw CertificateException("ADB server identity changed")
        pin = digest
    }
    private fun keys(context: Context) {
        val directory = File(context.noBackupFilesDir, "local-adb").apply { mkdirs() }
        val cert = File(directory, "certificate.pem")
        val key = File(directory, "private-key.pem")
        if (cert.exists() && key.exists()) KadbCert.set(cert.readBytes(), key.readBytes())
        else {
            val generated = KadbCert.get(2048, "PixelCarrierProfiles", "PixelCarrierProfiles", "PixelCarrierProfiles",
                "PixelCarrierProfiles", "PixelCarrierProfiles", "BY", System.currentTimeMillis() + 315_360_000_000L,
                BigInteger(64, SecureRandom()))
            cert.writeBytes(generated.first); key.writeBytes(generated.second)
        }
    }
    fun pair(context: Context, port: Int, code: String) {
        require(port in 1024..65535 && LocalAdbRules.pairingCode(code))
        keys(context)
        pairing = true
        try { runBlocking { Kadb.pair("127.0.0.1", port, code, "Pixel-Carrier-Profiles") } }
        finally { pairing = false }
        context.getSharedPreferences("local_adb", 0).edit().putBoolean("paired", true).apply()
    }
    fun startHelper(context: Context, requestedPort: Int?, token: String) {
        keys(context)
        val port = requestedPort ?: LocalAdbDiscovery.find(context, LocalAdbDiscovery.CONNECT, 8000)
        require(port in 1024..65535) { "CONNECT_PORT_NOT_FOUND" }
        synchronized(this) { pin = null }
        Kadb.create("127.0.0.1", port, 5000, 10000).use { client ->
            val uid = client.shell("id -u")
            check(uid.exitCode == 0 && uid.output.trim() == "2000") { "SHELL_IDENTITY_REQUIRED" }
            val quote = LocalAdbRules::quote
            val command = "CLASSPATH=${quote(context.applicationInfo.sourceDir)} nohup /system/bin/app_process /system/bin " +
                "${LocalAdbBootstrap::class.java.name} ${quote(context.packageName)} ${quote(token)} </dev/null >/dev/null 2>&1 &"
            val launched = client.shell(command)
            check(launched.exitCode == 0) { "HELPER_START_FAILED" }
        }
    }
}
