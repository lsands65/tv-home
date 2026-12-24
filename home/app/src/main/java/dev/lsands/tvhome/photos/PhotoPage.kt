package dev.lsands.tvhome.photos

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * A web page on the home network where a phone can add photos. It is there from [open] to [close], under a new
 * address that cannot be guessed each time. [onAdded] is called on a thread of its own.
 */
class PhotoPage(private val photos: Photos, private val host: InetAddress, private val onAdded: () -> Unit) {
    private val path = "/" + ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    private val phones: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    // Several at once, so that a connection that says nothing does not hold up the rest.
    private val workers = ThreadPoolExecutor(3, 3, 0, TimeUnit.SECONDS, ArrayBlockingQueue(6))
    private var server: ServerSocket? = null

    /** The page's address, or null if it could not be opened. */
    fun open(): String? {
        val server = try {
            ServerSocket(0, 6, host)
        } catch (e: IOException) {
            return null
        }
        this.server = server
        thread(name = "photo-page") {
            while (!server.isClosed) {
                try {
                    take(server.accept())
                } catch (e: IOException) {
                    // Closed, or a phone that left before it was answered.
                }
            }
        }
        return "http://${host.hostAddress}:${server.localPort}$path"
    }

    fun close() {
        server?.close()
        workers.shutdownNow()
        phones.forEach(Socket::close)
    }

    private fun take(phone: Socket) {
        phones += phone
        try {
            workers.execute {
                try {
                    phone.use(::answer)
                } catch (e: IOException) {
                    // The phone left, or the page was closed.
                } finally {
                    phones -= phone
                }
            }
        } catch (e: RejectedExecutionException) {
            phones -= phone
            phone.close()
        }
    }

    private fun answer(phone: Socket) {
        phone.soTimeout = TIMEOUT
        val from = phone.getInputStream().buffered()
        val lines = head(from)?.split("\r\n") ?: return
        val request = lines.first().split(' ')
        val length = lines.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
        when {
            request.getOrNull(1) != path -> reply(phone, "404 Not Found", "Not found")
            request[0] == "GET" -> reply(phone, "200 OK", PAGE, "text/html")
            request[0] != "POST" -> reply(phone, "405 Method Not Allowed", "Not allowed")
            length !in 1..LARGEST -> reply(phone, "413 Content Too Large", "That photo is too large")
            !photos.hasRoom() -> reply(phone, "507 Insufficient Storage", "The TV has no room for more photos")
            !photos.save(from, length) -> reply(phone, "415 Unsupported Media Type", "That is not a photo")
            else -> {
                onAdded()
                reply(phone, "200 OK", "Added")
            }
        }
    }

    /** Everything up to the empty line, or null if that does not come. */
    private fun head(from: InputStream): String? {
        val head = ByteArrayOutputStream()
        var matched = 0
        while (matched < END.length) {
            val byte = from.read()
            if (byte < 0 || head.size() > LONGEST_HEAD) return null
            head.write(byte)
            matched = if (byte == END[matched].code) matched + 1 else if (byte == END[0].code) 1 else 0
        }
        return head.toString("ISO-8859-1")
    }

    private fun reply(phone: Socket, status: String, text: String, type: String = "text/plain") {
        val body = text.toByteArray()
        val head = "HTTP/1.1 $status\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
        phone.getOutputStream().apply {
            write(head.toByteArray() + body)
            flush()
        }
    }

    companion object {
        private const val TIMEOUT = 20_000
        private const val LARGEST = 15_000_000
        private const val LONGEST_HEAD = 16_000
        private const val END = "\r\n\r\n"

        /** The TV's address in the house, or null when it is not on a network. */
        fun homeAddress(): InetAddress? = try {
            NetworkInterface.getNetworkInterfaces().asSequence()
                .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                .flatMap { it.inetAddresses.asSequence() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        } catch (e: SocketException) {
            null
        }

        /** The phone shrinks each photo to what a TV can show, which also makes any kind of photo a jpeg. */
        private val PAGE = """
            <!doctype html>
            <html lang="en">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>TV photos</title>
            <style>
              body { margin: 0; min-height: 100vh; box-sizing: border-box; padding: 64px 28px; color: #fff;
                font: 18px/1.5 system-ui, sans-serif; background: linear-gradient(#26364d, #10161f) fixed }
              main { max-width: 440px; margin: auto }
              h1 { font-size: 34px; font-weight: 500; margin: 0 0 8px }
              p { margin: 0; color: #c9d2de }
              label { display: block; position: relative; overflow: hidden; margin: 36px 0 24px; padding: 18px; border-radius: 18px; text-align: center;
                font-weight: 600; color: #10161f; background: #fff }
              label:focus-within { outline: 3px solid #8fb8ff; outline-offset: 3px }
              input { position: absolute; inset: 0; width: 100%; opacity: 0 }
              .busy { opacity: .5; pointer-events: none }
            </style>
            <main>
              <h1>Add photos</h1>
              <p>They stay on the TV and show in its screensaver.</p>
              <label>Choose photos<input type="file" accept="image/*" multiple></label>
              <p id="news" role="status"></p>
            </main>
            <script>
              const input = document.querySelector('input'), label = document.querySelector('label')
              const news = document.getElementById('news')
              const LONGEST = 2560

              async function shrink(file) {
                const image = new Image()
                image.src = URL.createObjectURL(file)
                try {
                  await image.decode()
                  const scale = Math.min(1, LONGEST / Math.max(image.naturalWidth, image.naturalHeight))
                  const canvas = document.createElement('canvas')
                  canvas.width = Math.round(image.naturalWidth * scale)
                  canvas.height = Math.round(image.naturalHeight * scale)
                  canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height)
                  return await new Promise(done => canvas.toBlob(done, 'image/jpeg', 0.9))
                } finally {
                  URL.revokeObjectURL(image.src)
                }
              }

              input.onchange = async () => {
                const files = [...input.files]
                let added = 0, unreadable = 0, problem = ''
                label.classList.add('busy')
                for (const file of files) {
                  news.textContent = 'Sending ' + (added + unreadable + 1) + ' of ' + files.length
                  let photo = null
                  try { photo = await shrink(file) } catch (e) { }
                  if (!photo) { unreadable++; continue }
                  try {
                    const answer = await fetch(location.pathname, { method: 'POST', body: photo })
                    if (!answer.ok) problem = await answer.text()
                  } catch (e) {
                    problem = 'The TV has closed this page. Open it there again and scan the new code'
                  }
                  if (problem) break
                  added++
                }
                const said = ['Added ' + added + (added === 1 ? ' photo' : ' photos')]
                if (unreadable) said.push(unreadable + ' could not be read')
                if (problem) said.push(problem)
                news.textContent = said.join('. ') + '.'
                label.classList.remove('busy')
                input.value = ''
              }
            </script>
        """.trimIndent()
    }
}
