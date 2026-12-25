import com.example.simregionswitcher.LocalAdbRules

fun localAdbChecks(): Int {
    var count=0
    fun expect(value: Boolean) { check(value);count++ }
    expect(LocalAdbRules.acceptHandshake("one-use", "one-use", 30_100, 100, 1))
    expect(!LocalAdbRules.acceptHandshake(null, null, 30_100, 100, 1))
    expect(!LocalAdbRules.acceptHandshake("one-use", "different", 30_100, 100, 1))
    expect(!LocalAdbRules.acceptHandshake("one-use", null, 30_100, 100, 1))
    expect(!LocalAdbRules.acceptHandshake("one-use", "one-use", 30_100, 30_100, 1))
    expect(!LocalAdbRules.acceptHandshake("one-use", "one-use", 30_100, 30_101, 1))
    expect(!LocalAdbRules.acceptHandshake("one-use", "one-use", 30_100, 100, 2))
    expect(!LocalAdbRules.acceptHandshake("one-use", "one-use", 60_100, 100, 1))
    // After accepting a handshake the challenge is cleared; replay must fail.
    expect(!LocalAdbRules.acceptHandshake(null, "one-use", 0, 100, 1))
    for (value in listOf("0","-1","65536","5555;id","127.0.0.1:5555","","999999999999"))
        expect(LocalAdbRules.port(value)==null)
    for (value in listOf("1024","5555","65535")) expect(LocalAdbRules.port(value)==value.toInt())
    expect(LocalAdbRules.pairingCode("012345"))
    for (value in listOf("12345","1234567","１２３４５６","123 45","12345;")) expect(!LocalAdbRules.pairingCode(value))
    expect(LocalAdbRules.quote("a'b") == "'a'\\''b'")
    expect(LocalAdbRules.quote("\$(id); x") == "'\$(id); x'")
    expect(LocalAdbRules.acceptPairingPrompt("prompt","prompt",300_100,100))
    expect(!LocalAdbRules.acceptPairingPrompt(null,null,300_100,100))
    expect(!LocalAdbRules.acceptPairingPrompt("prompt","other",300_100,100))
    expect(!LocalAdbRules.acceptPairingPrompt("prompt","prompt",300_100,300_100))
    expect(!LocalAdbRules.acceptPairingPrompt("prompt","prompt",600_100,100))
    expect(!LocalAdbRules.acceptPairingPrompt(null,"prompt",0,100))
    return count
}
