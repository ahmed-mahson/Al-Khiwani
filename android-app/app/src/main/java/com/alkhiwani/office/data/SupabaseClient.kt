package com.alkhiwani.office.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SupabaseConfig {
    const val URL = "https://zdwacgfyjqmlfgettzrv.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_rq8nQuQb2kC-kjx-xnx38A_vWcsF9zP"
    const val DOCUMENTS_BUCKET = "documents"
}

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String
)

class SupabaseException(val statusCode: Int, val serverMessage: String) :
    Exception("Supabase [$statusCode]: $serverMessage")

/**
 * Small typed REST client for Supabase (Auth + PostgREST).
 *
 * It deliberately uses HttpURLConnection + org.json so the app keeps building
 * without extra Gradle dependencies. The same calls map 1:1 to supabase-kt:
 * select -> from().select(), insert -> from().insert(), rpc -> rpc().
 */
class SupabaseClient(context: Context) {

    private val appContext = context.applicationContext

    private val prefs =
        appContext.getSharedPreferences("alkhiwani_session", Context.MODE_PRIVATE)

    /**
     * Marker stored outside the backup set. A reinstalled app can get its
     * SharedPreferences restored by Android, but this file is never restored,
     * so a restored session is detected and discarded instead of auto-login.
     */
    private val installMarker = File(appContext.noBackupFilesDir, "alkhiwani_install.id")

    /** Small persistent cache that turns a username/phone into the internal login e-mail. */
    private val loginPrefs =
        appContext.getSharedPreferences("alkhiwani_login_cache", Context.MODE_PRIVATE)

    /** Identifier + password kept when "حفظ تسجيل الدخول" is enabled. */
    private val savedLoginPrefs =
        appContext.getSharedPreferences("alkhiwani_saved_login", Context.MODE_PRIVATE)

    /** The last identifier/password saved by "حفظ تسجيل الدخول", if any. */
    fun savedLogin(): Pair<String, String>? {
        val identifier = savedLoginPrefs.getString("identifier", null) ?: return null
        val stored = savedLoginPrefs.getString("password", null) ?: return null
        val password = SecureStore.decrypt(stored) ?: return null
        return identifier to password
    }

    fun saveLogin(identifier: String, password: String) {
        // The password is never stored in clear text: AES/GCM with a key that
        // lives in the Android Keystore.
        val encrypted = SecureStore.encrypt(password) ?: return
        savedLoginPrefs.edit()
            .putString("identifier", identifier)
            .putString("password", encrypted)
            .apply()
    }

    fun clearSavedLogin() {
        savedLoginPrefs.edit().clear().apply()
    }

    /**
     * Identifier (username or phone) of the last cached account, used to
     * prefill the login screen when no credentials were saved explicitly.
     */
    fun lastKnownIdentifier(): String? {
        val prefs = appContext.getSharedPreferences("alkhiwani_portal_cache", Context.MODE_PRIVATE)
        val profiles = prefs.all.entries
            .filter { it.key.startsWith("u_") && it.key.endsWith("_profile") }
            .mapNotNull { it.value as? String }
        if (profiles.size != 1) return null
        val obj = runCatching { JSONObject(profiles.first()) }.getOrNull() ?: return null
        return obj.optString("username").ifBlank { obj.optString("phone") }.ifBlank { null }
    }

    @Volatile
    private var loginCache: MutableMap<String, String> = HashMap()

    @Volatile
    var session: SupabaseSession? = readSession()
        private set

    private fun readSession(): SupabaseSession? {
        if (!installMarker.exists()) {
            // First run on this installation: create the marker and never trust
            // session data that may have arrived from a backup.
            runCatching { installMarker.writeText(UUID.randomUUID().toString()) }
            prefs.edit().clear().apply()
            return null
        }
        val token = prefs.getString("access_token", null) ?: return null
        val refresh = prefs.getString("refresh_token", null) ?: return null
        val userId = prefs.getString("user_id", null) ?: return null
        val email = prefs.getString("email", "") ?: ""
        return SupabaseSession(token, refresh, userId, email)
    }

    private fun persist(session: SupabaseSession): SupabaseSession {
        prefs.edit()
            .putString("access_token", session.accessToken)
            .putString("refresh_token", session.refreshToken)
            .putString("user_id", session.userId)
            .putString("email", session.email)
            .apply()
        this.session = session
        return session
    }

    private fun clearSession() {
        prefs.edit().clear().apply()
        session = null
    }

    fun clearSavedSession(keepInMemory: Boolean = false) {
        prefs.edit().clear().apply()
        if (!keepInMemory) session = null
    }

    suspend fun signIn(identifier: String, password: String): SupabaseSession =
        withContext(Dispatchers.IO) {
            val trimmed = identifier.trim()
            val loginEmail = if (trimmed.contains("@")) {
                trimmed
            } else {
                resolveLogin(trimmed) ?: throw SupabaseException(404, "IDENTIFIER_NOT_FOUND")
            }
            val payload = JSONObject()
                .put("email", loginEmail)
                .put("password", password)
                .toString()
            val response = request(
                method = "POST",
                path = "/auth/v1/token?grant_type=password",
                body = payload,
                authenticated = false
            )
            persist(parseSession(JSONObject(response)))
        }

    /**
     * Creates an account from a username, a phone number and a password.
     * The account is created with status "pending" until an admin approves it.
     * The internal e-mail is generated by the database and never shown.
     */
    suspend fun register(username: String, phone: String, password: String) =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("p_username", username.trim())
                .put("p_phone", phone.trim())
                .put("p_password", password)
                .toString()
            request(
                method = "POST",
                path = "/rest/v1/rpc/register_user",
                body = payload,
                authenticated = false
            )
        }

    /** Returns the internal login e-mail for a username or phone number. */
    suspend fun resolveLogin(identifier: String): String? =
        withContext(Dispatchers.IO) {
            val key = identifier.trim().lowercase()
            loginCache[key]?.let { return@withContext it }
            loginPrefs.getString("login_$key", null)?.let {
                loginCache[key] = it
                return@withContext it
            }
            val payload = JSONObject().put("p_identifier", identifier.trim()).toString()
            val text = request(
                method = "POST",
                path = "/rest/v1/rpc/resolve_login",
                body = payload,
                authenticated = false
            )
            val value = JSONTokener(text).nextValue()
            val email = if (value == JSONObject.NULL) null else value.toString()
            if (!email.isNullOrBlank()) {
                loginCache[key] = email
                loginPrefs.edit().putString("login_$key", email).apply()
            }
            email
        }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        runCatching {
            request(
                method = "POST",
                path = "/auth/v1/logout",
                body = "{}",
                authenticated = true
            )
        }
        clearSession()
    }

    suspend fun updatePassword(newPassword: String) = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("password", newPassword).toString()
        request(
            method = "PUT",
            path = "/auth/v1/user",
            body = payload,
            authenticated = true
        )
    }

    suspend fun update(table: String, query: String, payload: JSONObject): JSONArray =
        withContext(Dispatchers.IO) {
            JSONArray(
                request(
                    method = "PATCH",
                    path = "/rest/v1/$table?$query",
                    body = payload.toString(),
                    authenticated = true,
                    prefer = "return=representation"
                )
            )
        }

    suspend fun deleteRow(table: String, query: String) = withContext(Dispatchers.IO) {
        request(
            method = "DELETE",
            path = "/rest/v1/$table?$query",
            body = null,
            authenticated = true
        )
    }

    /** Uploads raw bytes to the private documents bucket (path uses forward slashes). */
    suspend fun uploadObject(
        path: String,
        bytes: ByteArray,
        contentType: String,
        onProgress: ((Float) -> Unit)? = null
    ): String =
        withContext(Dispatchers.IO) {
            val encoded = encodePath(path)
            requestBytes(
                method = "POST",
                path = "/storage/v1/object/${SupabaseConfig.DOCUMENTS_BUCKET}/$encoded",
                bytes = bytes,
                contentType = contentType,
                extraHeaders = mapOf("x-upsert" to "true"),
                onProgress = onProgress
            )
        }

    /** Returns a temporary signed URL that the device can open/download. */
    suspend fun createSignedUrl(path: String, expiresIn: Int = 3600): String =
        withContext(Dispatchers.IO) {
            val encoded = encodePath(path)
            val body = JSONObject().put("expiresIn", expiresIn).toString()
            val text = request(
                method = "POST",
                path = "/storage/v1/object/sign/${SupabaseConfig.DOCUMENTS_BUCKET}/$encoded",
                body = body,
                authenticated = true
            )
            val signed = JSONObject(text).optString("signedURL")
            when {
                signed.startsWith("http") -> signed
                signed.startsWith("/storage/v1") -> SupabaseConfig.URL + signed
                else -> SupabaseConfig.URL + "/storage/v1" + signed.trimStart('/').let { "/$it" }
            }
        }

    suspend fun deleteObject(path: String) = withContext(Dispatchers.IO) {
        request(
            method = "DELETE",
            path = "/storage/v1/object/${SupabaseConfig.DOCUMENTS_BUCKET}/${encodePath(path)}",
            body = null,
            authenticated = true
        )
    }

    /**
     * Downloads a stored object with the signed-in session, so Storage RLS
     * decides access (the owner, staff, or a linked case client).
     */
    suspend fun downloadObject(path: String): ByteArray = withContext(Dispatchers.IO) {
        val usedToken = session?.accessToken ?: SupabaseConfig.PUBLISHABLE_KEY
        val connection = (
            URL(
                SupabaseConfig.URL + "/storage/v1/object/" +
                    "${SupabaseConfig.DOCUMENTS_BUCKET}/${encodePath(path)}"
            ).openConnection() as HttpURLConnection
            ).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $usedToken")
        }
        try {
            val code = connection.responseCode
            if (code == 401 && refreshSession(usedToken)) {
                connection.disconnect()
                return@withContext downloadObject(path)
            }
            if (code !in 200..299) {
                val error = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw SupabaseException(code, error)
            }
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun encodePath(path: String): String = path.trimStart('/')
        .split('/')
        .joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    suspend fun select(table: String, query: String = "select=*"): JSONArray =
        withContext(Dispatchers.IO) {
            JSONArray(
                request(
                    method = "GET",
                    path = "/rest/v1/$table?$query",
                    body = null,
                    authenticated = true
                )
            )
        }

    suspend fun insert(table: String, payload: JSONObject): JSONArray =
        withContext(Dispatchers.IO) {
            JSONArray(
                request(
                    method = "POST",
                    path = "/rest/v1/$table",
                    body = payload.toString(),
                    authenticated = true,
                    prefer = "return=representation"
                )
            )
        }

    suspend fun upsert(table: String, payload: JSONObject): JSONArray =
        withContext(Dispatchers.IO) {
            JSONArray(
                request(
                    method = "POST",
                    path = "/rest/v1/$table",
                    body = payload.toString(),
                    authenticated = true,
                    prefer = "resolution=merge-duplicates,return=representation"
                )
            )
        }

    suspend fun rpc(
        function: String,
        payload: JSONObject = JSONObject(),
        authenticated: Boolean = true
    ): String =
        withContext(Dispatchers.IO) {
            request(
                method = "POST",
                path = "/rest/v1/rpc/$function",
                body = payload.toString(),
                authenticated = authenticated
            )
        }

    private fun parseSession(json: JSONObject): SupabaseSession {
        val accessToken = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val user = json.optJSONObject("user") ?: JSONObject()
        if (accessToken.isBlank()) {
            throw SupabaseException(200, "لم يتم إرجاع جلسة صالحة من الخادم.")
        }
        return SupabaseSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = user.optString("id"),
            email = user.optString("email")
        )
    }

    /**
     * Exchanges the stored refresh token for a new access token. Called
     * automatically when PostgREST answers 401 (expired access token).
     *
     * Supabase rotates refresh tokens on every use, so parallel requests that
     * all hit 401 must refresh only once: a lock serializes them and each caller
     * checks whether another request already replaced the token it used.
     */
    private val refreshLock = Any()

    private fun refreshSession(staleAccessToken: String?): Boolean {
        synchronized(refreshLock) {
            val current = session ?: return false
            // Another request refreshed the session while this one was waiting.
            if (staleAccessToken != null && current.accessToken != staleAccessToken) return true
            if (current.refreshToken.isBlank()) return false
            return try {
                val payload = JSONObject().put("refresh_token", current.refreshToken).toString()
                val response = request(
                    method = "POST",
                    path = "/auth/v1/token?grant_type=refresh_token",
                    body = payload,
                    authenticated = false,
                    prefer = null,
                    allowRefresh = false
                )
                persist(parseSession(JSONObject(response)))
                true
            } catch (e: Exception) {
                // A network failure must never sign the user out: keep the
                // session and retry later. Only an explicit server rejection
                // of the refresh token drops it.
                val rejected = e is SupabaseException && e.statusCode in listOf(400, 401)
                if (rejected && session?.refreshToken == current.refreshToken) clearSession()
                false
            }
        }
    }

    private fun request(
        method: String,
        path: String,
        body: String?,
        authenticated: Boolean,
        prefer: String? = null,
        allowRefresh: Boolean = true,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val bearer =
            if (authenticated) session?.accessToken ?: SupabaseConfig.PUBLISHABLE_KEY
            else SupabaseConfig.PUBLISHABLE_KEY
        val connection = (URL(SupabaseConfig.URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $bearer")
            setRequestProperty("Accept", "application/json")
            if (prefer != null) setRequestProperty("Prefer", prefer)
            extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }

        return try {
            if (body != null) {
                connection.outputStream.use { output ->
                    output.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code == 401 && authenticated && allowRefresh && refreshSession(bearer)) {
                connection.disconnect()
                return request(method, path, body, authenticated, prefer, allowRefresh = false, extraHeaders = extraHeaders)
            }
            if (code !in 200..299) {
                throw SupabaseException(code, text)
            }
            text
        } finally {
            connection.disconnect()
        }
    }

    private fun requestBytes(
        method: String,
        path: String,
        bytes: ByteArray,
        contentType: String,
        allowRefresh: Boolean = true,
        extraHeaders: Map<String, String> = emptyMap(),
        onProgress: ((Float) -> Unit)? = null
    ): String {
        val bearer = session?.accessToken ?: SupabaseConfig.PUBLISHABLE_KEY
        val connection = (URL(SupabaseConfig.URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 120_000
            setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $bearer")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", contentType)
            // Stream the body straight to the socket: no second full copy of
            // the file in memory, which makes large uploads much faster.
            setFixedLengthStreamingMode(bytes.size)
            extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            doOutput = true
        }

        return try {
            connection.outputStream.use { output ->
                val chunk = 64 * 1024
                var sent = 0
                while (sent < bytes.size) {
                    val count = minOf(chunk, bytes.size - sent)
                    output.write(bytes, sent, count)
                    sent += count
                    onProgress?.invoke(sent.toFloat() / bytes.size.coerceAtLeast(1))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code == 401 && allowRefresh && refreshSession(bearer)) {
                connection.disconnect()
                return requestBytes(method, path, bytes, contentType, allowRefresh = false, extraHeaders = extraHeaders, onProgress = onProgress)
            }
            if (code !in 200..299) {
                throw SupabaseException(code, text)
            }
            text
        } finally {
            connection.disconnect()
        }
    }
}

/** Encrypts small secrets with an AES/GCM key held by the Android Keystore. */
private object SecureStore {
    private const val KEY_ALIAS = "alkhiwani_saved_login"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val body = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        "$iv:$body"
    }.getOrNull()

    fun decrypt(stored: String): String? = runCatching {
        val parts = stored.split(':', limit = 2)
        if (parts.size != 2) return@runCatching null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE, key(),
            GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP))
        )
        String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()
}
