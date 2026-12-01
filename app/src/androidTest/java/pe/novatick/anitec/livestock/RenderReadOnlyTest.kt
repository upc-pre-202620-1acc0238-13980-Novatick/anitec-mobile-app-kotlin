package pe.novatick.anitec.livestock

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** No credentials, staging keys, mutating verbs or remote session creation. */
class RenderReadOnlyTest {
    @Test fun emulatorCanReadPublicHealthAndContractButPrivateApiRequiresJwt() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("renderReadOnly")=="true")
        val client=OkHttpClient.Builder().readTimeout(35,TimeUnit.SECONDS).callTimeout(45,TimeUnit.SECONDS)
            .retryOnConnectionFailure(false).followRedirects(false).build()
        client.newCall(Request.Builder().url("https://anitec-staging.onrender.com/actuator/health").get().build()).execute().use {
            assertEquals(200,it.code)
            assertEquals("UP",JSONObject(it.body!!.string()).getString("status"))
        }
        client.newCall(Request.Builder().url("https://anitec-staging.onrender.com/v3/api-docs").get().build()).execute().use {
            assertEquals(200,it.code)
            val contract = JSONObject(it.body!!.string())
            assertTrue(contract.getJSONObject("paths").getJSONObject("/api/v1/visits/{visitId}/schedule").has("patch"))
            assertTrue(contract.getJSONObject("components").getJSONObject("schemas")
                .getJSONObject("AppointmentView").getJSONObject("properties").has("attentionId"))
        }
        client.newCall(Request.Builder().url("https://anitec-staging.onrender.com/api/v1/visits/upcoming").get().build()).execute().use {
            assertEquals(401,it.code)
        }
    }
}
