// port-lint: source debug.rs
package io.github.kotlinmania.csv.debug

import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.str.fromUtf8

/**
 * A type that provides a human readable debug impl for arbitrary bytes.
 *
 * This generally works best when the bytes are presumed to be mostly UTF-8,
 * but will work for anything.
 *
 * N.B. This is copied nearly verbatim from regex-automata. Sigh.
 */
public open class Bytes(
    public var value: List<UByte>,
) {
    public var field0: List<UByte>
        get() = value
        set(v) {
            value = v
        }

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        f.append("\"")
        // This is a sad re-implementation of a similar impl found in bstr.
        var bytes = this.value
        while (true) {
            val matchVal = utf8Decode(bytes)
            if (matchVal == null) break
            val result = matchVal
            val ch1 =
                when (result) { is Result.Ok -> {
                    val ch = result.okValue()
                    ch
                }; is Result.Err -> {
                    val byte = result.errValue()
                    f.append("\\x$byte")
                    bytes = ((bytes).subList(1, (bytes).size))
                    continue
                } }
            bytes = ((bytes).subList(ch1.lenUtf8(), (bytes).size))
            when (ch1) {
                '\u0000' -> { f.append("\\0") }
                // ASCII control characters except \0, \n, \r, \t
                in '\u0001'..'\b', '\u000b', '\u000c', in '\u000e'..'\u0019', '\u007f' -> {
                    f.append("\\x${UInt.from(ch1)}")
                }
                '\n', '\r', '\t' -> {
                    f.append("${ch1.escapeDebug()}")
                }
            }
        }
        f.append("\"")
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object
}

/**
 * Decodes the next UTF-8 encoded codepoint from the given byte slice.
 *
 * If no valid encoding of a codepoint exists at the beginning of the given
 * byte slice, then the first byte is returned instead.
 *
 * This returns `None` if and only if `bytes` is empty.
 */
public fun utf8Decode(bytes: List<UByte>): Result<Char, UByte>? {
    fun len(byte: UByte): Int? =
        if (byte <= 0x7Fu.toUByte()) {
            1
        } else if (byte and 0xC0u.toUByte() == 0x80u.toUByte()) {
            null
        } else if (byte <= 0xDFu.toUByte()) {
            2
        } else if (byte <= 0xEFu.toUByte()) {
            3
        } else if (byte <= 0xF7u.toUByte()) {
            4
        } else {
            null
        }
    if (bytes.isEmpty()) {
        return null
    }
    val len1 =
        run {
            val matchVal = len(bytes[0])
            when {
                matchVal == null -> { return Result.Err(bytes[0]) }
                matchVal != null && matchVal > bytes.size -> { return Result.Err(bytes[0]) }
                matchVal != null && matchVal == 1 -> { return Result.Ok(bytes[0].toInt().toChar()) }
                else -> {
                    val len = matchVal
                    len
                }
            }
        }
    return run {
        val matchVal1 = fromUtf8(((bytes).subList(0, len1)))
        when (matchVal1) { is Result.Ok -> {
            val s = matchVal1.okValue()
            Result.Ok(s.chars().next()!!)
        }; is Result.Err -> {
            Result.Err(bytes[0])
        } }
    }
}
