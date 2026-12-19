package com.sbjbiz.voicechanger.adb

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/**
 * The key this app pairs with Wireless debugging under. Made once, kept in
 * the app's private files, so pairing happens once per install.
 */
internal class AdbIdentity private constructor(
    val privateKey: PrivateKey,
    val certificate: Certificate,
) {
    companion object {
        private const val KEY_FILE = "adb_private_key.der"
        private const val CERT_FILE = "adb_certificate.der"
        private const val SUBJECT = "CN=Voice Changer, O=sbjbiz"

        @Volatile
        private var cached: AdbIdentity? = null

        @Synchronized
        fun get(context: Context): AdbIdentity {
            cached?.let { return it }
            val keyFile = File(context.filesDir, KEY_FILE)
            val certFile = File(context.filesDir, CERT_FILE)
            val identity = load(keyFile, certFile) ?: make().also {
                keyFile.writeBytes(it.privateKey.encoded)
                certFile.writeBytes(it.certificate.encoded)
            }
            cached = identity
            return identity
        }

        private fun load(keyFile: File, certFile: File): AdbIdentity? {
            if (!keyFile.exists() || !certFile.exists()) return null
            return runCatching {
                val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certFile.readBytes()))
                AdbIdentity(key, cert)
            }.getOrNull()
        }

        private fun make(): AdbIdentity {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048, SecureRandom())
            val pair = generator.generateKeyPair()
            val now = System.currentTimeMillis()
            val subject = X500Name(SUBJECT)
            val builder = JcaX509v3CertificateBuilder(
                subject,
                BigInteger(64, SecureRandom()),
                Date(now - 24L * 60 * 60 * 1000),
                Date(now + 30L * 365 * 24 * 60 * 60 * 1000),
                subject,
                pair.public,
            )
            val holder = builder.build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(holder.encoded))
            return AdbIdentity(pair.private, cert)
        }
    }
}
