package com.gestaobem.codeusage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class HttpTransportTest {
  private val faker = seededFaker()

  private class OneShotServer(
    private val status: Int,
    private val body: String,
  ) {
    private val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
    val port: Int = server.localPort
    private val done = CountDownLatch(1)

    @Volatile var requestLine: String = ""

    @Volatile var headers: String = ""

    fun start() {
      Thread {
        try {
          server.accept().use { socket -> handle(socket) }
        } finally {
          server.close()
          done.countDown()
        }
      }.start()
    }

    private fun handle(socket: Socket) {
      val input = socket.getInputStream().bufferedReader(Charsets.UTF_8)
      requestLine = input.readLine() ?: ""
      val headerLines = mutableListOf<String>()
      while (true) {
        val line = input.readLine() ?: break
        if (line.isEmpty()) break
        headerLines += line
      }
      headers = headerLines.joinToString("\n")
      val bytes = body.toByteArray(Charsets.UTF_8)
      val reason = if (status == 200) "OK" else "ERR"
      val out = socket.getOutputStream()
      out.write("HTTP/1.1 $status $reason\r\n".toByteArray(Charsets.UTF_8))
      out.write("Content-Type: application/json\r\n".toByteArray(Charsets.UTF_8))
      out.write("Content-Length: ${bytes.size}\r\n".toByteArray(Charsets.UTF_8))
      out.write("Connection: close\r\n\r\n".toByteArray(Charsets.UTF_8))
      out.write(bytes)
      out.flush()
    }

    fun await() {
      assertTrue("servidor fake travou", done.await(5, TimeUnit.SECONDS))
    }
  }

  @Test
  fun getsJsonAndReadsSuccessResponse() {
    val generatedAtMs = 1_000_000_000_000L + faker.random.nextLong(1_000_000_000_000L)
    val payload = "{\"generatedAtMs\":$generatedAtMs,\"providers\":[]}"
    val server = OneShotServer(200, payload)
    server.start()
    try {
      val reply = HttpBridgeTransport().get("http://127.0.0.1:${server.port}/snapshot")

      assertEquals(200, reply.status)
      assertEquals(payload, reply.body)
      assertTrue(server.requestLine.startsWith("GET /snapshot HTTP/1.1"))
      assertTrue(server.headers.contains("Accept: application/json"))
    } finally {
      server.await()
    }
  }

  @Test
  fun returnsErrorStatusAndBody() {
    val server = OneShotServer(500, "{\"error\":\"boom\"}")
    server.start()
    try {
      val reply = HttpBridgeTransport().get("http://127.0.0.1:${server.port}/snapshot")

      assertEquals(500, reply.status)
      assertEquals("{\"error\":\"boom\"}", reply.body)
    } finally {
      server.await()
    }
  }

  @Test
  fun throwsWhenTheBridgeIsNotListening() {
    val port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
    val transport = HttpBridgeTransport(connectTimeoutMs = 500, readTimeoutMs = 500)

    val error = runCatching { transport.get("http://127.0.0.1:$port/snapshot") }.exceptionOrNull()

    assertTrue(error is java.io.IOException)
  }
}
