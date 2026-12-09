package health.athletedata.app

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Der athletedata-API-Key liegt verschlüsselt in den App-Einstellungen. Der Schlüssel dazu steckt im
 * Android-Keystore (Hardware, wenn vorhanden) und lässt sich nicht vom Gerät kopieren – selbst wer die
 * Einstellungsdatei ausliest (Root, Backup-Trick), bekommt nur Datensalat.
 */
object ApiKey {
    private const val PLAIN = "api_key"
    private const val ENC = "api_key_enc"
    private const val ALIAS = "atmeo_api_key"

    fun load(p: SharedPreferences): String {
        p.getString(ENC, null)?.let { enc -> return runCatching { decrypt(enc) }.getOrDefault("") }
        val plain = p.getString(PLAIN, "").orEmpty()
        if (plain.isNotBlank()) save(p, plain)          // alte, unverschlüsselte Ablage einmalig umstellen
        return plain
    }

    fun save(p: SharedPreferences, key: String) {
        val k = key.trim()
        val enc = if (k.isEmpty()) null else runCatching { encrypt(k) }.getOrNull()
        p.edit().apply {
            if (enc != null) { putString(ENC, enc); remove(PLAIN) }
            else { remove(ENC); if (k.isEmpty()) remove(PLAIN) else putString(PLAIN, k) }   // ohne Keystore (Tests): Klartext
        }.apply()
    }

    fun isSet(p: SharedPreferences) = p.contains(ENC) || p.getString(PLAIN, "").orEmpty().isNotBlank()

    /** Kurzer, nicht umkehrbarer Fingerabdruck – zum Vergleichen, ohne den Key selbst zu speichern. */
    fun fingerprint(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.trim().toByteArray()).joinToString("") { "%02x".format(it) }

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    private fun encrypt(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val out = c.iv + c.doFinal(s.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(s: String): String {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, b, 0, 12)) }
        return String(c.doFinal(b, 12, b.size - 12))
    }
}
