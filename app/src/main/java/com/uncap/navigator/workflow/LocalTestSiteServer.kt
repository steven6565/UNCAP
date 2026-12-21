package com.uncap.navigator.workflow

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Built-in non-monetized loopback test server (127.0.0.1) mirroring test-website/
 * so users can verify the complete 3-step countdown workflow immediately on-device.
 */
object LocalTestSiteServer {
    private val running = AtomicBoolean(false)
    @Volatile
    private var socket: ServerSocket? = null
    @Volatile
    var port: Int = 0
        private set

    fun isRunning(): Boolean = running.get()

    fun start(): String {
        if (running.get() && port > 0) return "http://127.0.0.1:$port/step-one.html"
        return runCatching {
            val s = ServerSocket(0, 12, InetAddress.getByName("127.0.0.1"))
            socket = s
            port = s.localPort
            running.set(true)
            Thread({
                while (running.get()) {
                    val client = try { s.accept() } catch (_: Exception) { break }
                    serve(client)
                }
            }, "UncapLocalTestSite").apply { isDaemon = true; start() }
            "http://127.0.0.1:$port/step-one.html"
        }.getOrElse {
            running.set(false)
            "error:${it.message}"
        }
    }

    fun stop() {
        running.set(false)
        runCatching { socket?.close() }
        socket = null
        port = 0
    }

    private fun serve(client: Socket) {
        runCatching {
            client.use { c ->
                c.soTimeout = 3000
                val br = BufferedReader(InputStreamReader(c.getInputStream()))
                val path = br.readLine().orEmpty().split(" ").getOrNull(1)?.substringBefore('?') ?: "/"
                val html = when {
                    path.contains("step-two") -> pageTemplate("Step 2 of 3", "Finalizing Route", 5, "Next", "destination.html", false)
                    path.contains("destination") -> destinationPage()
                    path.contains("stuck-timer") -> pageTemplate("Stuck Timer Test", "Stuck Countdown", 9, "Continue", "destination.html", true)
                    path.contains("missing-button") -> missingButtonPage()
                    else -> pageTemplate("Step 1 of 3", "Verification Countdown", 10, "Continue", "step-two.html", false)
                }
                val bytes = html.toByteArray(Charsets.UTF_8)
                val hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                c.getOutputStream().apply { write(hdr.toByteArray(Charsets.UTF_8)); write(bytes); flush() }
            }
        }
    }

    private fun pageTemplate(badge: String, title: String, secs: Int, btnText: String, next: String, stuck: Boolean) = """
        <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>UNCAP Test — $badge</title>
        <style>body{margin:0;font-family:system-ui;background:#050810;color:#f6f8ff;padding:24px}.card{background:#0b1220;border:1px solid #387bff55;border-radius:22px;padding:24px}.badge{color:#00d4ff;font-size:11px;font-weight:700;letter-spacing:1px}.t{font-size:34px;font-weight:800;color:#387bff;margin:16px 0}button{border:0;border-radius:14px;padding:12px 22px;font-weight:700;background:#387bff;color:#fff}button:disabled{background:#1e293b;color:#64748b}</style></head>
        <body><div class="card"><div class="badge">$badge</div><h2>$title</h2>
        <div id="timer" class="t">Please wait $secs seconds</div>
        <button id="actionBtn" disabled>$btnText</button></div>
        <script>
        var r=$secs;var t=document.getElementById('timer');var b=document.getElementById('actionBtn');
        var iv=setInterval(function(){${if (stuck) "" else "r--;"}if(r<=0){clearInterval(iv);t.textContent='Ready to proceed';b.disabled=false;b.onclick=function(){location.href='$next';};}else{t.textContent='Please wait '+r+' seconds';}},1000);
        </script></body></html>
    """.trimIndent()

    private fun destinationPage() = """
        <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>UNCAP Test — Destination Reached</title>
        <style>body{margin:0;font-family:system-ui;background:#050810;color:#f6f8ff;padding:24px}.card{background:#0b1220;border:1px solid #32e6a166;border-radius:22px;padding:24px}h2{color:#32e6a1}</style></head>
        <body><div class="card"><h2>Destination Reached</h2><p>Workflow Complete. UNCAP holds briefly then finalizes the report.</p></div></body></html>
    """.trimIndent()

    private fun missingButtonPage() = """
        <!doctype html><html><head><meta charset="utf-8"><title>UNCAP Test — Missing Button</title>
        <style>body{background:#050810;color:#f6f8ff;font-family:system-ui;padding:24px}</style></head>
        <body><h2>No Continue Button Available</h2><p>Manual review should be requested safely.</p></body></html>
    """.trimIndent()
}
