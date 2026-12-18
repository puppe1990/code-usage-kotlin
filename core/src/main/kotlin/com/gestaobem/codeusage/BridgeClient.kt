package com.gestaobem.codeusage

data class HttpReply(
  val status: Int,
  val body: String,
)

interface BridgeTransport {
  fun get(url: String): HttpReply
}

class BridgeError(
  message: String,
  cause: Throwable? = null,
) : RuntimeException(message, cause)

fun snapshotUrl(baseUrl: String): String = "${baseUrl.trimEnd('/')}/snapshot"

class SnapshotClient(
  private val baseUrl: String,
  private val transport: BridgeTransport,
) {
  fun fetchSnapshotBody(): String {
    val url = snapshotUrl(baseUrl)
    val reply =
      try {
        transport.get(url)
      } catch (err: Exception) {
        throw BridgeError("snapshot: ${err.message ?: err.javaClass.simpleName}", err)
      }
    if (reply.status != 200) {
      throw BridgeError("snapshot: HTTP ${reply.status}: ${reply.body.trim()}")
    }
    return reply.body
  }

  fun fetchSnapshot(): UsageSnapshot {
    val body = fetchSnapshotBody()
    return try {
      parseSnapshot(body)
    } catch (err: SnapshotParseError) {
      throw BridgeError("snapshot: ${err.message}", err)
    }
  }
}
