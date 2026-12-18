package com.gestaobem.codeusage

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

class HttpBridgeTransport(
  private val connectTimeoutMs: Int = 3_000,
  private val readTimeoutMs: Int = 20_000,
) : BridgeTransport {
  override fun get(url: String): HttpReply {
    val connection = URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection
    try {
      connection.requestMethod = "GET"
      connection.connectTimeout = connectTimeoutMs
      connection.readTimeout = readTimeoutMs
      connection.useCaches = false
      connection.instanceFollowRedirects = false
      connection.setRequestProperty("Accept", "application/json")
      val status = connection.responseCode
      val stream = if (status in 200..299) connection.inputStream else connection.errorStream
      val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
      return HttpReply(status, text)
    } finally {
      connection.disconnect()
    }
  }
}
