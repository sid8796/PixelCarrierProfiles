package com.example.simregionswitcher

object LocalAdbRules {
    fun acceptHandshake(expected: String?, actual: String?, deadline: Long, now: Long, protocol: Int) =
        protocol == 1 && expected != null && expected == actual && now < deadline && deadline - now <= 30_000
    fun port(value: String): Int? = value.toIntOrNull()?.takeIf { it in 1024..65535 }
    fun pairingCode(value: String) = value.length == 6 && value.all { it in '0'..'9' }
    fun acceptPairingPrompt(expected: String?, actual: String?, deadline: Long, now: Long) =
        expected != null && expected == actual && now < deadline && deadline - now <= 300_000
    fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"
}
