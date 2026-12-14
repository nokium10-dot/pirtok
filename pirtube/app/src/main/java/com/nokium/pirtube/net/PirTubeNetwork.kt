package com.nokium.pirtube.net

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object PirTubeNetwork {
    lateinit var client: OkHttpClient
        private set

    @Volatile
    var compatibilityMode: Boolean = false

    fun initialize() {
        val bootstrap = OkHttpClient.Builder().build()
        val doh = DnsOverHttps.Builder()
            .client(bootstrap)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                listOf(
                    InetAddress.getByName("1.1.1.1"),
                    InetAddress.getByName("1.0.0.1")
                )
            )
            .build()

        val dohDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = doh.lookup(hostname)
        }

        client = OkHttpClient.Builder()
            .dns(dohDns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    fun get(url: String): String =
        client.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", "PirTube/1.0 Android")
                .build()
        ).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            response.body?.string().orEmpty()
        }
}
