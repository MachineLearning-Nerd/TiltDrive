package com.steerwheel.tv.server

import io.ktor.network.tls.certificates.generateCertificate
import java.io.File
import java.security.KeyStore

object CertificateManager {
    private const val KEY_ALIAS = "steerwheel"

    fun getOrCreateKeyStore(file: File, password: String): KeyStore {
        if (file.exists()) {
            return KeyStore.getInstance("JKS").apply {
                load(file.inputStream(), password.toCharArray())
            }
        }
        return generateCertificate(
            file = file,
            keyAlias = KEY_ALIAS,
            keyPassword = password,
            jksPassword = password,
        )
    }
}
