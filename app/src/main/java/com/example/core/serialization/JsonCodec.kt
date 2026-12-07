package com.example.core.serialization

/**
 * Dependency-free RFC-8259 JSON encoder so domain repositories run identically
 * on Android SQLite and pure-JVM unit tests without org.json stub failures.
 */
object JsonCodec {
  fun encode(value: Any?, pretty: Boolean = false, depth: Int = 0): String = when (value) {
    null -> "null"
    is Boolean, is Int, is Long -> value.toString()
    is Double -> if (value.isFinite()) value.toString() else "null"
    is Float -> if (value.isFinite()) value.toString() else "null"
    is Number -> value.toString()
    is String -> escapeString(value)
    is Map<*, *> -> encodeMap(value, pretty, depth)
    is Iterable<*> -> encodeList(value.toList(), pretty, depth)
    else -> escapeString(value.toString())
  }

  private fun encodeMap(map: Map<*, *>, pretty: Boolean, depth: Int): String {
    if (map.isEmpty()) return "{}"
    val indent = if (pretty) "  ".repeat(depth + 1) else ""
    val closingIndent = if (pretty) "  ".repeat(depth) else ""
    val sep = if (pretty) ",\n" else ","
    val colon = if (pretty) ": " else ":"
    val entries = map.entries.joinToString(sep) { (k, v) ->
      "$indent${escapeString(k.toString())}$colon${encode(v, pretty, depth + 1)}"
    }
    return if (pretty) "{\n$entries\n$closingIndent}" else "{$entries}"
  }

  private fun encodeList(items: List<*>, pretty: Boolean, depth: Int): String {
    if (items.isEmpty()) return "[]"
    val indent = if (pretty) "  ".repeat(depth + 1) else ""
    val closingIndent = if (pretty) "  ".repeat(depth) else ""
    val sep = if (pretty) ",\n" else ","
    val body = items.joinToString(sep) { item ->
      "$indent${encode(item, pretty, depth + 1)}"
    }
    return if (pretty) "[\n$body\n$closingIndent]" else "[$body]"
  }

  private fun escapeString(raw: String): String {
    val sb = StringBuilder(raw.length + 2)
    sb.append('"')
    for (ch in raw) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> if (ch.code < 0x20) {
          sb.append("\\u%04x".format(ch.code))
        } else {
          sb.append(ch)
        }
      }
    }
    sb.append('"')
    return sb.toString()
  }
}

/**
 * Lightweight recursive-descent RFC-8259 JSON parser for held carts and backup recovery.
 */
object SimpleJsonParser {
  fun parseObject(json: String): Map<String, Any?> {
    val parser = Parser(json)
    val value = parser.parseValue()
    @Suppress("UNCHECKED_CAST")
    return value as? Map<String, Any?> ?: throw IllegalArgumentException("Expected JSON object.")
  }

  fun parseArray(json: String): List<Any?> {
    val parser = Parser(json)
    val value = parser.parseValue()
    @Suppress("UNCHECKED_CAST")
    return value as? List<Any?> ?: throw IllegalArgumentException("Expected JSON array.")
  }

  private class Parser(private val input: String) {
    private var idx = 0

    fun parseValue(): Any? {
      skipWhitespace()
      if (idx >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
      return when (val ch = input[idx]) {
        '{' -> parseObject()
        '[' -> parseArray()
        '"' -> parseString()
        't', 'f' -> parseBoolean()
        'n' -> parseNull()
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("Unexpected JSON token '$ch' at $idx")
      }
    }

    private fun parseObject(): Map<String, Any?> {
      idx++ // {
      skipWhitespace()
      val map = linkedMapOf<String, Any?>()
      if (idx < input.length && input[idx] == '}') {
        idx++
        return map
      }
      while (idx < input.length) {
        skipWhitespace()
        val key = parseString()
        skipWhitespace()
        if (idx >= input.length || input[idx] != ':') throw IllegalArgumentException("Expected ':' at $idx")
        idx++
        val value = parseValue()
        map[key] = value
        skipWhitespace()
        if (idx < input.length && input[idx] == ',') {
          idx++
        } else if (idx < input.length && input[idx] == '}') {
          idx++
          return map
        } else {
          throw IllegalArgumentException("Malformed JSON object near $idx")
        }
      }
      throw IllegalArgumentException("Unterminated JSON object")
    }

    private fun parseArray(): List<Any?> {
      idx++ // [
      skipWhitespace()
      val list = mutableListOf<Any?>()
      if (idx < input.length && input[idx] == ']') {
        idx++
        return list
      }
      while (idx < input.length) {
        list.add(parseValue())
        skipWhitespace()
        if (idx < input.length && input[idx] == ',') {
          idx++
        } else if (idx < input.length && input[idx] == ']') {
          idx++
          return list
        } else {
          throw IllegalArgumentException("Malformed JSON array near $idx")
        }
      }
      throw IllegalArgumentException("Unterminated JSON array")
    }

    private fun parseString(): String {
      if (input[idx] != '"') throw IllegalArgumentException("Expected '\"' at $idx")
      idx++
      val sb = StringBuilder()
      while (idx < input.length) {
        val ch = input[idx++]
        when (ch) {
          '"' -> return sb.toString()
          '\\' -> {
            if (idx >= input.length) throw IllegalArgumentException("Unterminated escape")
            when (val esc = input[idx++]) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                val hex = input.substring(idx, (idx + 4).coerceAtMost(input.length))
                sb.append(hex.toInt(16).toChar())
                idx += 4
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(ch)
        }
      }
      throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun parseBoolean(): Boolean {
      return if (input.startsWith("true", idx)) {
        idx += 4
        true
      } else if (input.startsWith("false", idx)) {
        idx += 5
        false
      } else {
        throw IllegalArgumentException("Invalid boolean at $idx")
      }
    }

    private fun parseNull(): Any? {
      if (input.startsWith("null", idx)) {
        idx += 4
        return null
      }
      throw IllegalArgumentException("Invalid null at $idx")
    }

    private fun parseNumber(): Number {
      val start = idx
      while (idx < input.length && input[idx] in "0123456789.-+eE") {
        idx++
      }
      val token = input.substring(start, idx)
      return if (token.contains('.') || token.contains('e', true)) {
        token.toDouble()
      } else {
        token.toLong()
      }
    }

    private fun skipWhitespace() {
      while (idx < input.length && input[idx].isWhitespace()) {
        idx++
      }
    }
  }
}
