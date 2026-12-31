package com.hvsa20.caloria

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GeminiService {

    private const val MODEL = "gemini-2.5-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun analyze(apiKey: String, imageBase64: String, weightGrams: Int?): String {
        val prompt = buildString {
            append("Voce e um nutricionista experiente. Analise a foto de um prato de comida. ")
            if (weightGrams != null) {
                append("Peso total informado pelo usuario: ")
                append(weightGrams)
                append(" gramas. Use esse peso no calculo. ")
            } else {
                append("Nenhum peso foi informado, estime o peso total do prato a partir da foto. ")
            }
            append("Responda em portugues do Brasil, em texto simples e organizado, com: ")
            append("1) alimentos identificados; ")
            append("2) peso total estimado em gramas; ")
            append("3) calorias totais estimadas em kcal; ")
            append("4) proteinas, carboidratos e gorduras em gramas; ")
            append("5) nivel de confianca (baixo, medio ou alto). ")
            append("Use valores aproximados e lembre que e apenas uma estimativa.")
        }

        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64)
                )
            )

        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.2))

        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                throw Exception("Erro HTTP " + response.code + ": " + text.take(300))
            }
            val json = JSONObject(text)
            if (json.has("error")) {
                throw Exception("Erro da API Gemini: " + json.getJSONObject("error").optString("message"))
            }
            val candidates = json.optJSONArray("candidates")
                ?: throw Exception("Resposta sem candidatos: " + text.take(300))
            val answerParts = candidates.getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until answerParts.length()) {
                sb.append(answerParts.getJSONObject(i).optString("text"))
            }
            return sb.toString().trim()
        }
    }
}
