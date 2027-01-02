package com.nuvio.tv.core.server

import fi.iki.elonen.NanoHTTPD
import java.io.IOException
import java.security.SecureRandom

/**
 * One form on the home network where a phone can send the AIOStreams address to the TV. It only accepts an address
 * and never shows the stored one. The path holds a random code, so only someone who sees the QR code can use it.
 * The Nuvio import uses the same page for a pasted list, with a larger limit.
 */
class AioStreamsLinkServer private constructor(
    port: Int,
    private val token: String,
    private val page: String,
    private val maxBodyBytes: Long,
    private val onSubmit: (String) -> Reply
) : NanoHTTPD(port) {

    data class Reply(val ok: Boolean, val message: String)

    val path: String get() = "/$token"

    override fun serve(session: IHTTPSession): Response {
        if (session.uri.trimEnd('/') != path) return text(Response.Status.NOT_FOUND, "Not found")
        return when (session.method) {
            Method.GET -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page).private()
            Method.POST -> receive(session)
            else -> text(Response.Status.METHOD_NOT_ALLOWED, "Not allowed")
        }
    }

    private fun receive(session: IHTTPSession): Response {
        val length = session.headers["content-length"]?.toLongOrNull()
        if (length == null || length > maxBodyBytes) return text(Response.Status.BAD_REQUEST, "Too large")
        val body = HashMap<String, String>()
        try {
            session.parseBody(body)
        } catch (e: IOException) {
            return text(Response.Status.BAD_REQUEST, "Bad request")
        } catch (e: ResponseException) {
            return text(Response.Status.BAD_REQUEST, "Bad request")
        }
        val reply = onSubmit(body["postData"].orEmpty())
        return text(if (reply.ok) Response.Status.OK else Response.Status.BAD_REQUEST, reply.message)
    }

    private fun text(status: Response.Status, message: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", message).private()

    private fun Response.private(): Response = apply {
        addHeader("Cache-Control", "no-store")
        addHeader("Referrer-Policy", "no-referrer")
    }

    companion object {
        private const val MAX_URL_BYTES = 16 * 1024L

        /** Short enough to type over from the TV, without characters that look alike. */
        private const val CODE_LENGTH = 6
        private const val CODE_CHARACTERS = "abcdefghjkmnpqrstuvwxyz23456789"
        private const val FIRST_PORT = 8120
        private const val ATTEMPTS = 10

        fun start(
            page: String,
            maxBodyBytes: Long = MAX_URL_BYTES,
            onSubmit: (String) -> Reply
        ): AioStreamsLinkServer? {
            val random = SecureRandom()
            val token = String(CharArray(CODE_LENGTH) { CODE_CHARACTERS[random.nextInt(CODE_CHARACTERS.length)] })
            for (port in FIRST_PORT until FIRST_PORT + ATTEMPTS) {
                val server = AioStreamsLinkServer(port, token, page, maxBodyBytes, onSubmit)
                try {
                    server.start(SOCKET_READ_TIMEOUT, true)
                    return server
                } catch (e: IOException) {
                    server.stop()
                }
            }
            return null
        }

        fun page(
            title: String,
            hint: String,
            button: String,
            sending: String,
            failed: String,
            placeholder: String = "https://…/manifest.json"
        ): String = document(
            title, hint, button, sending, failed,
            fields = field("u", title, placeholder, required = true),
            body = "document.getElementById('u').value.trim()",
            done = "f.remove()"
        )

        /** Two fields for the first start. The body is the address on line one and the TMDB key on line two. */
        fun setupPage(
            title: String,
            hint: String,
            button: String,
            sending: String,
            failed: String,
            addressLabel: String,
            keyLabel: String
        ): String = document(
            title, hint, button, sending, failed,
            fields = "<label for=\"u\">${escape(addressLabel)}</label>" +
                field("u", addressLabel, "https://…/manifest.json", required = false) +
                "<label for=\"k\">${escape(keyLabel)}</label>" +
                field("k", keyLabel, "", required = false),
            body = "document.getElementById('u').value.replace(/\\s/g,'')+'\\n'+" +
                "document.getElementById('k').value.replace(/\\s/g,'')",
            done = "f.remove()"
        )

        private fun field(id: String, label: String, placeholder: String, required: Boolean): String =
            "<textarea id=\"$id\" ${if (required) "required " else ""}autocomplete=\"off\" autocapitalize=\"off\" " +
                "spellcheck=\"false\" aria-label=\"${escape(label)}\" placeholder=\"${escape(placeholder)}\"></textarea>"

        private fun document(
            title: String,
            hint: String,
            button: String,
            sending: String,
            failed: String,
            fields: String,
            body: String,
            done: String
        ): String = """
            <!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1"><title>VYRO</title>
            <style>
            body{background:#08070c;color:#fff;font:17px/1.5 system-ui,sans-serif;margin:0;padding:32px 20px}
            main{max-width:480px;margin:auto}h1{font-size:24px;margin:0 0 8px}p{color:#b8b5c0;margin:0 0 20px}
            label{display:block;margin:14px 0 6px}
            textarea{width:100%;box-sizing:border-box;min-height:${if ("<label" in fields) 70 else 120}px;padding:14px;border-radius:12px;
            border:1px solid #3a3744;background:#16141c;color:#fff;font:16px/1.4 ui-monospace,monospace;word-break:break-all}
            button{width:100%;margin-top:14px;padding:15px;border:0;border-radius:12px;background:#ff6a1f;color:#08070c;
            font:600 17px system-ui,sans-serif}button:disabled{opacity:.5}
            #r{margin-top:18px;color:#fff;white-space:pre-line}
            </style></head><body><main><h1>${escape(title)}</h1><p>${escape(hint)}</p>
            <form id="f">$fields
            <button id="b">${escape(button)}</button></form><p id="r" role="status"></p></main>
            <script>
            var f=document.getElementById('f'),b=document.getElementById('b'),r=document.getElementById('r');
            f.addEventListener('submit',async function(e){e.preventDefault();b.disabled=true;r.textContent='${escape(sending)}';
            try{var a=await fetch(location.pathname,{method:'POST',headers:{'Content-Type':'text/plain; charset=utf-8'},body:$body});
            r.textContent=await a.text();if(a.ok){$done}}catch(x){r.textContent='${escape(failed)}'}b.disabled=false});
            </script></body></html>
        """.trimIndent()

        private fun escape(text: String): String = text
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "’").replace("\\", "")
    }
}
