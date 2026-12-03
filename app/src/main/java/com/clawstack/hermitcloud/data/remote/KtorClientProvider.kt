package com.clawstack.hermitcloud.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object NetworkSecurityHelper {

    private val relaxedTrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val relaxedSslContext: SSLContext by lazy {
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(relaxedTrustManager), SecureRandom())
        }
    }

    fun configureOkHttp(builder: OkHttpClient.Builder, allowSelfSigned: Boolean = false) {
        builder.connectionSpecs(
            listOf(
                ConnectionSpec.MODERN_TLS,
                ConnectionSpec.COMPATIBLE_TLS,
                ConnectionSpec.CLEARTEXT
            )
        )
        if (allowSelfSigned) {
            builder.sslSocketFactory(relaxedSslContext.socketFactory, relaxedTrustManager)
            builder.hostnameVerifier { _, _ -> true }
        }
        builder.connectTimeout(15, TimeUnit.SECONDS)
        builder.readTimeout(60, TimeUnit.SECONDS)
        builder.writeTimeout(120, TimeUnit.SECONDS)
        builder.retryOnConnectionFailure(true)
    }
}

object KtorClientProvider {

    val jsonConfig = Json {
        prettyPrint = false
        isLenient = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun createClient(
        baseUrl: String? = null,
        allowSelfSigned: Boolean = false,
        onUnauthorized: (() -> Unit)? = null
    ): HttpClient {
        return HttpClient(OkHttp) {
            engine {
                config {
                    NetworkSecurityHelper.configureOkHttp(this, allowSelfSigned)
                }
            }

            install(ContentNegotiation) {
                json(jsonConfig)
            }

            if (!baseUrl.isNullOrBlank()) {
                defaultRequest {
                    url {
                        takeFrom("${baseUrl.trimEnd('/')}/")
                    }
                    header("X-Client-Platform", "HermitCloud-Android/0.0.0.1")
                }
            }

            HttpResponseValidator {
                validateResponse { response ->
                    if (response.status == HttpStatusCode.Unauthorized) {
                        onUnauthorized?.invoke()
                    }
                }
            }
        }
    }
}
