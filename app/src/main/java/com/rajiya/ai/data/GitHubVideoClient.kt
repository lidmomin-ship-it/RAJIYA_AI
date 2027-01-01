package com.rajiya.ai.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GitHubVideoClient {

    private const val OWNER = "lidmomin-ship-it"
    private const val REPO = "RAJIYA_AI"
    private const val WORKFLOW = "make_video.yml"

    suspend fun triggerStoryVideo(
        githubToken: String,
        topic: String,
        format: String = "shorts"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/repos/$OWNER/$REPO/actions/workflows/$WORKFLOW/dispatches")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer ${githubToken.trim()}")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Content-Type", "application/json")
            }
            val inputs = JSONObject()
                .put("topic", topic)
                .put("format", format)
            val body = JSONObject()
                .put("ref", "main")
                .put("inputs", inputs)
                .toString()

            conn.outputStream.use { os ->
                os.write(body.toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                Result.success("ভিডিও তৈরি শুরু হয়েছে! প্রায় ২ মিনিট পর GitHub Actions থেকে final_video.mp4 রেডি হয়ে যাবে।")
            } else {
                Result.failure(Exception("GitHub এরর ($code) — Settings-এ GitHub Token চেক করে নাও।"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("কানেক্ট হয়নি: ${e.message ?: "নেটওয়ার্ক চেক করো"}"))
        }
    }
}
