package com.gestaobem.codeusage

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BridgeTest {
  private val faker = seededFaker()

  private class FakeTransport(
    private val reply: () -> HttpReply,
  ) : BridgeTransport {
    var url: String = ""
      private set

    override fun get(url: String): HttpReply {
      this.url = url
      return reply()
    }
  }

  private fun snapshotJson(generatedAtMs: Long): String =
    JSONObject()
      .put("generatedAtMs", generatedAtMs)
      .put(
        "providers",
        JSONArray().put(
          JSONObject()
            .put("provider", "grok")
            .put("status", JSONObject().put("state", "ok")),
        ),
      ).toString()

  @Test
  fun fetchesAndParsesTheSnapshotFromTheBridge() {
    val generatedAtMs = FIXED_NOW_MS - faker.random.nextInt(1, 60) * 60_000L
    val transport = FakeTransport { HttpReply(200, snapshotJson(generatedAtMs)) }
    val client = SnapshotClient("http://127.0.0.1:18771/", transport)

    val snapshot = client.fetchSnapshot()

    assertEquals("http://127.0.0.1:18771/snapshot", transport.url)
    assertEquals(generatedAtMs, snapshot.generatedAtMs)
    assertEquals(Provider.GROK, snapshot.providers.first().provider)
  }

  @Test
  fun fetchesTheRawSnapshotBodyForCaching() {
    val body = snapshotJson(FIXED_NOW_MS)
    val client = SnapshotClient("http://127.0.0.1:18771", FakeTransport { HttpReply(200, body) })

    assertEquals(body, client.fetchSnapshotBody())

    val busy = SnapshotClient("http://127.0.0.1:18771", FakeTransport { HttpReply(503, "busy") })
    val error = runCatching { busy.fetchSnapshotBody() }.exceptionOrNull()
    assertTrue(error is BridgeError)
    assertTrue(error!!.message!!.contains("HTTP 503"))
  }

  @Test
  fun reportsHttpFailuresWithStatusAndBody() {
    val transport = FakeTransport { HttpReply(500, "{\"error\":\"boom\"}") }
    val client = SnapshotClient("http://127.0.0.1:18771", transport)

    val error = runCatching { client.fetchSnapshot() }.exceptionOrNull()

    assertTrue(error is BridgeError)
    assertTrue(error!!.message!!.contains("HTTP 500"))
    assertTrue(error.message!!.contains("boom"))
  }

  @Test
  fun wrapsTransportFailuresAndInvalidBodies() {
    val offline = SnapshotClient("http://127.0.0.1:18771", FakeTransport { throw IOException("connection refused") })
    val offlineError = runCatching { offline.fetchSnapshot() }.exceptionOrNull()
    assertTrue(offlineError is BridgeError)
    assertTrue(offlineError!!.message!!.contains("connection refused"))

    val garbage = SnapshotClient("http://127.0.0.1:18771", FakeTransport { HttpReply(200, "not json") })
    val parseError = runCatching { garbage.fetchSnapshot() }.exceptionOrNull()
    assertTrue(parseError is BridgeError)
    assertTrue(parseError!!.message!!.startsWith("snapshot:"))
  }

  @Test
  fun launchStartsTheBridgeFromTheProjectWorkdir() {
    val launch = bridgeLaunch()

    assertEquals("/data/data/com.termux/files/usr/bin/bash", launch.path)
    assertEquals(BRIDGE_WORKDIR, launch.workdir)
    assertEquals("-c", launch.arguments.first())
    assertEquals(2, launch.arguments.size)
    assertEquals("http://127.0.0.1:18771", BRIDGE_LOOPBACK_URL)
  }

  @Test
  fun scriptOnlyStartsTheBridgeWhenThePortIsDown() {
    val workdir = "/data/data/com.termux/files/home/Projetos/${faker.randomAlpha()}"
    val script = bridgeLaunch(workdir).arguments[1]

    assertTrue(script.contains("curl -fsS -m 1 http://127.0.0.1:18771/"))
    assertTrue(script.contains("then exit 0; fi"))
    assertTrue(script.contains("setsid"))
    assertTrue(script.contains("/usr/bin/node $workdir/bridge/start.mjs"))
    assertTrue(script.contains("--bind 127.0.0.1 --port 18771"))
    assertTrue(script.endsWith("</dev/null >/dev/null 2>&1 &"))
  }

  @Test
  fun startGateAllowsFirstAttemptAndThrottlesTheRest() {
    val gate = BridgeStartGate()
    val base = faker.random.nextInt(1_000, 50_000).toLong()

    assertTrue(gate.allow(base))
    assertFalse(gate.allow(base + 1))
    assertFalse(gate.allow(base + BRIDGE_START_RETRY_MS - 1))
    assertTrue(gate.allow(base + BRIDGE_START_RETRY_MS))
    assertFalse(gate.allow(base + BRIDGE_START_RETRY_MS + 10))
    assertTrue(gate.allow(base + 2 * BRIDGE_START_RETRY_MS + 10))
  }
}
