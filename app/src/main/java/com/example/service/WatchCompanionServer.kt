package com.example.service

import android.content.Context
import android.graphics.BitmapFactory
import com.example.data.WatchPreferences
import com.example.model.AppDrawerStyle
import com.example.model.WatchFaceStyle
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class CompanionSettingsPatch(
  val watchFaceStyle: WatchFaceStyle? = null,
  val appDrawerStyle: AppDrawerStyle? = null,
  val useWatchStyleIcons: Boolean? = null,
  val powerSaverEnabled: Boolean? = null,
  val pinLockEnabled: Boolean? = null,
  val stepGoal: Int? = null,
)

class WatchCompanionServer(
  private val context: Context,
  private val getPreferences: () -> WatchPreferences,
  private val onApplySettings: (CompanionSettingsPatch) -> Unit,
  private val onWallpaperSaved: (String) -> Unit,
) {

  private var serverSocket: ServerSocket? = null
  private var acceptJob: Job? = null
  private var sessionToken: String = generateToken()
  private var activePort: Int = 8088

  val isRunning: Boolean
    get() = serverSocket != null && serverSocket?.isClosed == false

  fun start(scope: CoroutineScope): String {
    if (isRunning) {
      return buildCompanionUrl()
    }
    sessionToken = generateToken()
    val socket =
      runCatching { ServerSocket(8088) }.getOrElse { ServerSocket(0) }
    serverSocket = socket
    activePort = socket.localPort

    acceptJob =
      scope.launch(Dispatchers.IO) {
        while (isActive && !socket.isClosed) {
          val client = runCatching { socket.accept() }.getOrNull() ?: break
          launch(Dispatchers.IO) { handleClient(client) }
        }
      }
    return buildCompanionUrl()
  }

  fun stop() {
    acceptJob?.cancel()
    acceptJob = null
    runCatching { serverSocket?.close() }
    serverSocket = null
  }

  fun buildCompanionUrl(): String {
    val ip = resolveLocalIpv4Address() ?: "127.0.0.1"
    return "http://$ip:$activePort/?t=$sessionToken"
  }

  private fun handleClient(socket: Socket) {
    socket.use { client ->
      client.soTimeout = 10_000
      val input = BufferedInputStream(client.getInputStream())
      val output = client.getOutputStream()

      val headerBytes = readUntilHeadersEnd(input) ?: return
      val headerText = headerBytes.toString(Charsets.ISO_8859_1)
      val lines = headerText.split("\r\n")
      if (lines.isEmpty()) return

      val requestParts = lines[0].split(" ")
      if (requestParts.size < 2) return
      val method = requestParts[0].uppercase()
      val fullPath = requestParts[1]
      val pathOnly = fullPath.substringBefore("?")
      val queryParams = parseQueryParams(fullPath.substringAfter("?", ""))

      val headers = HashMap<String, String>()
      for (i in 1 until lines.size) {
        val idx = lines[i].indexOf(":")
        if (idx > 0) {
          headers[lines[i].substring(0, idx).trim().lowercase()] =
            lines[i].substring(idx + 1).trim()
        }
      }

      val token = queryParams["t"] ?: headers["x-watch-token"]
      if (token != sessionToken) {
        writeTextResponse(output, 403, "text/plain; charset=utf-8", "Token tidak valid.")
        return
      }

      val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 4 * 1024 * 1024) ?: 0
      val body =
        if (contentLength > 0) {
          readExactBytes(input, contentLength)
        } else {
          ByteArray(0)
        }

      when {
        method == "GET" && pathOnly == "/" -> {
          writeTextResponse(
            output,
            200,
            "text/html; charset=utf-8",
            buildCompanionHtml(sessionToken),
          )
        }
        method == "GET" && pathOnly == "/api/state" -> {
          val prefs = getPreferences()
          val json =
            """
            {
              "watchFaceStyle": "${prefs.watchFaceStyle.name}",
              "appDrawerStyle": "${prefs.appDrawerStyle.name}",
              "useWatchStyleIcons": ${prefs.useWatchStyleIcons},
              "powerSaverEnabled": ${prefs.powerSaverEnabled},
              "pinLockEnabled": ${prefs.pinLockEnabled},
              "stepGoal": ${prefs.stepGoal},
              "hasCustomWallpaper": ${prefs.customWallpaperPath.isNotBlank()},
              "wallpaperUpdatedAt": ${prefs.wallpaperUpdatedAt}
            }
            """.trimIndent()
          writeTextResponse(output, 200, "application/json; charset=utf-8", json)
        }
        method == "GET" && pathOnly == "/api/wallpaper" -> {
          val path = getPreferences().customWallpaperPath
          val file = if (path.isNotBlank()) File(path) else null
          if (file != null && file.exists()) {
            writeBinaryResponse(output, 200, "image/jpeg", file.readBytes())
          } else {
            writeTextResponse(output, 404, "text/plain", "No wallpaper")
          }
        }
        method == "POST" && pathOnly == "/api/settings" -> {
          val form = parseQueryParams(body.toString(Charsets.UTF_8))
          val patch =
            CompanionSettingsPatch(
              watchFaceStyle =
                form["watchFaceStyle"]?.let { name ->
                  runCatching { WatchFaceStyle.valueOf(name) }.getOrNull()
                },
              appDrawerStyle =
                form["appDrawerStyle"]?.let { name ->
                  runCatching { AppDrawerStyle.valueOf(name) }.getOrNull()
                },
              useWatchStyleIcons = form["useWatchStyleIcons"]?.toBooleanStrictOrNull(),
              powerSaverEnabled = form["powerSaverEnabled"]?.toBooleanStrictOrNull(),
              pinLockEnabled = form["pinLockEnabled"]?.toBooleanStrictOrNull(),
              stepGoal = form["stepGoal"]?.toIntOrNull(),
            )
          onApplySettings(patch)
          writeTextResponse(output, 200, "application/json", """{"ok":true}""")
        }
        method == "POST" && pathOnly == "/api/wallpaper" -> {
          if (body.isEmpty() || BitmapFactory.decodeByteArray(body, 0, body.size) == null) {
            writeTextResponse(
              output,
              400,
              "application/json",
              """{"ok":false,"error":"Gambar tidak valid"}""",
            )
          } else {
            val outFile = File(context.filesDir, "custom_wallpaper.jpg")
            outFile.writeBytes(body)
            onWallpaperSaved(outFile.absolutePath)
            writeTextResponse(output, 200, "application/json", """{"ok":true}""")
          }
        }
        else -> {
          writeTextResponse(output, 404, "text/plain", "Not Found")
        }
      }
    }
  }

  private fun readUntilHeadersEnd(input: BufferedInputStream): ByteArray? {
    val buffer = ByteArrayOutputStream()
    var prev3 = -1
    var prev2 = -1
    var prev1 = -1
    while (buffer.size() < 16384) {
      val b = input.read()
      if (b == -1) return null
      buffer.write(b)
      if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
        return buffer.toByteArray()
      }
      prev3 = prev2
      prev2 = prev1
      prev1 = b
    }
    return null
  }

  private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
    val result = ByteArray(length)
    var readTotal = 0
    while (readTotal < length) {
      val count = input.read(result, readTotal, length - readTotal)
      if (count <= 0) break
      readTotal += count
    }
    return if (readTotal == length) result else result.copyOf(readTotal)
  }

  private fun parseQueryParams(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    val map = LinkedHashMap<String, String>()
    raw.split("&").forEach { pair ->
      val idx = pair.indexOf("=")
      if (idx > 0) {
        val k = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
        val v = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        map[k] = v
      }
    }
    return map
  }

  private fun writeTextResponse(
    output: java.io.OutputStream,
    code: Int,
    contentType: String,
    text: String,
  ) {
    writeBinaryResponse(output, code, contentType, text.toByteArray(Charsets.UTF_8))
  }

  private fun writeBinaryResponse(
    output: java.io.OutputStream,
    code: Int,
    contentType: String,
    bytes: ByteArray,
  ) {
    val status =
      when (code) {
        200 -> "200 OK"
        400 -> "400 Bad Request"
        403 -> "403 Forbidden"
        404 -> "404 Not Found"
        else -> "$code Error"
      }
    val header =
      "HTTP/1.1 $status\r\n" +
        "Content-Type: $contentType\r\n" +
        "Content-Length: ${bytes.size}\r\n" +
        "Cache-Control: no-store\r\n" +
        "Connection: close\r\n\r\n"
    output.write(header.toByteArray(Charsets.ISO_8859_1))
    output.write(bytes)
    output.flush()
  }

  private fun resolveLocalIpv4Address(): String? {
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull()
      ?: return null
    val candidates = mutableListOf<Pair<String, String>>()
    for (iface in interfaces) {
      if (!iface.isUp || iface.isLoopback) continue
      for (addr in iface.inetAddresses) {
        if (addr is Inet4Address && !addr.isLoopbackAddress) {
          val ip = addr.hostAddress ?: continue
          candidates.add(iface.name.lowercase() to ip)
        }
      }
    }
    return candidates.firstOrNull { it.first.startsWith("wlan") || it.first.startsWith("ap") }?.second
      ?: candidates.firstOrNull()?.second
  }

  private fun generateToken(): String {
    val chars = "abcdefghjkmnpqrstuvwxyz23456789"
    val rng = SecureRandom()
    return buildString(6) {
      repeat(6) { append(chars[rng.nextInt(chars.length)]) }
    }
  }

  private fun buildCompanionHtml(token: String): String =
    """
    <!doctype html>
    <html lang="id">
    <head>
      <meta charset="utf-8" />
      <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
      <title>Kronos Watch — Pengaturan HP</title>
      <style>
        :root { color-scheme: dark; }
        body {
          margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
          background: #07090d; color: #f5f7fa; padding: 18px; max-width: 460px; margin-inline: auto;
        }
        h1 { font-size: 20px; margin: 0 0 4px; color: #00d4ff; }
        p.sub { margin: 0 0 16px; color: #a0a8b8; font-size: 13px; }
        .card {
          background: #14161b; border: 1px solid rgba(255,255,255,.10);
          border-radius: 18px; padding: 14px; margin-bottom: 14px;
        }
        .card h2 { font-size: 15px; margin: 0 0 10px; }
        .preview-wrap {
          display: flex; align-items: center; gap: 14px; margin-bottom: 12px;
        }
        .watch-preview {
          width: 96px; height: 118px; border-radius: 22px; background: #000;
          border: 2px solid #2e3340; overflow: hidden; position: relative; flex-shrink: 0;
        }
        .watch-preview img { width: 100%; height: 100%; object-fit: cover; display: block; }
        .watch-clock {
          position: absolute; bottom: 8px; left: 8px; font-weight: 700; font-size: 16px;
          text-shadow: 0 2px 6px rgba(0,0,0,.85);
        }
        .btn {
          display: inline-flex; align-items: center; justify-content: center; gap: 6px;
          background: #00d4ff; color: #000; font-weight: 700; border: 0; border-radius: 999px;
          padding: 10px 16px; font-size: 13px; cursor: pointer; width: 100%;
        }
        .btn.sec { background: #1f222a; color: #f5f7fa; }
        .row {
          display: flex; align-items: center; justify-content: space-between;
          padding: 8px 0; border-bottom: 1px solid rgba(255,255,255,.07);
        }
        .row:last-child { border-bottom: 0; }
        select {
          background: #1f222a; color: #f5f7fa; border: 1px solid rgba(255,255,255,.15);
          border-radius: 10px; padding: 7px 10px; font-size: 13px;
        }
        input[type=checkbox] { width: 20px; height: 20px; accent-color: #00d4ff; }
        .toast {
          position: fixed; bottom: 16px; left: 50%; transform: translateX(-50%);
          background: #30d158; color: #000; font-weight: 700; padding: 8px 16px;
          border-radius: 999px; font-size: 13px; display: none;
        }
      </style>
    </head>
    <body>
      <h1>Kronos Watch Companion</h1>
      <p class="sub">Atur wallpaper &amp; pengaturan smartwatch langsung dari HP Anda.</p>

      <div class="card">
        <h2>Wallpaper Jam (240 &times; 296)</h2>
        <div class="preview-wrap">
          <div class="watch-preview">
            <img id="wpImg" alt="Preview" style="display:none" />
            <div class="watch-clock">18:21</div>
          </div>
          <div style="flex:1">
            <input id="fileInput" type="file" accept="image/*" style="display:none" />
            <button class="btn" onclick="document.getElementById('fileInput').click()">Pilih Foto dari HP</button>
            <div style="font-size:11px;color:#a0a8b8;margin-top:8px">Otomatis disesuaikan ke rasio jam 240:296.</div>
          </div>
        </div>
      </div>

      <div class="card">
        <h2>Pengaturan Cepat Jam</h2>
        <div class="row">
          <span>Tampilan Jam</span>
          <select id="faceSelect" onchange="saveSetting('watchFaceStyle', this.value)">
            <option value="MODULAR_ULTRA">Modular Ultra</option>
            <option value="SOLARIS_DIAL">Solaris</option>
            <option value="CHRONO_KLASIK">Chrono Klasik</option>
            <option value="MINIMAL_BOLD">Minimalis</option>
            <option value="CUSTOM_WALLPAPER">Wallpaper Custom</option>
          </select>
        </div>
        <div class="row">
          <span>Menu Aplikasi</span>
          <select id="drawerSelect" onchange="saveSetting('appDrawerStyle', this.value)">
            <option value="HONEYCOMB_GRID">Honeycomb</option>
            <option value="WATCH_LIST">Daftar</option>
          </select>
        </div>
        <div class="row">
          <span>Target Langkah</span>
          <select id="goalSelect" onchange="saveSetting('stepGoal', this.value)">
            <option value="4000">4.000</option>
            <option value="6000">6.000</option>
            <option value="8000">8.000</option>
            <option value="10000">10.000</option>
          </select>
        </div>
        <div class="row">
          <span>Ikon Gaya WatchOS</span>
          <input id="iconsToggle" type="checkbox" onchange="saveSetting('useWatchStyleIcons', this.checked)" />
        </div>
        <div class="row">
          <span>Mode Hemat Baterai</span>
          <input id="powerToggle" type="checkbox" onchange="saveSetting('powerSaverEnabled', this.checked)" />
        </div>
        <div class="row">
          <span>Kunci PIN Layar</span>
          <input id="pinToggle" type="checkbox" onchange="saveSetting('pinLockEnabled', this.checked)" />
        </div>
      </div>

      <div id="toast" class="toast">Tersimpan di Jam!</div>

      <script>
        const TOKEN = "$token";
        function showToast(msg) {
          const el = document.getElementById('toast');
          el.textContent = msg;
          el.style.display = 'block';
          setTimeout(() => { el.style.display = 'none'; }, 1800);
        }
        async function loadState() {
          const res = await fetch('/api/state?t=' + TOKEN);
          const s = await res.json();
          document.getElementById('faceSelect').value = s.watchFaceStyle;
          document.getElementById('drawerSelect').value = s.appDrawerStyle;
          document.getElementById('goalSelect').value = String(s.stepGoal);
          document.getElementById('iconsToggle').checked = !!s.useWatchStyleIcons;
          document.getElementById('powerToggle').checked = !!s.powerSaverEnabled;
          document.getElementById('pinToggle').checked = !!s.pinLockEnabled;
          if (s.hasCustomWallpaper) {
            const img = document.getElementById('wpImg');
            img.src = '/api/wallpaper?t=' + TOKEN + '&v=' + s.wallpaperUpdatedAt;
            img.style.display = 'block';
          }
        }
        async function saveSetting(key, val) {
          const body = encodeURIComponent(key) + '=' + encodeURIComponent(String(val));
          await fetch('/api/settings?t=' + TOKEN, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body
          });
          showToast('Pengaturan dikirim ke jam!');
        }
        document.getElementById('fileInput').addEventListener('change', (ev) => {
          const file = ev.target.files[0];
          if (!file) return;
          const reader = new FileReader();
          reader.onload = (e) => {
            const img = new Image();
            img.onload = async () => {
              const canvas = document.createElement('canvas');
              canvas.width = 480; canvas.height = 592;
              const ctx = canvas.getContext('2d');
              const targetRatio = 480 / 592;
              const imgRatio = img.width / img.height;
              let sx = 0, sy = 0, sw = img.width, sh = img.height;
              if (imgRatio > targetRatio) {
                sw = img.height * targetRatio;
                sx = (img.width - sw) / 2;
              } else {
                sh = img.width / targetRatio;
                sy = (img.height - sh) / 2;
              }
              ctx.drawImage(img, sx, sy, sw, sh, 0, 0, 480, 592);
              canvas.toBlob(async (blob) => {
                const res = await fetch('/api/wallpaper?t=' + TOKEN, {
                  method: 'POST',
                  headers: { 'Content-Type': 'image/jpeg' },
                  body: blob
                });
                if (res.ok) {
                  await loadState();
                  showToast('Wallpaper terpasang di jam!');
                }
              }, 'image/jpeg', 0.90);
            };
            img.src = e.target.result;
          };
          reader.readAsDataURL(file);
        });
        loadState();
      </script>
    </body>
    </html>
    """.trimIndent()
}
