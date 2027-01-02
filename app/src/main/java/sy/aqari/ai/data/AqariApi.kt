package sy.aqari.ai.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Client for the existing Aqari backend. All authorization decisions remain server-side.
 * Session tokens are encrypted with an Android Keystore AES-GCM key before local storage.
 */
object AqariApi {
    private const val BASE_URL = "https://aqari-backend-b6sk.onrender.com"
    private const val PREFS = "aqari_secure_session"
    private const val TOKEN_KEY = "session_token"
    private const val KEY_ALIAS = "aqari.session.aes.v1"

    private fun installationDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("aqari_device_identity", Context.MODE_PRIVATE)
        val existing = prefs.getString("installation_id", null)
        if (!existing.isNullOrBlank()) return existing
        val created = java.util.UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString("installation_id", created).apply()
        return created
    }

    private fun secretKey(): SecretKey {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun saveSession(context: Context, token: String) {
        if (token.isBlank()) return
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(TOKEN_KEY, Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
    }

    fun clearSession(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(TOKEN_KEY).apply()
    }

    fun hasSession(context: Context): Boolean = sessionToken(context).isNotBlank()

    private fun sessionToken(context: Context): String {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN_KEY, null) ?: return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return ""
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, combined.copyOfRange(0, 12)))
            String(cipher.doFinal(combined.copyOfRange(12, combined.size)), Charsets.UTF_8)
        } catch (_: Exception) {
            clearSession(context)
            ""
        }
    }

    suspend fun request(
        context: Context,
        path: String,
        method: String = "GET",
        body: JSONObject? = null,
        authenticated: Boolean = false,
        readTimeoutMs: Int = 25000
    ): JSONObject = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12000
                readTimeout = readTimeoutMs
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Aqari-Device-Id", installationDeviceId(context))
                setRequestProperty("X-Aqari-Platform", "android")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                if (authenticated) {
                    val token = sessionToken(context)
                    if (token.isBlank()) return@withContext JSONObject().put("_error", "سجّل الدخول أولاً")
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = if (raw.isBlank()) JSONObject() else runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
            if (code !in 200..299) {
                json.put("_http_status", code)
                if (!json.has("_error")) json.put("_error", json.optString("error", "تعذر الاتصال بالخدمة"))
            }
            json
        } catch (_: Exception) {
            JSONObject().put("_error", "تعذر الاتصال بالخدمة حالياً. تحقق من الإنترنت وحاول مجدداً.")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun login(context: Context, phone: String, password: String): JSONObject {
        val result = request(context, "/api/login", "POST", JSONObject().put("phone", normalizePhone(phone)).put("password", password))
        if (result.optBoolean("success")) saveSession(context, result.optString("token"))
        return result
    }

    suspend fun sendOtp(context: Context, phone: String, purpose: String = "register"): JSONObject =
        request(context, "/api/send-otp", "POST", JSONObject().put("phone", normalizePhone(phone)).put("purpose", purpose))

    suspend fun register(context: Context, phone: String, verificationId: String, code: String, password: String, name: String, governorate: String, accountType: String, legalConsent: Boolean, referralCode: String = ""): JSONObject {
        val payload = JSONObject()
            .put("phone", normalizePhone(phone)).put("verificationId", verificationId).put("code", code)
            .put("password", password).put("name", name).put("governorate", governorate).put("accountType", accountType)
            .put("legalConsent", legalConsent)
        if (referralCode.isNotBlank()) payload.put("referralCode", referralCode.trim().uppercase())
        val result = request(context, "/api/register", "POST", payload)
        if (result.optBoolean("success")) saveSession(context, result.optString("token"))
        return result
    }

    suspend fun profile(context: Context): JSONObject = request(context, "/api/profile/get", "POST", JSONObject(), true)
    suspend fun saveGovernorate(context: Context, governorate: String): JSONObject =
        request(context, "/api/profile/governorate", "POST", JSONObject().put("governorate", governorate), true)
    suspend fun setAccountType(context: Context, accountType: String): JSONObject =
        request(context, "/api/profile/account-type", "POST", JSONObject().put("accountType", accountType), true)

    suspend fun accountDowngradeRequest(context: Context): JSONObject =
        request(context, "/api/profile/account-downgrade-request", authenticated = true)
    suspend fun submitAccountDowngradeRequest(context: Context, reason: String): JSONObject =
        request(context, "/api/profile/account-downgrade-request", "POST", JSONObject().put("reason", reason), true)
    suspend fun supportChatMediaUrl(mediaId: Long): String = "$BASE_URL/api/support-chat/media/$mediaId"

    suspend fun supportChatMediaDataUrl(context: Context, mediaId: Long): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("$BASE_URL/api/support-chat/media/$mediaId").openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 25000
                setRequestProperty("Authorization", "Bearer ${sessionToken(context)}")
                setRequestProperty("X-Aqari-Device-Id", installationDeviceId(context))
                setRequestProperty("X-Aqari-Platform", "android")
            }
            if (connection.responseCode !in 200..299) return@withContext ""
            val mime = connection.contentType?.substringBefore(";")?.takeIf { it.startsWith("image/") || it.startsWith("audio/") } ?: return@withContext ""
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > 5 * 1024 * 1024) return@withContext ""
            "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) { "" } finally { connection?.disconnect() }
    }
    suspend fun supportChatIceConfig(context: Context): JSONObject =
        request(context, "/api/support-chat/ice-config", authenticated = true)
    suspend fun startSupportCall(context: Context, threadId: Long, offerSdp: String): JSONObject =
        request(context, "/api/support-chat/threads/$threadId/calls", "POST", JSONObject().put("offer_sdp", offerSdp), true)
    suspend fun supportCall(context: Context, callId: Long, adminIceAfter: Int = 0): JSONObject =
        request(context, "/api/support-chat/calls/$callId?admin_ice_after=$adminIceAfter", authenticated = true)
    suspend fun sendSupportCallIce(context: Context, callId: Long, candidate: JSONObject): JSONObject =
        request(context, "/api/support-chat/calls/$callId/ice", "POST", JSONObject().put("candidate", candidate), true)
    suspend fun endSupportCall(context: Context, callId: Long): JSONObject =
        request(context, "/api/support-chat/calls/$callId/end", "POST", JSONObject(), true)
    suspend fun activateBusiness(context: Context, code: String, confirmConversion: Boolean): JSONObject =
        request(context, "/api/business/activate", "POST", JSONObject().put("code", code).put("convertToBusiness", confirmConversion), true)

    suspend fun agencies(context: Context, governorate: String = ""): JSONObject =
        request(context, "/api/agencies" + if (governorate.isBlank()) "" else "?region=" + java.net.URLEncoder.encode(governorate, "UTF-8"))
    suspend fun marketProperties(context: Context, query: String = ""): JSONObject =
        request(context, "/api/market/properties" + if (query.isBlank()) "" else "?q=" + java.net.URLEncoder.encode(query, "UTF-8"), authenticated = hasSession(context))
    suspend fun myProperties(context: Context): JSONObject =
        request(context, "/api/market/my-properties", authenticated = true)
    suspend fun publishProperty(context: Context, property: JSONObject): JSONObject =
        request(context, "/api/market/properties", "POST", property, true)
    suspend fun updateProperty(context: Context, id: Long, property: JSONObject): JSONObject =
        request(context, "/api/market/properties/$id", "PUT", property, true)
    suspend fun deleteProperty(context: Context, id: Long): JSONObject =
        request(context, "/api/market/properties/$id", "DELETE", authenticated = true)
    suspend fun updatePropertyStatus(context: Context, id: Long, status: String): JSONObject =
        request(context, "/api/market/properties/$id/status", "POST", JSONObject().put("status", status), true)
    suspend fun recordPropertyView(context: Context, id: Long): JSONObject =
        request(context, "/api/market/properties/$id/view", "POST", JSONObject())
    suspend fun contactProperty(context: Context, id: Long, method: String = "call"): JSONObject =
        request(
            context,
            "/api/market/properties/$id/contact",
            "POST",
            JSONObject().put("method", method),
            authenticated = true
        )
    suspend fun chat(context: Context, message: String, history: JSONArray = JSONArray()): JSONObject =
        request(context, "/api/chat", "POST", JSONObject().put("message", message).put("history", history), AqariApi.hasSession(context), 90000)
    suspend fun getChatSessions(context: Context, phone: String): JSONObject =
        request(context, "/api/get-sessions", "POST", JSONObject().put("phone", normalizePhone(phone)), true)

    suspend fun getSavedChat(context: Context, phone: String, sessionId: String): JSONObject =
        request(context, "/api/get-chat", "POST", JSONObject().put("phone", normalizePhone(phone)).put("sessionId", sessionId), true)

    suspend fun saveChatSession(context: Context, phone: String, sessionId: String, history: JSONArray, title: String): JSONObject =
        request(context, "/api/save-chat", "POST", JSONObject()
            .put("phone", normalizePhone(phone)).put("sessionId", sessionId)
            .put("history", history).put("title", title), true)

    suspend fun deleteChatSession(context: Context, phone: String, sessionId: String): JSONObject =
        request(context, "/api/clear-chat", "POST", JSONObject()
            .put("phone", normalizePhone(phone)).put("sessionId", sessionId), true)

    suspend fun chatMedia(
        context: Context, message: String, image: String = "", audio: String = "",
        audioMimeType: String = "audio/mp4", history: JSONArray = JSONArray()
    ): JSONObject {
        val body = JSONObject().put("message", message).put("history", history)
        if (image.isNotBlank()) body.put("image", image)
        if (audio.isNotBlank()) {
            body.put("audio", audio)
            body.put("audioMimeType", audioMimeType)
        }
        return request(context, "/api/chat", "POST", body, AqariApi.hasSession(context), 120000)
    }
    suspend fun registerDeviceToken(context: Context, token: String): JSONObject =
        request(context, "/api/notifications/device-token", "POST",
            JSONObject().put("token", token).put("platform", "android"), true)

    suspend fun notifications(context: Context): JSONObject = request(context, "/api/notifications", authenticated = true)
    suspend fun markNotificationRead(context: Context, id: Long): JSONObject =
        request(context, "/api/notifications/$id/read", "POST", JSONObject(), true)
    suspend fun markAllNotificationsRead(context: Context): JSONObject =
        request(context, "/api/notifications/read-all", "POST", JSONObject(), true)
    suspend fun exchangeRates(context: Context): JSONObject = request(context, "/api/get-rate")
    suspend fun claddingPrices(context: Context): JSONObject = request(context, "/api/cladding-prices")
    suspend fun createComplaint(
        context: Context, name: String, phone: String, subject: String, message: String,
        category: String = "مقترح", email: String = "", attachmentDataUrl: String = ""
    ): JSONObject = request(context, "/api/complaints", "POST", JSONObject()
        .put("name", name).put("phone", normalizePhone(phone)).put("subject", subject)
        .put("message", message).put("category", category).put("email", email)
        .put("attachment_data_url", attachmentDataUrl))

    suspend fun myComplaints(context: Context): JSONObject =
        request(context, "/api/my/complaints", authenticated = true)

    suspend fun supportChatThreads(context: Context): JSONObject =
        request(context, "/api/support-chat/threads", authenticated = true)
    suspend fun createSupportChatThread(context: Context, subject: String, message: String = "", media: JSONObject? = null): JSONObject {
        val body = JSONObject().put("subject", subject).put("message", message)
        if (media != null) body.put("media", media)
        return request(context, "/api/support-chat/threads", "POST", body, true)
    }
    suspend fun supportChatMessages(context: Context, threadId: Long): JSONObject =
        request(context, "/api/support-chat/threads/$threadId/messages", authenticated = true)
    suspend fun sendSupportChatMessage(context: Context, threadId: Long, message: String): JSONObject =
        request(context, "/api/support-chat/threads/$threadId/messages", "POST", JSONObject().put("message", message), true)
    suspend fun sendSupportChatMedia(context: Context, threadId: Long, media: JSONObject): JSONObject =
        request(context, "/api/support-chat/threads/$threadId/media", "POST", JSONObject().put("media", media), true)

    suspend fun generateAd(context: Context, area: String, specs: String, price: String): JSONObject =
        request(context, "/api/generate-ad", "POST", JSONObject().put("area", area).put("specs", specs).put("price", price))
    suspend fun generateContract(context: Context, type: String, details: String): JSONObject =
        request(context, "/api/generate-contract", "POST", JSONObject().put("type", type).put("details", details))
    suspend fun createReverseRequest(context: Context, requestBody: JSONObject): JSONObject =
        request(context, "/api/reverse-requests", "POST", requestBody, true)
    suspend fun myReverseRequests(context: Context): JSONObject =
        request(context, "/api/reverse-requests/mine", authenticated = true)
    suspend fun updateReverseRequest(context: Context, id: Long, body: JSONObject): JSONObject =
        request(context, "/api/reverse-requests/$id", "PUT", body, true)
    suspend fun deleteReverseRequest(context: Context, id: Long): JSONObject =
        request(context, "/api/reverse-requests/$id", "DELETE", authenticated = true)
    suspend fun availableReverseRequests(context: Context): JSONObject =
        request(context, "/api/reverse-requests/available", authenticated = true)
    suspend fun myOffers(context: Context): JSONObject =
        request(context, "/api/reverse-requests/my-offers", authenticated = true)
    suspend fun submitOffer(context: Context, requestId: Long, price: Double, currency: String, description: String, advance: String? = null): JSONObject =
        request(context, "/api/reverse-requests/$requestId/offers", "POST",
            JSONObject().put("price", price).put("currency", currency).put("description", description).put("advance_amount", advance), true)
    suspend fun acceptOffer(context: Context, requestId: Long, offerId: Long): JSONObject =
        request(context, "/api/reverse-requests/$requestId/accept/$offerId", "POST", JSONObject(), true)
    suspend fun rejectOffer(context: Context, requestId: Long, offerId: Long): JSONObject =
        request(context, "/api/reverse-requests/$requestId/reject/$offerId", "POST", JSONObject(), true)

    suspend fun resetPassword(context: Context, phone: String, verificationId: String, code: String, newPassword: String): JSONObject =
        request(context, "/api/reset-password", "POST", JSONObject().put("phone", normalizePhone(phone)).put("verificationId", verificationId).put("code", code).put("newPassword", newPassword))
    suspend fun updateName(context: Context, phone: String, password: String, newName: String): JSONObject {
        val result = request(context, "/api/update-name", "POST",
            JSONObject().put("phone", normalizePhone(phone)).put("password", password).put("newName", newName))
        if (result.optBoolean("success")) result.optString("token").takeIf { it.isNotBlank() }?.let { saveSession(context, it) }
        return result
    }
    suspend fun saveAvatar(context: Context, dataUrl: String): JSONObject =
        request(context, "/api/profile/avatar", "POST", JSONObject().put("avatar", dataUrl), true)
    suspend fun referralContest(context: Context): JSONObject =
        request(context, "/api/referral-contest")
    suspend fun referrals(context: Context): JSONObject =
        request(context, "/api/referrals/me", authenticated = true)
    suspend fun recordReferralShare(context: Context): JSONObject =
        request(context, "/api/referrals/share", "POST", JSONObject(), true)
    suspend fun deleteAccount(
        context: Context, password: String, confirmOne: Boolean, confirmTwo: Boolean, phrase: String
    ): JSONObject = request(context, "/api/profile/delete", "POST", JSONObject()
        .put("password", password).put("confirmOne", confirmOne)
        .put("confirmTwo", confirmTwo).put("phrase", phrase), true)

    /**
     * Normalize Syrian numbers to E.164 (+963...) and preserve explicitly
     * international numbers. Arabic and Persian numerals are converted to ASCII.
     */
    fun normalizePhone(value: String): String {
        val digits = buildString {
            value.forEach { character ->
                val digit = Character.digit(character, 10)
                if (digit >= 0) append(('0'.code + digit).toChar())
            }
        }
        if (digits.isBlank()) return ""

        val internationalDigits = when {
            digits.startsWith("00963") -> digits.drop(2)
            digits.startsWith("0963") -> "963" + digits.drop(4)
            digits.startsWith("963") -> digits
            digits.startsWith("00") -> return "+" + digits.drop(2)
            value.trim().startsWith("+") -> return "+" + digits
            digits.startsWith("0") -> "963" + digits.drop(1)
            digits.startsWith("9") -> "963" + digits
            else -> return digits
        }

        val withoutNationalTrunkZero =
            if (internationalDigits.startsWith("9630")) "963" + internationalDigits.drop(4)
            else internationalDigits

        return if (withoutNationalTrunkZero.startsWith("963")) "+$withoutNationalTrunkZero"
        else withoutNationalTrunkZero
    }
}
