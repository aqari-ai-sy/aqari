package sy.aqari.admin.v2

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object AdminFcmTokenRegistrar {
    private const val API = "https://aqari-backend-b6sk.onrender.com"
    private val client = OkHttpClient()

    fun register(context: Context, fcmToken: String) {
        val auth = context.getSharedPreferences("admin_session", 0).getString("token", "").orEmpty()
        if (auth.isBlank() || fcmToken.isBlank()) return
        Thread {
            runCatching {
                val body = JSONObject().put("token", fcmToken).put("platform", "android")
                    .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url("$API/api/admin/notifications/device-token")
                    .header("Authorization", "Bearer $auth").post(body).build()
                client.newCall(request).execute().use { }
            }
        }.start()
    }
}
