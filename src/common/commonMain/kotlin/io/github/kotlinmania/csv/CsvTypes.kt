package io.github.kotlinmania.csv

/**
 * The quoting style to use when writing CSV data.
 */
public sealed class QuoteStyle {
    /**
     * This puts quotes around every field. Always.
     */
    public data object Always : QuoteStyle()
    /**
     * This puts quotes around fields only when necessary.
     *
     * They are necessary when fields contain a quote, delimiter or record
     * terminator. Quotes are also necessary when writing an empty record
     * (which is indistinguishable from a record with one empty field).
     *
     * This is the default.
     */
    public data object Necessary : QuoteStyle()
    /**
     * This puts quotes around all fields that are non-numeric. Namely, when
     * writing a field that does not parse as a valid float or integer, then
     * quotes will be used even if they aren't strictly necessary.
     */
    public data object NonNumeric : QuoteStyle()
    /**
     * This *never* writes quotes, even if it would produce invalid CSV data.
     */
    public data object Never : QuoteStyle()

    private fun kmDiscriminant(): Int =
        when (this) {
        Always -> 0
        Necessary -> 1
        NonNumeric -> 2
        Never -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    public open fun toCore(): io.github.kotlinmania.csvcore.QuoteStyle =
        when (this) {
            QuoteStyle.Always -> io.github.kotlinmania.csvcore.QuoteStyle.Always
            QuoteStyle.Necessary -> io.github.kotlinmania.csvcore.QuoteStyle.Necessary
            QuoteStyle.NonNumeric -> io.github.kotlinmania.csvcore.QuoteStyle.NonNumeric
            QuoteStyle.Never -> io.github.kotlinmania.csvcore.QuoteStyle.Never
        }
}

/**
 * A record terminator.
 *
 * Use this to specify the record terminator while parsing CSV. The default is
 * CRLF, which treats `\r`, `\n` or `\r\n` as a single record terminator.
 */
public sealed class Terminator {
    /**
     * Parses `\r`, `\n` or `\r\n` as a single record terminator.
     */
    public data object Crlf : Terminator()
    /**
     * Parses the byte given as a record terminator.
     */
    public data class Any(public var value: UByte) : Terminator()

    /**
     * Convert this to the csvCore type of the same name.
     */
    public open fun toCore(): io.github.kotlinmania.csvcore.Terminator =
        when (this) {
            Terminator.Crlf -> io.github.kotlinmania.csvcore.Terminator.Crlf
            is Terminator.Any -> {
                val (b) = this
                io.github.kotlinmania.csvcore.Terminator.Any(b)
            }
        }
}

/**
 * The whitespace preservation behaviour when reading CSV data.
 */
public sealed class Trim {
    /**
     * Preserves fields and headers. This is the default.
     */
    public data object None : Trim()
    /**
     * Trim whitespace from headers.
     */
    public data object Headers : Trim()
    /**
     * Trim whitespace from fields, but not headers.
     */
    public data object Fields : Trim()
    /**
     * Trim whitespace from fields and headers.
     */
    public data object All : Trim()

    public fun rustEquals(other: Trim): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        None -> 0
        Headers -> 1
        Fields -> 2
        All -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    public open fun shouldTrimFields(): Boolean = this == Trim.Fields || this == Trim.All

    public open fun shouldTrimHeaders(): Boolean = this == Trim.Headers || this == Trim.All
}
