package com.example.browser

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.Socket
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPrivateKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/**
 * Pure-JVM/Android X.509 v3 ECDSA P-256 Certificate Authority used by both
 * [UtlsEngineManager] (Go uTLS proxy) and [LocalHeaderSanitizerProxy].
 *
 * Uses SEC1 RFC 5915 EC private keys (`BEGIN EC PRIVATE KEY`) and X.509 v3 DER certificates
 * so Go's `x509.ParseECPrivateKey` / `utlsproxy.loadCA` and Android Java `SSLContext` share
 * the exact same CA cert and key across all architectures.
 */
class LocalCertAuthority(
    val caCertPem: String,
    val caKeyPem: String
) {
    val caCert: X509Certificate = parseCertPem(caCertPem)
    val caPrivateKey: PrivateKey = parsePrivateKeyPem(caKeyPem)

    private data class LeafMaterial(
        val chain: Array<X509Certificate>,
        val privateKey: PrivateKey,
        val sslContext: SSLContext
    )

    private val leafCache = ConcurrentHashMap<String, LeafMaterial>()
    private val leafKeyPair: KeyPair by lazy { generateEcP256KeyPair() }

    fun wrapClientSocketAsServer(clientSocket: Socket, hostname: String): SSLSocket {
        val mat = getOrIssueLeaf(hostname)
        val ssl = mat.sslContext.socketFactory.createSocket(
            clientSocket,
            hostname,
            clientSocket.port,
            true
        ) as SSLSocket
        ssl.useClientMode = false
        ssl.soTimeout = clientSocket.soTimeout
        ssl.startHandshake()
        return ssl
    }

    fun isCertificateSignedByCa(leafCert: X509Certificate?): Boolean {
        if (leafCert == null) return false
        return runCatching {
            leafCert.verify(caCert.publicKey)
            true
        }.getOrDefault(false)
    }

    fun createClientSslSocketFactoryTrustingLocalCa(): SSLSocketFactory {
        val tmfDefault = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val defaultTm = tmfDefault.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()

        val caKs = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("blast_local_ca", caCert)
        }
        val tmfLocal = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(caKs)
        }
        val localTm = tmfLocal.trustManagers.filterIsInstance<X509TrustManager>().first()

        val combinedTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                localTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                try {
                    localTm.checkServerTrusted(chain, authType)
                } catch (_: Throwable) {
                    if (defaultTm != null) {
                        defaultTm.checkServerTrusted(chain, authType)
                    } else {
                        throw java.security.cert.CertificateException("Untrusted server certificate")
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> =
                localTm.acceptedIssuers + (defaultTm?.acceptedIssuers ?: emptyArray())
        }

        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf<TrustManager>(combinedTm), SecureRandom())
        return ctx.socketFactory
    }

    private fun getOrIssueLeaf(rawHost: String): LeafMaterial {
        val cleanHost = rawHost.trim().trim('[', ']').lowercase(Locale.US).ifBlank { "localhost" }
        leafCache[cleanHost]?.let { return it }

        if (leafCache.size > 160) {
            leafCache.clear()
        }

        val kp = leafKeyPair
        val leafDer = buildX509V3Certificate(
            subjectPublicKeyDer = kp.public.encoded,
            issuerDn = "CN=PopUp Local TLS CA,O=PopUp,C=US",
            subjectDn = "CN=$cleanHost",
            isCa = false,
            sanHost = cleanHost,
            signingKey = caPrivateKey,
            validDays = 365
        )
        val factory = CertificateFactory.getInstance("X.509")
        val leafCert = factory.generateCertificate(ByteArrayInputStream(leafDer)) as X509Certificate
        val chain = arrayOf(leafCert, caCert)

        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("leaf", kp.private, charArrayOf(), chain)
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, charArrayOf())
        }
        val ctx = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, SecureRandom())
        }

        val mat = LeafMaterial(chain, kp.private, ctx)
        leafCache[cleanHost] = mat
        return mat
    }

    companion object {
        private val random = SecureRandom()

        fun generateSelfSignedCa(): Pair<String, String> {
            val kp = generateEcP256KeyPair()
            val certDer = buildX509V3Certificate(
                subjectPublicKeyDer = kp.public.encoded,
                issuerDn = "CN=PopUp Local TLS CA,O=PopUp,C=US",
                subjectDn = "CN=PopUp Local TLS CA,O=PopUp,C=US",
                isCa = true,
                sanHost = null,
                signingKey = kp.private,
                validDays = 3650
            )
            val certPem = wrapPem("CERTIFICATE", certDer)
            val ecPriv = kp.private as ECPrivateKey
            val ecPub = kp.public as ECPublicKey
            val keyPem = wrapPem("EC PRIVATE KEY", encodeSec1EcPrivateKeyDer(ecPriv, ecPub))
            return certPem to keyPem
        }

        fun canParseEcPkcs8Key(keyPem: String): Boolean {
            return runCatching {
                parsePrivateKeyPem(keyPem)
                true
            }.getOrDefault(false)
        }

        fun convertPkcs8ToSec1EcPem(pkcs8KeyPem: String, certPem: String): String? = runCatching {
            val priv = parsePrivateKeyPem(pkcs8KeyPem) as? ECPrivateKey ?: return@runCatching null
            val pub = parseCertPem(certPem).publicKey as? ECPublicKey ?: return@runCatching null
            wrapPem("EC PRIVATE KEY", encodeSec1EcPrivateKeyDer(priv, pub))
        }.getOrNull()

        fun parseCertPem(certPem: String): X509Certificate {
            val factory = CertificateFactory.getInstance("X.509")
            return factory.generateCertificate(ByteArrayInputStream(certPem.toByteArray(Charsets.UTF_8))) as X509Certificate
        }

        fun parsePrivateKeyPem(keyPem: String): PrivateKey {
            if (keyPem.contains("BEGIN EC PRIVATE KEY")) {
                val strippedEc = keyPem
                    .substringAfter("-----BEGIN EC PRIVATE KEY-----")
                    .substringBefore("-----END EC PRIVATE KEY-----")
                    .replace("\\s+".toRegex(), "")
                val sec1Der = Base64.decode(strippedEc, Base64.DEFAULT)
                return parseSec1EcPrivateKey(sec1Der)
            }
            val stripped = keyPem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("\\s+".toRegex(), "")
            val der = Base64.decode(stripped, Base64.DEFAULT)
            val spec = PKCS8EncodedKeySpec(der)
            return runCatching {
                KeyFactory.getInstance("EC").generatePrivate(spec)
            }.getOrElse {
                KeyFactory.getInstance("RSA").generatePrivate(spec)
            }
        }

        private fun encodeSec1EcPrivateKeyDer(privKey: ECPrivateKey, pubKey: ECPublicKey): ByteArray {
            val privBytes = toFixedLengthUnsigned(privKey.s, 32)
            val xBytes = toFixedLengthUnsigned(pubKey.w.affineX, 32)
            val yBytes = toFixedLengthUnsigned(pubKey.w.affineY, 32)
            val uncompressedPoint = ByteArray(65)
            uncompressedPoint[0] = 0x04
            System.arraycopy(xBytes, 0, uncompressedPoint, 1, 32)
            System.arraycopy(yBytes, 0, uncompressedPoint, 33, 32)
            return derSequence(
                derInteger(BigInteger.ONE),
                derOctetString(privBytes),
                derExplicit(0, derOid(intArrayOf(1, 2, 840, 10045, 3, 1, 7))),
                derExplicit(1, derBitString(uncompressedPoint, unusedBits = 0))
            )
        }

        private fun parseSec1EcPrivateKey(sec1Der: ByteArray): PrivateKey {
            var pos = 0
            require(sec1Der.isNotEmpty() && sec1Der[pos++].toInt() == 0x30) { "Invalid SEC1 EC sequence" }
            val (_, seqLenBytes) = readDerLength(sec1Der, pos)
            pos += seqLenBytes
            // INTEGER version = 1
            require(pos < sec1Der.size && sec1Der[pos++].toInt() == 0x02) { "Invalid SEC1 version tag" }
            val (verLen, verLenBytes) = readDerLength(sec1Der, pos)
            pos += verLenBytes + verLen
            // OCTET STRING privateKey scalar
            require(pos < sec1Der.size && sec1Der[pos++].toInt() == 0x04) { "Invalid SEC1 private key tag" }
            val (keyLen, keyLenBytes) = readDerLength(sec1Der, pos)
            pos += keyLenBytes
            require(keyLen in 1..66 && pos + keyLen <= sec1Der.size) { "Invalid SEC1 key length $keyLen" }
            val scalarBytes = sec1Der.copyOfRange(pos, pos + keyLen)
            val scalar = BigInteger(1, scalarBytes)
            val params = AlgorithmParameters.getInstance("EC").apply {
                init(ECGenParameterSpec("secp256r1"))
            }.getParameterSpec(ECParameterSpec::class.java)
            return KeyFactory.getInstance("EC").generatePrivate(ECPrivateKeySpec(scalar, params))
        }

        private fun readDerLength(data: ByteArray, offset: Int): Pair<Int, Int> {
            val first = data[offset].toInt() and 0xFF
            if (first < 0x80) return first to 1
            val numBytes = first and 0x7F
            require(numBytes in 1..4 && offset + numBytes < data.size) { "Invalid DER length" }
            var length = 0
            for (i in 1..numBytes) {
                length = (length shl 8) or (data[offset + i].toInt() and 0xFF)
            }
            return length to (1 + numBytes)
        }

        private fun toFixedLengthUnsigned(value: BigInteger, length: Int): ByteArray {
            val raw = value.toByteArray()
            val out = ByteArray(length)
            if (raw.size == length) {
                System.arraycopy(raw, 0, out, 0, length)
            } else if (raw.size > length) {
                System.arraycopy(raw, raw.size - length, out, 0, length)
            } else {
                System.arraycopy(raw, 0, out, length - raw.size, raw.size)
            }
            return out
        }

        private fun generateEcP256KeyPair(): KeyPair {
            val gen = KeyPairGenerator.getInstance("EC")
            gen.initialize(ECGenParameterSpec("secp256r1"), random)
            return gen.generateKeyPair()
        }

        private fun wrapPem(type: String, der: ByteArray): String {
            val b64 = Base64.encodeToString(der, Base64.NO_WRAP)
            val sb = StringBuilder()
            sb.append("-----BEGIN ").append(type).append("-----\n")
            var i = 0
            while (i < b64.length) {
                val end = (i + 64).coerceAtMost(b64.length)
                sb.append(b64, i, end).append('\n')
                i = end
            }
            sb.append("-----END ").append(type).append("-----\n")
            return sb.toString()
        }

        private fun buildX509V3Certificate(
            subjectPublicKeyDer: ByteArray,
            issuerDn: String,
            subjectDn: String,
            isCa: Boolean,
            sanHost: String?,
            signingKey: PrivateKey,
            validDays: Int
        ): ByteArray {
            val nowMs = System.currentTimeMillis()
            val notBefore = Date(nowMs - 24L * 3600_000L)
            val notAfter = Date(nowMs + validDays.toLong() * 24L * 3600_000L)
            val serialBytes = ByteArray(16).also { random.nextBytes(it) }
            serialBytes[0] = (serialBytes[0].toInt() and 0x7F or 0x01).toByte()
            val serial = BigInteger(1, serialBytes)

            val sigAlgId = derSequence(
                derOid(intArrayOf(1, 2, 840, 10045, 4, 3, 2)) // ecdsa-with-SHA256
            )

            val extensionsList = ArrayList<ByteArray>()
            // BasicConstraints (2.5.29.19), critical = true
            val bcValue = if (isCa) derSequence(derBooleanTrue()) else derSequence()
            extensionsList.add(
                derSequence(
                    derOid(intArrayOf(2, 5, 29, 19)),
                    derBooleanTrue(),
                    derOctetString(bcValue)
                )
            )
            // KeyUsage (2.5.29.15), critical = true
            val kuBits = if (isCa) {
                // keyCertSign (bit 5) + cRLSign (bit 6) => 0x06
                derBitString(byteArrayOf(0x06), unusedBits = 1)
            } else {
                // digitalSignature (bit 0) + keyEncipherment (bit 2) => 0xA0
                derBitString(byteArrayOf(0xA0.toByte()), unusedBits = 5)
            }
            extensionsList.add(
                derSequence(
                    derOid(intArrayOf(2, 5, 29, 15)),
                    derBooleanTrue(),
                    derOctetString(kuBits)
                )
            )

            if (!isCa) {
                // ExtKeyUsage (2.5.29.37): serverAuth (1.3.6.1.5.5.7.3.1)
                extensionsList.add(
                    derSequence(
                        derOid(intArrayOf(2, 5, 29, 37)),
                        derOctetString(derSequence(derOid(intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1))))
                    )
                )
                // SubjectAltName (2.5.29.17)
                if (!sanHost.isNullOrBlank()) {
                    val sanEntries = ArrayList<ByteArray>()
                    val ipBytes = runCatching {
                        if (isLiteralIp(sanHost)) InetAddress.getByName(sanHost).address else null
                    }.getOrNull()
                    if (ipBytes != null) {
                        sanEntries.add(derImplicitPrimitive(7, ipBytes))
                    } else {
                        sanEntries.add(derImplicitPrimitive(2, sanHost.toByteArray(Charsets.US_ASCII)))
                        if (sanHost.count { it == '.' } >= 2 && !sanHost.startsWith("*.")) {
                            val wildcard = "*." + sanHost.substringAfter('.')
                            sanEntries.add(derImplicitPrimitive(2, wildcard.toByteArray(Charsets.US_ASCII)))
                        }
                    }
                    extensionsList.add(
                        derSequence(
                            derOid(intArrayOf(2, 5, 29, 17)),
                            derOctetString(derSequence(*sanEntries.toTypedArray()))
                        )
                    )
                }
            }

            val tbsCert = derSequence(
                derExplicit(0, derInteger(BigInteger.valueOf(2))), // v3
                derInteger(serial),
                sigAlgId,
                encodeDn(issuerDn),
                derSequence(encodeUtcOrGeneralizedTime(notBefore), encodeUtcOrGeneralizedTime(notAfter)),
                encodeDn(subjectDn),
                subjectPublicKeyDer, // Already SubjectPublicKeyInfo DER from PublicKey.encoded
                derExplicit(3, derSequence(*extensionsList.toTypedArray()))
            )

            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(signingKey, random)
            signer.update(tbsCert)
            val sigBytes = signer.sign()

            return derSequence(
                tbsCert,
                sigAlgId,
                derBitString(sigBytes, unusedBits = 0)
            )
        }

        private fun isLiteralIp(host: String): Boolean {
            if (host.contains(':')) return true
            val parts = host.split('.')
            return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
        }

        private fun encodeDn(dn: String): ByteArray {
            val rdns = dn.split(',').mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val k = part.substring(0, idx).trim().uppercase(Locale.US)
                val v = part.substring(idx + 1).trim()
                val oid = when (k) {
                    "CN" -> intArrayOf(2, 5, 4, 3)
                    "O" -> intArrayOf(2, 5, 4, 10)
                    "C" -> intArrayOf(2, 5, 4, 6)
                    else -> intArrayOf(2, 5, 4, 3)
                }
                val valTag = if (k == "C") 0x13 else 0x0C // PrintableString vs UTF8String
                val attrTypeAndValue = derSequence(derOid(oid), derTag(valTag, v.toByteArray(Charsets.UTF_8)))
                derSet(attrTypeAndValue)
            }
            return derSequence(*rdns.toTypedArray())
        }

        private fun encodeUtcOrGeneralizedTime(date: Date): ByteArray {
            val year = SimpleDateFormat("yyyy", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(date).toInt()
            return if (year in 1950..2049) {
                val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                derTag(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
            } else {
                val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                derTag(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII))
            }
        }

        private fun derTag(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            writeDerLength(out, content.size)
            out.write(content)
            return out.toByteArray()
        }

        private fun derSequence(vararg items: ByteArray): ByteArray {
            val body = ByteArrayOutputStream()
            items.forEach { body.write(it) }
            return derTag(0x30, body.toByteArray())
        }

        private fun derSet(vararg items: ByteArray): ByteArray {
            val body = ByteArrayOutputStream()
            items.forEach { body.write(it) }
            return derTag(0x31, body.toByteArray())
        }

        private fun derExplicit(tagNum: Int, item: ByteArray): ByteArray =
            derTag(0xA0 or tagNum, item)

        private fun derImplicitPrimitive(tagNum: Int, content: ByteArray): ByteArray =
            derTag(0x80 or tagNum, content)

        private fun derInteger(value: BigInteger): ByteArray =
            derTag(0x02, value.toByteArray())

        private fun derBooleanTrue(): ByteArray =
            derTag(0x01, byteArrayOf(0xFF.toByte()))

        private fun derOctetString(content: ByteArray): ByteArray =
            derTag(0x04, content)

        private fun derBitString(bytes: ByteArray, unusedBits: Int): ByteArray {
            val content = ByteArray(bytes.size + 1)
            content[0] = unusedBits.toByte()
            System.arraycopy(bytes, 0, content, 1, bytes.size)
            return derTag(0x03, content)
        }

        private fun derOid(components: IntArray): ByteArray {
            val body = ByteArrayOutputStream()
            body.write(components[0] * 40 + components[1])
            for (i in 2 until components.size) {
                var v = components[i]
                val enc = ByteArrayOutputStream()
                enc.write(v and 0x7F)
                v = v ushr 7
                while (v > 0) {
                    enc.write((v and 0x7F) or 0x80)
                    v = v ushr 7
                }
                val bytes = enc.toByteArray()
                for (j in bytes.lastIndex downTo 0) {
                    body.write(bytes[j].toInt())
                }
            }
            return derTag(0x06, body.toByteArray())
        }

        private fun writeDerLength(out: ByteArrayOutputStream, len: Int) {
            if (len < 128) {
                out.write(len)
            } else {
                val stack = ByteArrayOutputStream()
                var v = len
                while (v > 0) {
                    stack.write(v and 0xFF)
                    v = v ushr 8
                }
                val bytes = stack.toByteArray()
                out.write(0x80 or bytes.size)
                for (i in bytes.lastIndex downTo 0) {
                    out.write(bytes[i].toInt())
                }
            }
        }
    }
}
