package com.example.network

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

// --- Gemini Request Models ---

data class InlineData(
    @Json(name = "mimeType") val mimeType: String,
    @Json(name = "data") val data: String
)

data class Part(
    @Json(name = "text") val text: String? = null,
    @Json(name = "inlineData") val inlineData: InlineData? = null
)

data class Content(
    @Json(name = "parts") val parts: List<Part>
)

data class GenerationConfig(
    @Json(name = "responseMimeType") val responseMimeType: String? = null,
    @Json(name = "temperature") val temperature: Float? = null
)

data class GeminiRequest(
    @Json(name = "contents") val contents: List<Content>,
    @Json(name = "generationConfig") val generationConfig: GenerationConfig? = null,
    @Json(name = "systemInstruction") val systemInstruction: Content? = null
)

// --- Gemini Response Models ---

data class PartResponse(
    @Json(name = "text") val text: String? = null
)

data class ContentResponse(
    @Json(name = "parts") val parts: List<PartResponse>? = null
)

data class Candidate(
    @Json(name = "content") val content: ContentResponse? = null
)

data class GeminiResponse(
    @Json(name = "candidates") val candidates: List<Candidate>? = null
)

// --- Retrofit API Service ---

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): Response<GeminiResponse>
}

// --- Moshi and Retrofit Client ---

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        retrofit.create(GeminiApiService::class.java)
    }

    // Helper: Convert Bitmap to Base64 (needed for multimodal inputs)
    fun bitmapToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
        return Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
    }

    // Call Gemini to generate a response (text + optional image)
    suspend fun askGemini(
        prompt: String,
        systemInstruction: String? = null,
        bitmap: Bitmap? = null,
        forceJson: Boolean = false
    ): String? {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            Log.e("GeminiClient", "API key is missing or is placeholder!")
            return null
        }

        val parts = mutableListOf<Part>()
        parts.add(Part(text = prompt))
        if (bitmap != null) {
            val base64 = bitmapToBase64(bitmap)
            parts.add(Part(inlineData = InlineData(mimeType = "image/jpeg", data = base64)))
        }

        val systemContent = systemInstruction?.let {
            Content(parts = listOf(Part(text = it)))
        }

        val config = if (forceJson) {
            GenerationConfig(responseMimeType = "application/json", temperature = 0.2f)
        } else {
            GenerationConfig(temperature = 0.7f)
        }

        val request = GeminiRequest(
            contents = listOf(Content(parts = parts)),
            generationConfig = config,
            systemInstruction = systemContent
        )

        return try {
            val response = service.generateContent(apiKey, request)
            if (response.isSuccessful) {
                response.body()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            } else {
                Log.e("GeminiClient", "API Error: ${response.code()} ${response.errorBody()?.string()}")
                null
            }
        } catch (e: Exception) {
            Log.e("GeminiClient", "Exception calling Gemini: ${e.message}", e)
            null
        }
    }
}
