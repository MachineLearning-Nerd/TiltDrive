package com.steerwheel.tv.server

import io.ktor.network.tls.certificates.*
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
        val keyStore = buildKeyStore {
            certificate(KEY_ALIAS) {
                hash = io.ktor.network.tls.certificates.HashAlgorithm.SHA256
                sign = io.ktor.network.tls.certificates.SignAlgorithm.RSA
                keySizeInBits = 2048
                password = password
            }
        }
        keyStore.saveToFile(file, password)
        return keyStore
    }
}
