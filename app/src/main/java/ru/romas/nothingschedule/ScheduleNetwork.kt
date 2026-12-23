package ru.romas.nothingschedule

import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.time.LocalDate
import java.util.concurrent.TimeUnit

internal interface ScheduleApi {
    @Streaming @GET("teachers")
    suspend fun teachers(@Query("date") date: String): Response<ResponseBody>
    @Streaming @GET("teacher/week")
    suspend fun teacherWeek(@Query("id") id: String, @Query("date") date: String): Response<ResponseBody>
    @Streaming @GET("groups")
    suspend fun groups(): Response<ResponseBody>
    @Streaming @GET("health")
    suspend fun health(): Response<ResponseBody>
    @Streaming @GET("week")
    suspend fun week(@Query("group") group: String, @Query("date") date: String,
        @Query("subgroup") subgroup: String?): Response<ResponseBody>
}

internal object ScheduleNetwork {
    private val http = OkHttpClient.Builder()
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(4500, TimeUnit.MILLISECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Accept", "application/json").build())
        }.build()
    private val api = Retrofit.Builder()
        .baseUrl("https://arcotel-schedule.hoken0729.workers.dev/")
        .client(http).build().create(ScheduleApi::class.java)
    private val staff = Retrofit.Builder()
        .baseUrl("https://arcotel-schedule-dev.hoken0729.workers.dev/")
        .client(http).build().create(ScheduleApi::class.java)
    suspend fun teachers(date: LocalDate) = read(staff.teachers(date.toString()))
    data class Reply(val body: String, val fetchedAt: String?, val stale: Boolean, val progress: String = "")
    suspend fun groups() = read(api.groups())
    suspend fun health() = read(api.health())
    suspend fun week(group: StudyGroup, date: LocalDate): Reply {
        if (!group.isTeacher) return read(api.week(group.id, date.toString(), group.subgroup.ifEmpty { null }))
        val id = group.id.removePrefix("teacher:")
        val response = read(staff.teacherWeek(id,date.toString()))
        val data = org.json.JSONObject(response.body)
        require(data.getString("id") == id && data.getString("weekStart") == Schedule.monday(date).toString())
        val coverage = data.getJSONObject("coverage")
        val partial = !coverage.getBoolean("complete") || (data.getJSONArray("lessons").length() == 0 &&
            coverage.optInt("unnamed",0) > 0)
        val progress = when(data.optString("state")) {
            "collecting" -> "Собираем расписание · " + coverage.optInt("available") + " из " +
                coverage.optInt("expected") + " групп"
            "empty" -> "За эту неделю пока нет занятий в расписании колледжа"
            "no_archive" -> "За эту неделю архив не сохранился"
            "archive" -> if (partial) "Архив · есть пропуски" else "Архив расписания"
            "stale" -> "Не все группы удалось обновить"
            else -> ""
        }
        return response.copy(body=data.getJSONArray("lessons").toString(),stale=response.stale || partial,
            progress=progress)
    }
    internal fun read(response: Response<ResponseBody>): Reply {
        if (!response.isSuccessful || response.code() != 200) {
            response.errorBody()?.close()
            response.body()?.close()
            error("HTTP " + response.code())
        }
        val payload = checkNotNull(response.body()) { "Empty response" }
        val text = payload.use { body ->
            val output = StringBuilder()
            body.charStream().use { reader ->
                val buffer = CharArray(2048)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    output.append(buffer,0,count)
                    check(output.length <= 262144) { "Response too large" }
                }
            }
            output.toString()
        }
        val stale = response.headers()["X-Schedule-Stale"]
        return Reply(text,response.headers()["X-Schedule-Fetched-At"],stale == "1" || stale.equals("true",true))
    }
}
