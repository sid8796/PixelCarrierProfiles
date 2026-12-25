package com.example.simregionswitcher

import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.*

/** No query or command interface: shell may deliver binders only for a live one-use challenge. */
class LocalAdbProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        check(Binder.getCallingUid() == 2000 && method == "bootstrap") { "SHELL_ONLY" }
        val values = requireNotNull(extras)
        return LocalAccess.accept(arg, values.getInt("protocol"), values)
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = throw UnsupportedOperationException()
}
