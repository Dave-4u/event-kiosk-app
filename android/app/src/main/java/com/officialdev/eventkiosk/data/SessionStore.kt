package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

import android.annotation.SuppressLint // lets us keep commit() on purpose (see SessionStore)
import android.content.Context // to open the app's private settings file
import android.content.SharedPreferences // a small private key/value file
import android.security.keystore.KeyGenParameterSpec // describes the secret key we ask Android to make
import android.security.keystore.KeyProperties // names for AES, GCM, encrypt/decrypt
import android.util.Base64 // turns bytes into text that fits in the settings file
import android.util.Log // v1.3.1: writes the real Keystore error to logcat (never the token)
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
 * AES-256-GCM with a key that lives inside Android's Keystore. The key never leaves the phone's secure storage.
 * v1.3.1 changes, after Dave was signed out on his Infinix:
 *  - the real error is written to logcat (tag "EventKiosk") instead of being silently swallowed;
 *  - an existing key is NEVER replaced: if the alias exists but can't be read, we fail (and the store falls back) instead;
 *  - the IV length is saved with the locked text ("v2." format), so we never assume 12 bytes;
 *  - the 1.3.0 format (12-byte IV in front, no "v2.") can still be read, so nobody is signed out by this update.
 */
class KeystoreSealer( // start of KeystoreSealer
    private val alias: String = "kiosk_session_key", // the key's name inside the Keystore
    private val keyProvider: (() -> SecretKey)? = null, // tests pass a plain AES key here; the app leaves it empty (= Android Keystore)
) : Sealer { // it is a Sealer
    private fun key(): SecretKey { // finds our key, or makes it the very first time
        keyProvider?.let { return it() } // tests: use the key they gave us
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) } // open Android's key box
        if (ks.containsAlias(alias)) { // a key with our name already exists
            val existing = ks.getKey(alias, null) // try to read it
            return existing as? SecretKey // use it if it really is our secret key...
                ?: throw IllegalStateException("Keystore alias exists but is not a readable secret key") // ...otherwise fail; never overwrite it
        } // end of existing key
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore") // ask the key box to make an AES key
        gen.init( // what kind of key
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT) // for locking and unlocking
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM) // GCM also notices if the saved text was tampered with
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE) // GCM needs no padding
                .setKeySize(256) // AES-256
                .build() // the description
        ) // end of init
        return gen.generateKey() // make it (only reached when no key with this name exists)
    } // end of key

    override fun seal(plain: String): String? = try { // any Keystore trouble -> null (and a log line)
        val c = Cipher.getInstance(TRANSFORM) // AES in GCM mode
        c.init(Cipher.ENCRYPT_MODE, key()) // Android picks a fresh random IV each time
        val iv = c.iv // the IV it picked (usually 12 bytes, but we don't assume)
        val out = c.doFinal(plain.toByteArray(Charsets.UTF_8)) // the locked bytes
        V2 + Base64.encodeToString(byteArrayOf(iv.size.toByte()) + iv + out, Base64.NO_WRAP) // "v2." + [IV length][IV][locked bytes]
    } catch (e: Exception) { // the Keystore said no
        Log.w(TAG, "Keystore could not lock the sign-in: ${e.javaClass.simpleName}: ${e.message}", e) // the real reason (no token in it)
        null // the store will fall back to its private file
    } // end of seal

    override fun open(sealed: String): String? = try { // a wrong key or changed text -> null (and a log line)
        val v2 = sealed.startsWith(V2) // the 1.3.1 format?
        val all = Base64.decode(if (v2) sealed.removePrefix(V2) else sealed, Base64.NO_WRAP) // back to bytes
        val ivLen = if (v2) all[0].toInt() else 12 // 1.3.1 saves the IV length; 1.3.0 always used 12
        val start = if (v2) 1 else 0 // where the IV begins
        require(ivLen in 12..16 && all.size > start + ivLen) { "bad saved sign-in layout" } // refuse nonsense instead of crashing
        val c = Cipher.getInstance(TRANSFORM) // same mode
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, start, ivLen)) // the IV, read from where we saved it
        String(c.doFinal(all, start + ivLen, all.size - start - ivLen), Charsets.UTF_8) // unlock the rest
    } catch (e: Exception) { // the Keystore said no
        Log.w(TAG, "Keystore could not unlock the sign-in: ${e.javaClass.simpleName}: ${e.message}", e) // the real reason (no token in it)
        null // the store decides what to do
    } // end of open

    private companion object { // fixed values
        const val TRANSFORM = "AES/GCM/NoPadding" // the cipher we use
        const val V2 = "v2." // marks the 1.3.1 layout (Base64 never contains a dot, so it can't be confused with 1.3.0)
        const val TAG = "EventKiosk" // logcat tag
    } // end of companion
} // end of KeystoreSealer

/**
 * Saves, loads and forgets the signed-in session. It survives the app being closed or killed, until Sign out.
 * v1.3.1: if the Keystore can't lock it, the sign-in is still kept in this app-private, not-backed-up file
 * (marked "plain:") instead of being thrown away. A locked save is double-checked by unlocking it straight away.
 * A save that can't be unlocked later is kept (not deleted), so a Keystore hiccup at start-up can't sign anyone out.
 */
@SuppressLint("ApplySharedPref") // we want commit(): the sign-in must be on disk before the phone can kill the app
class SessionStore(private val prefs: SharedPreferences, private val sealer: Sealer) { // a private file + a lock
    /** How the last save was stored: "locked", "plain" (Keystore failed) or "none". Shown nowhere; handy in tests and logs. */
    var lastSaveMode: String = "none"; private set // v1.3.1: for tests and diagnostics

    fun save(session: SavedSession) { // remember this sign-in
        val json = KioskJson.encodeToString(SavedSession.serializer(), session) // turn it into JSON
        val sealed = sealer.seal(json) // try to lock it with the Keystore
        val locked = sealed != null && sealer.open(sealed) == json // v1.3.1: only trust the lock if it unlocks again right now
        if (locked) { // the Keystore works on this phone
            prefs.edit().putString(KEY, LOCKED + sealed).commit() // commit() writes it to disk now, so a sudden kill can't lose it
            lastSaveMode = "locked" // remember how we saved it
        } else { // the Keystore failed (the reason is already in logcat)
            Log.w(TAG, "Keystore unavailable; keeping the sign-in in the app's private file instead") // say which path we took
            prefs.edit().putString(KEY, PLAIN + json).commit() // still private to this app and never backed up (see the manifest)
            lastSaveMode = "plain" // remember how we saved it
        } // end of if
    } // end of save

    fun load(): SavedSession? { // the saved sign-in, or null
        val raw = prefs.getString(KEY, null) ?: return null // nothing saved
        val json = when { // which way was it saved?
            raw.startsWith(PLAIN) -> raw.removePrefix(PLAIN) // the Keystore fallback
            raw.startsWith(LOCKED) -> sealer.open(raw.removePrefix(LOCKED)) // the normal locked save
            else -> sealer.open(raw) // a save from 1.3.0 (no marker), still locked with the same key
        } ?: run { // couldn't unlock it
            Log.w(TAG, "Saved sign-in could not be unlocked; keeping it for the next try") // don't delete: it may work next start
            return null // show the first screen for now
        } // end of unlock
        return runCatching { KioskJson.decodeFromString(SavedSession.serializer(), json) } // back into Kotlin
            .onFailure { Log.w(TAG, "Saved sign-in is not in a shape we understand: ${it.javaClass.simpleName}") } // note why (no token)
            .getOrNull() // or null if it looks wrong
    } // end of load

    fun clear() { prefs.edit().remove(KEY).commit() } // Sign out: forget it now

    companion object { // shared helpers
        private const val KEY = "session" // the name in the settings file
        private const val LOCKED = "locked:" // v1.3.1: marks a Keystore-locked save
        private const val PLAIN = "plain:" // v1.3.1: marks the private-file fallback
        private const val TAG = "EventKiosk" // logcat tag
        fun forApp(context: Context): SessionStore = SessionStore( // the real store used by the app
            context.getSharedPreferences("kiosk_session", Context.MODE_PRIVATE), // a private file only this app can read (not backed up: see the manifest)
            KeystoreSealer(), // locked with a Keystore key
        ) // end of SessionStore
    } // end of companion
} // end of SessionStore
