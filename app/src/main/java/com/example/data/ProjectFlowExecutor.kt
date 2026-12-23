package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.xpath.XPathConstants
import javax.xml.xpath.XPathFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Small, hardened RSS/XML parser. External entities, DTDs and external schemas are disabled.
 * The same parser is used by flow actions and unit tests.
 */
internal object FeedXmlParser {
    data class RssItem(val title: String, val description: String, val link: String)

    fun parseRssItems(xml: String): List<RssItem> {
        val document = parseDocument(xml)
        val nodes = document.getElementsByTagName("item")
        return (0 until nodes.length).map { index ->
            val item = nodes.item(index) as? Element
            fun field(name: String): String =
                item?.getElementsByTagName(name)?.item(0)?.textContent?.trim().orEmpty()
            RssItem(field("title"), field("description"), field("link"))
        }
    }

    fun evaluateXPath(xml: String, expression: String): String {
        require(expression.isNotBlank() && expression.length <= 512) {
            "XPath expression must contain 1 to 512 characters"
        }
        val document = parseDocument(xml)
        val xpath = XPathFactory.newInstance().newXPath()
        return xpath.evaluate(expression, document, XPathConstants.STRING) as String
    }

    private fun parseDocument(xml: String): org.w3c.dom.Document {
        require(xml.isNotBlank() && xml.toByteArray(StandardCharsets.UTF_8).size <= 64 * 1024) {
            "XML must be non-empty and no larger than 64 KB"
        }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isXIncludeAware = false
            isExpandEntityReferences = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
            // Use property URI literals: Android's compile SDK omits XMLConstants fields
            // on some API stubs, while the parser accepts these standard JAXP property names.
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }
        }
        return factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    }
}

/**
 * Network boundary for project HTTP_GET actions. Tests can inject a deterministic fake;
 * production requests are HTTPS-only and bounded.
 */
interface HttpGetFetcher {
    suspend fun get(url: String): String
}

/** Executes a text GET request without following redirects or accepting unbounded responses. */
class HttpsGetFetcher(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 10_000,
    private val maxResponseBytes: Int = 64 * 1024
) : HttpGetFetcher {
    override suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val uri = URI(url)
        require(uri.scheme?.equals("https", ignoreCase = true) == true &&
            !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null
        ) { "Only valid HTTPS URLs are allowed" }

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs.coerceIn(1_000, 15_000)
                readTimeout = readTimeoutMs.coerceIn(1_000, 15_000)
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", "text/plain, application/json, application/xml, text/xml")
            }
            val status = connection.responseCode
            check(status in 200..299) {
                if (status in 300..399) "HTTP GET redirects are not followed"
                else "HTTP GET failed with status $status"
            }
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= maxResponseBytes.coerceIn(1, 256 * 1024)) {
                        "HTTP GET response exceeds the 64 KB limit"
                    }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val charsetName = Regex("charset\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE)
                .find(connection.contentType.orEmpty())?.groupValues?.get(1)?.trim()?.trim('"', '\'')
            val charset = runCatching { charsetName?.let(Charset::forName) }.getOrNull()
                ?: StandardCharsets.UTF_8
            String(bytes, charset)
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * App-side boundary for the side effects a project flow is allowed to perform.
 * Implementations own persistence and UI/wallpaper synchronization.
 */
interface ProjectFlowActionHost {
    suspend fun readGlobal(name: String): String?
    suspend fun writeGlobal(name: String, value: String)
    suspend fun setLayerVisibility(layerId: String, visible: Boolean)
    suspend fun startAnimation(layerId: String)
}

/** Executes flow actions in authored order, including bounded HTTPS data fetches. */
class ProjectFlowExecutor(
    private val host: ProjectFlowActionHost,
    private val httpGet: HttpGetFetcher = HttpsGetFetcher(),
    private val wait: suspend (Long) -> Unit = { delay(it) }
) {
    data class Report(
        val completedActionIds: List<String>,
        val failedActionId: String? = null,
        val error: String? = null
    ) {
        val succeeded: Boolean get() = failedActionId == null && error == null
    }

    private fun jsonString(value: String): String = buildString {
        append('"')
        value.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char.code < 0x20) append("\\u%04x".format(char.code)) else append(char)
            }
        }
        append('"')
    }

    suspend fun execute(flow: ProjectFlow): Report {
        if (!flow.enabled) return Report(emptyList(), error = "Flow is disabled")
        if (!ProjectFlowRuntime.validateActions(flow.actions)) {
            return Report(emptyList(), error = "Flow contains invalid actions")
        }

        val completed = mutableListOf<String>()
        for (action in flow.actions) {
            try {
                when (action.type) {
                    FlowActionType.SET_GLOBAL -> host.writeGlobal(action.target, action.value)
                    FlowActionType.INCREMENT_GLOBAL -> {
                        val increment = action.value.toDoubleOrNull()?.takeIf { it.isFinite() }
                            ?: error("Increment value must be finite")
                        val current = host.readGlobal(action.target)?.toDoubleOrNull()
                            ?.takeIf { it.isFinite() }
                            ?: error("Global '${action.target}' is missing or not numeric")
                        val updated = current + increment
                        require(updated.isFinite()) { "Global increment overflowed" }
                        host.writeGlobal(action.target, updated.toString())
                    }
                    FlowActionType.DELAY -> if (action.delayMs > 0L) wait(action.delayMs)
                    FlowActionType.SET_LAYER_VISIBILITY ->
                        host.setLayerVisibility(action.target, action.value.toBooleanStrict())
                    FlowActionType.START_ANIMATION -> host.startAnimation(action.target)
                    FlowActionType.HTTP_GET -> {
                        val response = httpGet.get(action.value)
                        host.writeGlobal(action.target, response)
                    }
                    FlowActionType.RSS_GET -> {
                        val xml = httpGet.get(action.value)
                        val items = FeedXmlParser.parseRssItems(xml)
                        val json = items.joinToString(prefix = "[", postfix = "]") { item ->
                            """{"title":${jsonString(item.title)},"description":${jsonString(item.description)},"link":${jsonString(item.link)}}"""
                        }
                        host.writeGlobal(action.target, json)
                    }
                    FlowActionType.XML_XPATH -> {
                        val xml = httpGet.get(action.value)
                        host.writeGlobal(action.target, FeedXmlParser.evaluateXPath(xml, action.selector))
                    }
                }
                completed += action.id
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                return Report(
                    completedActionIds = completed.toList(),
                    failedActionId = action.id,
                    error = failure.message ?: "Action failed"
                )
            }
        }
        return Report(completedActionIds = completed.toList())
    }
}
