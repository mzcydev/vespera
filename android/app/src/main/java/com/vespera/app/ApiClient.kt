package com.vespera.app

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor

interface ApiService {
    @POST("api/v1/auth/login")
    suspend fun login(@Body req: AuthRequest): AuthResponse

    @POST("api/v1/auth/register")
    suspend fun register(@Body req: AuthRequest): AuthResponse

    @GET("api/v1/auth/me")
    suspend fun me(): MeDto

    @POST("api/v1/auth/logout")
    suspend fun logout(): retrofit2.Response<Unit>

    @GET("api/v1/auth/sessions")
    suspend fun sessions(): List<SessionDto>

    @DELETE("api/v1/auth/sessions/{id}")
    suspend fun logoutSession(@Path("id") id: String): retrofit2.Response<Unit>

    @GET("api/v1/auth/2fa/status")
    suspend fun twoFactorStatus(): TwoFactorStatusDto

    @POST("api/v1/auth/2fa/setup")
    suspend fun twoFactorSetup(): TwoFactorSetupDto

    @POST("api/v1/auth/2fa/enable")
    suspend fun twoFactorEnable(@Body req: TwoFactorCodeRequest): TwoFactorEnableDto

    @POST("api/v1/auth/2fa/disable")
    suspend fun twoFactorDisable(@Body req: TwoFactorCodeRequest): retrofit2.Response<Unit>

    @GET("api/v1/characters")
    suspend fun characters(): List<CharacterDto>

    @Multipart
    @POST("api/v1/characters")
    suspend fun createCharacter(
        @Part("name") name: okhttp3.RequestBody,
        @Part("firstMessage") firstMessage: okhttp3.RequestBody,
        @Part("description") description: okhttp3.RequestBody?,
        @Part("preMemories") preMemories: okhttp3.RequestBody?,
        @Part image: MultipartBody.Part?,
    ): CharacterDto

    @DELETE("api/v1/characters/{id}")
    suspend fun deleteCharacter(@Path("id") id: String)

    @POST("api/v1/characters/{id}/share")
    suspend fun shareCharacter(@Path("id") id: String): ShareLinkDto

    @POST("api/v1/characters/import")
    suspend fun importCharacter(@Body req: ImportCharacterRequest): CharacterDto

    @GET("api/v1/search")
    suspend fun search(@Query("q") q: String): List<SearchResultDto>

    @GET("api/v1/templates")
    suspend fun templates(): List<PromptTemplateDto>

    @POST("api/v1/templates")
    suspend fun createTemplate(@Body req: TemplateRequest): PromptTemplateDto

    @DELETE("api/v1/templates/{id}")
    suspend fun deleteTemplate(@Path("id") id: String)

    @GET("api/v1/personas")
    suspend fun personas(): List<PersonaDto>

    @POST("api/v1/personas")
    suspend fun createPersona(@Body req: PersonaRequest): PersonaDto

    @PUT("api/v1/personas/{id}")
    suspend fun updatePersona(@Path("id") id: String, @Body req: PersonaRequest): PersonaDto

    @DELETE("api/v1/personas/{id}")
    suspend fun deletePersona(@Path("id") id: String)

    @GET("api/v1/chats")
    suspend fun chats(@Query("characterId") characterId: String? = null): List<ChatDto>

    @GET("api/v1/chats/{id}")
    suspend fun chat(@Path("id") id: String): ChatDto

    @POST("api/v1/chats")
    suspend fun createChat(@Body req: CreateChatRequest): ChatDto

    @PATCH("api/v1/chats/{id}")
    suspend fun updateChat(@Path("id") id: String, @Body req: UpdateChatRequest): ChatDto

    @DELETE("api/v1/chats/{id}")
    suspend fun deleteChat(@Path("id") id: String)

    @GET("api/v1/chats/{chatId}/messages")
    suspend fun messages(@Path("chatId") chatId: String): List<MessageDto>

    @PATCH("api/v1/messages/{id}/swipe")
    suspend fun selectSwipe(@Path("id") id: String, @Body req: SelectSwipeRequest): MessageDto

    @POST("api/v1/messages/{id}/image")
    suspend fun generateMessageImage(@Path("id") id: String): MessageDto

    @GET("api/v1/notifications")
    suspend fun notifications(@Query("unread") unread: Boolean? = null): List<NotificationDto>

    @PATCH("api/v1/notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String): NotificationDto

    @POST("api/v1/notifications/devices")
    suspend fun registerDevice(@Body req: RegisterDeviceRequest)
}

object ApiClient {
    // One-level host names so the free Cloudflare certificate covers them.
    // vespera.mzcy.dev also proxies /api/. The login screen can change the URL.
    const val DEFAULT_BASE_URL = "https://api-vespera.mzcy.dev/"

    val gson = Gson()

    @Volatile
    var token: String? = null

    @Volatile
    private var baseUrl: String = DEFAULT_BASE_URL

    @Volatile
    private var retrofit: Retrofit? = null

    @Volatile
    private var builtUrl: String? = null

    private val authInterceptor = Interceptor { chain ->
        val builder = chain.request().newBuilder()
        token?.takeIf { it.isNotBlank() }?.let { builder.header("Authorization", "Bearer $it") }
        chain.proceed(builder.build())
    }

    private var cookiePrefs: SharedPreferences? = null

    /** Loads the saved login cookies. Call once at app start. */
    fun initCookies(context: Context) {
        cookiePrefs = context.applicationContext.getSharedPreferences("vespera_cookies", Context.MODE_PRIVATE)
        token = null
    }

    fun clearCookies() {
        cookiePrefs?.edit()?.clear()?.apply()
    }

    private fun savedCookies(url: HttpUrl): List<Cookie> {
        val raw = cookiePrefs?.getString(url.host, null) ?: return emptyList()
        val now = System.currentTimeMillis()
        return raw.lines().mapNotNull { line ->
            Cookie.parse(url, line)?.takeIf { it.expiresAt > now }
        }
    }

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val prefs = cookiePrefs ?: return
            val merged = (savedCookies(url) + cookies).associateBy { it.name }.values.toList()
            prefs.edit().putString(url.host, merged.joinToString("\n") { it.toString() }).apply()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = savedCookies(url)
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(authInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    /** GET an authenticated binary file (for example a generated image) as bytes. */
    fun fetchBytes(path: String): ByteArray {
        val url = absoluteUrl(path) ?: throw IllegalStateException("Bad image path")
        val request = Request.Builder().url(url).get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            return response.body?.bytes() ?: throw IllegalStateException("Empty image")
        }
    }

    private val streamClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(authInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return "$withScheme/"
    }

    fun setBaseUrl(raw: String) {
        val normalized = normalizeBaseUrl(raw)
        if (normalized != baseUrl) {
            baseUrl = normalized
            retrofit = null
        }
    }

    fun currentBaseUrl(): String = baseUrl

    fun absoluteUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return baseUrl.trimEnd('/') + "/" + path.trimStart('/')
    }

    fun api(): ApiService {
        val url = baseUrl
        val existing = retrofit
        if (existing != null && builtUrl == url) return existing.create(ApiService::class.java)
        val created = Retrofit.Builder()
            .baseUrl(url)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
        retrofit = created
        builtUrl = url
        return created.create(ApiService::class.java)
    }

    /** POST /api/v1/chats/{chatId}/reply and stream deltas until the "done" event. */
    fun reply(chatId: String, content: String, onDelta: (String) -> Unit): MessageDto =
        streamSse("api/v1/chats/$chatId/reply", gson.toJson(ReplyRequest(content)), onDelta)

    /** POST /api/v1/messages/{messageId}/swipes and stream deltas until the "done" event. */
    fun swipe(messageId: String, onDelta: (String) -> Unit): MessageDto =
        streamSse("api/v1/messages/$messageId/swipes", null, onDelta)

    private fun streamSse(path: String, bodyJson: String?, onDelta: (String) -> Unit): MessageDto {
        val url = baseUrl + path.trimStart('/')
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
        if (bodyJson != null) {
            builder.post(bodyJson.toRequestBody("application/json".toMediaType()))
        } else {
            builder.post(ByteArray(0).toRequestBody(null))
        }

        val latch = CountDownLatch(1)
        var result: MessageDto? = null
        var error: Throwable? = null
        val factory = EventSources.createFactory(streamClient)

        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                try {
                    when (type) {
                        "delta" -> onDelta(gson.fromJson(data, DeltaDto::class.java)?.text ?: "")
                        "done" -> {
                            result = gson.fromJson(data, MessageDto::class.java)
                            latch.countDown()
                        }
                        "error" -> {
                            error = RuntimeException(gson.fromJson(data, ErrorDto::class.java)?.message ?: "Reply failed")
                            latch.countDown()
                        }
                    }
                } catch (t: Throwable) {
                    error = t
                    latch.countDown()
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                error = t ?: RuntimeException(
                    when (response?.code) {
                        401 -> "Session expired. Log in again."
                        null -> "Connection to the server failed."
                        else -> "Server error (${response.code})"
                    }
                )
                latch.countDown()
            }

            override fun onClosed(eventSource: EventSource) {
                if (result == null && error == null) {
                    error = RuntimeException("The stream closed before the reply finished.")
                }
                latch.countDown()
            }
        }

        val source = factory.newEventSource(builder.build(), listener)
        try {
            if (!latch.await(240, TimeUnit.SECONDS)) {
                source.cancel()
                throw RuntimeException("The reply timed out.")
            }
        } catch (e: InterruptedException) {
            source.cancel()
            throw e
        }
        error?.let { throw it }
        return result ?: throw RuntimeException("Empty reply")
    }

    fun errorMessage(t: Throwable): String {
        return when (t) {
            is HttpException -> {
                val raw = try {
                    t.response()?.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                val parsed = try {
                    raw?.let { gson.fromJson(it, ErrorDto::class.java)?.message }
                } catch (_: Exception) {
                    null
                }
                parsed?.takeIf { it.isNotBlank() } ?: when (t.code()) {
                    401 -> "Wrong username or password."
                    404 -> "Not found."
                    409 -> "The owner account already exists. Log in instead."
                    else -> "Server error (${t.code()})."
                }
            }
            is UnknownHostException -> "Cannot reach the server. Check the URL and your connection."
            is SocketTimeoutException -> "The server did not answer in time."
            is IOException -> "Network error: ${t.message ?: "connection failed"}"
            else -> t.message ?: "Something went wrong."
        }
    }
}
