package com.example.e_hub



import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable

object SupabaseClient {

    // ----- SHARED SUPABASE CLIENT -----
    val client = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    ) {
        install(Postgrest)
        install(Realtime)
        install(Storage)

    }

    // ----- SEARCH PRODUCTS BY CODE OR NAME -----
    suspend fun searchProducts(query: String): List<Product> {

        if (query.all { it.isDigit() }) {
            return client.from("products")
                .select {
                    filter {
                        like("code", "$query%")
                    }
                    limit(5)
                }
                .decodeList<Product>()

        } else {
            return client.postgrest.rpc(
                "search_products_by_name",
                mapOf("search_text" to query)
            ).decodeList<Product>()
        }
    }

    // ----- INSERT A NEW REQUEST -----
    suspend fun sendRequest(request: SendRequests) {
        client.from("requests").insert(request)
    }
    // ---- GET LATEST VERSION OF THE APK -----
    suspend fun getLatestApkVersion(): ApkVersion{
        return client.from("apk_versions")//database table
            .select {
                order("version_code", Order.DESCENDING)
                limit(1)
            }
            .decodeSingle<ApkVersion>()    //CONVERTS THE DATABASE RESULT INTO KOTLIN DATA CLASS
    }

    suspend fun getApkDownloadUrl(): String {
        val bucket = client.storage.from("app-releases")
        val url = bucket.createSignedUrl(
            path = "E-HUB.apk",
            expiresIn = 86400.seconds
        )
        return url
    }

    // ----- LOAD REQUESTS, OPTIONALLY FILTERED BY DEPARTMENT -----
    suspend fun getDepartmentRequests(
        department: String? = null
    ): List<ReceivedRequests> {

        return client.from("requests")
            .select {
                if (department != null) {
                    filter {
                        eq("department", department)
                    }
                }
            }
            .decodeList<ReceivedRequests>()
            // PENDING FIRST, COMPLETED LAST. OLDEST REQUEST ON TOP IN EACH GROUP.
            .sortedWith(compareBy<ReceivedRequests>({ it.completed == true }, { it.id }))
    }

    // ----- MARK REQUEST AS COMPLETED -----
    suspend fun completedRequest(id: Long) {
        client.from("requests").update({
            set("completed", true)
        }) {
            filter {
                eq("id", id)
            }
        }
    }

    // ----- DELETE ONE REQUEST -----
    suspend fun deleteRequest(id: Long) {
        client.from("requests").delete {
            filter {
                eq("id", id)
            }
        }
    }

    // ----- CLEAR COMPLETED REQUESTS -----
    suspend fun clearCompletedRequests(department: String? = null) {
        client.from("requests").delete {
            filter {
                if (department != null) {
                    eq("department", department)
                }
                eq("completed", true)
            }
        }
    }
    //----SAVE THIS PHONES TOKEN AND THE DEPARMENT IT HAS OPEN
    //the department when the value is null (leaving a screen )it is still sends in SupaBase
    // and clears the departments instead of being skipped
    suspend fun saveDeviceToken (token :String,department:String?){
        client.from("device_tokens").upsert(DeviceToken(token,department))
    }
    @Serializable
    data class DeviceToken(
        val token: String,
        val department:String?
    )
}