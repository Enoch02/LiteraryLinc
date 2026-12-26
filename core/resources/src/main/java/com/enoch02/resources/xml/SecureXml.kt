package com.enoch02.resources.xml

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.nio.charset.Charset
import java.util.Locale

internal data class XmlAttribute(
    val localName: String,
    val name: String,
    val prefix: String,
    val namespace: String?,
    val value: String
)

internal data class XmlNode(
    val localName: String,
    val name: String,
    val prefix: String,
    val namespace: String?,
    val attributes: List<XmlAttribute>,
    val children: List<XmlNode>,
    val text: String
) {
    fun attr(name: String): String =
        attributes.firstOrNull { attribute ->
            attribute.localName.equals(name, ignoreCase = true) ||
                    attribute.name.equals(name, ignoreCase = true)
        }?.value.orEmpty()

    fun descendants(): List<XmlNode> {
        val result = mutableListOf<XmlNode>()
        val stack = ArrayDeque<XmlNode>()
        stack.addLast(this)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            result += node
            for (index in node.children.indices.reversed()) {
                stack.addLast(node.children[index])
            }
        }
        return result
    }
}

internal object SecureXml {
    private const val MAX_NESTING_DEPTH = 128

    fun parse(xml: String?): XmlNode? {
        if (xml.isNullOrBlank()) return null
        val text = xml.removePrefix("\uFEFF").trimEnd('\u0000')
        if (containsDoctype(text)) return null

        return try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = true
                try {
                    setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
                } catch (_: Exception) {
                }
            }
            val parser = factory.newPullParser()
            try {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            } catch (_: Exception) {
            }
            parser.setInput(StringReader(text))
            var event = parser.eventType
            while (event != XmlPullParser.START_TAG) {
                if (event == XmlPullParser.END_DOCUMENT) return null
                event = parser.next()
            }
            val root = parseElement(parser, depth = 0)

            event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG, XmlPullParser.ENTITY_REF -> return null
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        if (!parser.text.isNullOrBlank()) return null
                    }
                }
                event = parser.next()
            }
            root
        } catch (_: Exception) {
            null
        }
    }

    fun parse(bytes: ByteArray?): XmlNode? {
        if (bytes == null || bytes.isEmpty()) return null
        val xml = decode(bytes) ?: return null
        return parse(xml)
    }

    private fun containsDoctype(xml: String): Boolean {
        var index = 0
        while (index < xml.length) {
            val next = xml.indexOf('<', index)
            if (next < 0 || next + 1 >= xml.length) return false
            when {
                xml.startsWith("<!--", next) -> {
                    val end = xml.indexOf("-->", next + 4)
                    if (end < 0) return false
                    index = end + 3
                }

                xml.startsWith("<![CDATA[", next) -> {
                    val end = xml.indexOf("]]>", next + 9)
                    if (end < 0) return false
                    index = end + 3
                }

                xml.startsWith("<!DOCTYPE", next, ignoreCase = true) -> return true
                else -> index = next + 1
            }
        }
        return false
    }

    private fun parseElement(parser: XmlPullParser, depth: Int): XmlNode {
        if (depth > MAX_NESTING_DEPTH) {
            throw IllegalArgumentException("XML nesting limit exceeded")
        }
        val parserDepth = parser.depth
        val localName = parser.name.orEmpty().lowercase(Locale.ROOT)
        val prefix = parser.prefix.orEmpty()
        val namespace = parser.namespace
        val qName = if (prefix.isEmpty()) localName else "$prefix:$localName"
        val attributes = buildList {
            for (index in 0 until parser.attributeCount) {
                val attributeName = parser.getAttributeName(index).orEmpty()
                val attributePrefix = parser.getAttributePrefix(index).orEmpty()
                add(
                    XmlAttribute(
                        localName = attributeName.lowercase(Locale.ROOT),
                        name = attributeName,
                        prefix = attributePrefix,
                        namespace = parser.getAttributeNamespace(index),
                        value = parser.getAttributeValue(index).orEmpty()
                    )
                )
            }
        }
        val children = mutableListOf<XmlNode>()
        val directText = StringBuilder()
        var closed = false

        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    directText.append(parser.text.orEmpty())
                }

                XmlPullParser.START_TAG -> {
                    children += parseElement(parser, depth + 1)
                }

                XmlPullParser.END_TAG -> {
                    if (parser.depth == parserDepth) {
                        closed = true
                        break
                    }
                }
            }
            event = parser.next()
        }
        if (!closed) throw IllegalArgumentException("Malformed XML")

        val text = buildString {
            append(directText)
            children.forEach { append(it.text) }
        }

        return XmlNode(
            localName = localName,
            name = qName,
            prefix = prefix,
            namespace = namespace,
            attributes = attributes,
            children = children,
            text = text
        )
    }

    private fun decode(bytes: ByteArray): String? {
        return try {
            val (offset, charset) = when {
                startsWith(bytes, 0x00, 0x00, 0xFE, 0xFF) ->
                    4 to Charset.forName("UTF-32BE")
                startsWith(bytes, 0xFF, 0xFE, 0x00, 0x00) ->
                    4 to Charset.forName("UTF-32LE")
                startsWith(bytes, 0xEF, 0xBB, 0xBF) ->
                    3 to Charsets.UTF_8
                startsWith(bytes, 0xFF, 0xFE) ->
                    2 to Charsets.UTF_16LE
                startsWith(bytes, 0xFE, 0xFF) ->
                    2 to Charsets.UTF_16BE
                startsWith(bytes, 0x00, 0x00, 0x00, 0x3C) ->
                    0 to Charset.forName("UTF-32BE")
                startsWith(bytes, 0x3C, 0x00, 0x00, 0x00) ->
                    0 to Charset.forName("UTF-32LE")
                startsWith(bytes, 0x00, 0x3C) ->
                    0 to Charsets.UTF_16BE
                startsWith(bytes, 0x3C, 0x00) ->
                    0 to Charsets.UTF_16LE
                else ->
                    0 to Charsets.UTF_8
            }
            String(bytes, offset, bytes.size - offset, charset)
                .removePrefix("\uFEFF")
                .trimEnd('\u0000')
        } catch (_: Exception) {
            null
        }
    }

    private fun startsWith(bytes: ByteArray, vararg expected: Int): Boolean {
        if (bytes.size < expected.size) return false
        return expected.indices.all { index ->
            bytes[index].toInt() and 0xFF == expected[index]
        }
    }
}
