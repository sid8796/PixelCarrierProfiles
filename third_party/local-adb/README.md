# Local ADB dependencies

Transport reference and vendored binaries: https://github.com/4plashy-disprized/pixel-ims-apn-tuner/tree/73f6e717dcbe90d81fc104e593b66a4f0dbaf330

The APK uses these established libraries for Android Wireless debugging. No pairing or cryptographic algorithm is reimplemented in this application.

| Library | Source | License |
| --- | --- | --- |
| kadb | https://github.com/flyfishxu/kadb | Apache-2.0 |
| Kotlin coroutines | https://github.com/Kotlin/kotlinx.coroutines | Apache-2.0 |
| Okio | https://github.com/square/okio | Apache-2.0 |
| Bouncy Castle (bcprov, bcpkix, bcutil) | https://github.com/bcgit/bc-java | MIT-style, included inside each jar at META-INF/LICENSE.md |
| curve25519-elisabeth | https://github.com/cryptography-cafe/curve25519-elisabeth | MIT |
| ed25519-elisabeth | https://github.com/cryptography-cafe/ed25519-elisabeth | MIT |
| spake2-java | https://github.com/Flyfish233/spake2-java | LGPL-3.0 |

`app/libs/local-adb/kadb.jar` excludes two classes replaced by the reference project's published TLS hardening wrappers, included as Java source under `app/src/main/java/com/flyfishxu/kadb/`. The `io.github.muntashirakon.crypto.spake2` classes are compatibility wrappers calling the established pure-JVM library. All other binary library contents are preserved. Library sources remain available at the links above; SHA256SUMS.txt identifies the bundled binaries. Redistribution must retain licenses and comply with the LGPL source/relinking requirements for spake2-java. These libraries are separate jar inputs to Gradle and may be replaced and the application rebuilt.

The application requests pairing explicitly, connects only to `127.0.0.1`, never starts Wireless debugging automatically, and never grants itself WRITE_SECURE_SETTINGS. It has no boot receiver or background auto-apply job. The provider accepts only shell UID 2000, a live one-use challenge, the expected protocol, and the complete fixed set of service binders. Carrier writes still require the existing profile/SIM checks and explicit user confirmation.
