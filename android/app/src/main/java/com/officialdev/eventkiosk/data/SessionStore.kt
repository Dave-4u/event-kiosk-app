package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import android.annotation.SuppressLint // v1.3: lets us keep commit() on purpose (see SessionStore)
import android.content.Context // to open the app's private settings file
import android.content.SharedPreferences // a small private key/value file
import android.security.keystore.KeyGenParameterSpec // describes the secret key we ask Android to make
import android.security.keystore.KeyProperties // names for AES, GCM, encrypt/decrypt
import android.util.Base64 // turns bytes into text that fits in the settings file
import kotlinx.serialization.Serializable // marks the saved shape as JSON-able
import java.security.KeyStore // Android's locked box for secret keys
import javax.crypto.Cipher // does the actual encrypting
import javax.crypto.KeyGenerator // makes a new secret key
import javax.crypto.SecretKey // a secret key
import javax.crypto.spec.GCMParameterSpec // the extra settings AES-GCM needs to decrypt

/** v1.3: what we keep on the phone so people stay signed in after closing the app. Never a password. */
@Serializable // can be turned into JSON
data class SavedSession( // the saved sign-in
    val token: String, // the login token the server gave us
    val user: User? = null, // staff/admin details (name, email, role), if it's a staff sign-in
    val guest: Guest? = null, // the guest's seat details, if it's a guest sign-in
) // end of SavedSession

/** v1.3: locks and unlocks text. The real one uses Android's Keystore; tests can pass a simple one. */
interface Sealer { // two small jobs
    fun seal(plain: String): String? // lock some text; null if locking isn't possible on this phone
    fun open(sealed: String): String? // unlock it again; null if it can't be unlocked (for example the key is gone)
} // end of Sealer

/**
 * v1.3: AES-256-GCM with a key that lives inside Android's Keystore. The key never leaves the phone's secure storage,
 * so the saved token is useless if the settings file is copied off the phone. If the Keystore isn't available,
 * seal() returns null and we simply don't remember the sign-in (safer than saving it unlocked).
 */
class KeystoreSealer(private val alias: String = "kiosk_session_key") : Sealer { // one key, under a fixed name
    private fun key(): SecretKey { // finds our key, or makes it the first time
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) } // open Android's key box
        (ks.getKey(alias, null) as? SecretKey)?.let { return it } // already made: use it
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore") // ask the key box to make an AES key
        gen.init( // what kind of key
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT) // for locking and unlocking
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM) // GCM also notices if the saved text was tampered with
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE) // GCM needs no padding
                .setKeySize(256) // AES-256
                .build() // the description
        ) // end of init
        return gen.generateKey() // make it (it stays inside the key box)
    } // end of key

    override fun seal(plain: String): String? = runCatching { // any Keystore trouble -> null
        val c = Cipher.getInstance("AES/GCM/NoPadding") // AES in GCM mode
        c.init(Cipher.ENCRYPT_MODE, key()) // Android picks a fresh random IV each time
        val out = c.doFinal(plain.toByteArray(Charsets.UTF_8)) // the locked bytes
        Base64.encodeToString(c.iv + out, Base64.NO_WRAP) // save the IV in front so we can unlock later
    }.getOrNull() // end of seal

    override fun open(sealed: String): String? = runCatching { // a wrong key or changed text -> null
        val all = Base64.decode(sealed, Base64.NO_WRAP) // back to bytes
        val c = Cipher.getInstance("AES/GCM/NoPadding") // same mode
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12)) // the first 12 bytes are the IV
        String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8) // unlock the rest
    }.getOrNull() // end of open
} // end of KeystoreSealer

/** v1.3: saves, loads and forgets the signed-in session. It survives the app being closed or killed, until Sign out. */
@SuppressLint("ApplySharedPref") // we want commit(): the sign-in must be on disk before the phone can kill the app
class SessionStore(private val prefs: SharedPreferences, private val sealer: Sealer) { // a private file + a lock
    fun save(session: SavedSession) { // remember this sign-in
        val sealed = sealer.seal(KioskJson.encodeToString(SavedSession.serializer(), session)) // turn it into JSON and lock it
        if (sealed == null) { clear(); return } // can't lock it on this phone: remember nothing rather than save it open
        prefs.edit().putString(KEY, sealed).commit() // commit() writes it to disk now, so a sudden kill can't lose it
    } // end of save

    fun load(): SavedSession? { // the saved sign-in, or null
        val sealed = prefs.getString(KEY, null) ?: return null // nothing saved
        val json = sealer.open(sealed) ?: run { clear(); return null } // can't unlock it (key gone): forget it
        return runCatching { KioskJson.decodeFromString(SavedSession.serializer(), json) }.getOrNull() // back into Kotlin, or null if it looks wrong
    } // end of load

    fun clear() { prefs.edit().remove(KEY).commit() } // Sign out: forget it now

    companion object { // shared helpers
        private const val KEY = "session" // the name in the settings file
        fun forApp(context: Context): SessionStore = SessionStore( // the real store used by the app
            context.getSharedPreferences("kiosk_session", Context.MODE_PRIVATE), // a private file only this app can read (not backed up: see the manifest)
            KeystoreSealer(), // locked with a Keystore key
        ) // end of SessionStore
    } // end of companion
} // end of SessionStore
