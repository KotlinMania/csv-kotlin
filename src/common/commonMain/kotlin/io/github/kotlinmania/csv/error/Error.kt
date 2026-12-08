// port-lint: source error.rs
package io.github.kotlinmania.csv.error

import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.byterecord.Position
import io.github.kotlinmania.csv.deserializer.DeserializeError
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.fmt.fmt
import io.github.kotlinmania.rustlang.core.error.Error as StdError
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * A type alias for `Result<T, csv.Error>`.
 */
public typealias Result<T> = io.github.kotlinmania.rustlang.core.result.Result<T, Error>

/**
 * An error that can occur when processing CSV data.
 *
 * This error can happen when writing or reading CSV data.
 *
 * There are some important scenarios where an error is impossible to occur.
 * For example, if a CSV reader is used on an in-memory buffer with the
 * `flexible` option enabled and one is reading records as raw byte strings,
 * then no error can occur.
 */
public open class Error(
    public var value: ErrorKind,
) : StdError {
    public var field0: ErrorKind
        get() = value
        set(v) {
            value = v
        }

    /**
     * Return the specific type of this error.
     */
    public open fun kind(): ErrorKind = this.value

    /**
     * Unwrap this error into its underlying type.
     */
    public open fun intoKind(): ErrorKind = this.value

    /**
     * Returns true if this is an I/O error.
     *
     * If this is true, the underlying `ErrorKind` is guaranteed to be
     * `ErrorKind.Io`.
     */
    public open fun isIoError(): Boolean =
        when (this.value) {
            is ErrorKind.Io -> true
            else -> false
        }

    /**
     * Return the position for this error, if one exists.
     *
     * This is a convenience function that permits callers to easily access
     * the position on an error without doing case analysis on `ErrorKind`.
     */
    public open fun position(): Position? = this.value.position()

    public open fun fmt(f: StringBuilder): io.github.kotlinmania.rustlang.core.result.Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        run {
            val matchVal = this.value
            when {
                matchVal is ErrorKind.Io -> {
                    val (err) = matchVal
                    err.fmt(f)
                }
                matchVal is ErrorKind.Utf8 && matchVal.pos == null -> {
                    val err1 = matchVal.err
                    run { f.append("CSV parse error: field ${err1.field()}: $err1"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                matchVal is ErrorKind.Utf8 && matchVal.pos != null -> {
                    val pos = matchVal.pos!!
                    val err2 = matchVal.err
                    run { f.append("CSV parse error: record ${pos.record()} (line ${pos.line()}, field: ${err2.field()}, byte: ${pos.byte()}): $err2"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                matchVal is ErrorKind.UnequalLengths && matchVal.pos == null -> {
                    val expectedLen = matchVal.expectedLen
                    val len = matchVal.len
                    run { f.append("CSV error: found record with $len fields, but the previous record has $expectedLen fields"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                matchVal is ErrorKind.UnequalLengths && matchVal.pos != null -> {
                    val pos1 = matchVal.pos!!
                    val expectedLen1 = matchVal.expectedLen
                    val len1 = matchVal.len
                    run { f.append("CSV error: record ${pos1.record()} (line: ${pos1.line()}, byte: ${pos1.byte()}): found record with $len1 fields, but the previous record has $expectedLen1 fields"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                matchVal == ErrorKind.Seek -> run { f.append("CSV error: cannot access headers of CSV data when the parser was seeked before the first record could be read"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                matchVal is ErrorKind.Serialize -> {
                    val (err3) = matchVal
                    run { f.append("CSV write error: $err3"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                matchVal is ErrorKind.Deserialize && matchVal.pos == null -> {
                    val err4 = matchVal.err
                    run { f.append("CSV deserialize error: $err4"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                matchVal is ErrorKind.Deserialize && matchVal.pos != null -> {
                    val pos2 = matchVal.pos!!
                    val err5 = matchVal.err
                    run { f.append("CSV deserialize error: record ${pos2.record()} (line: ${pos2.line()}, byte: ${pos2.byte()}): $err5"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
                }
                else -> error("unreachable")
            }
        }

    public companion object {
        /**
         * A crate private constructor for `Error`.
         */
        public fun new(kind: ErrorKind): Error = Error(kind)

        public fun from(err: io.github.kotlinmania.rustlang.core.io.error.Error): Error = Error.new(ErrorKind.Io(err))
    }
}

/**
 * The specific type of an error.
 */
public sealed class ErrorKind {
    /**
     * An I/O error that occurred while reading CSV data.
     */
    public data class Io(public var value: io.github.kotlinmania.rustlang.core.io.error.Error) : ErrorKind()
    /**
     * A UTF-8 decoding error that occured while reading CSV data into Rust
     * `String`s.
     */
    public data class Utf8(public var pos: Position?, public var err: Utf8Error) : ErrorKind()
    /**
     * This error occurs when two records with an unequal number of fields
     * are found. This error only occurs when the `flexible` option in a
     * CSV reader/writer is disabled.
     */
    public data class UnequalLengths(public var pos: Position?, public var expectedLen: ULong, public var len: ULong) : ErrorKind()
    /**
     * This error occurs when either the `byteHeaders` or `headers` methods
     * are called on a CSV reader that was asked to `seek` before it parsed
     * the first record.
     */
    public data object Seek : ErrorKind()
    /**
     * An error of this kind occurs only when using the Serde serializer.
     */
    public data class Serialize(public var value: RustAllocString) : ErrorKind()
    /**
     * An error of this kind occurs only when performing automatic
     * deserialization with serde.
     */
    public data class Deserialize(public var pos: Position?, public var err: DeserializeError) : ErrorKind()

    /**
     * Return the position for this error, if one exists.
     *
     * This is a convenience function that permits callers to easily access
     * the position on an error without doing case analysis on `ErrorKind`.
     */
    public open fun position(): Position? =
        when (this) {
            is ErrorKind.Utf8 -> {
                val pos = this.pos
                pos.asRef()
            }
            is ErrorKind.UnequalLengths -> {
                val pos1 = this.pos
                pos1.asRef()
            }
            is ErrorKind.Deserialize -> {
                val pos2 = this.pos
                pos2.asRef()
            }
            else -> null
        }
}

public fun fromError(err: Error): io.github.kotlinmania.rustlang.core.io.error.Error = io.github.kotlinmania.rustlang.core.io.error.Error.new(io.github.kotlinmania.rustlang.core.io.error.ErrorKind.Other, err)

/**
 * A UTF-8 validation error during record conversion.
 *
 * This occurs when attempting to convert a `ByteRecord` into a
 * `StringRecord`.
 */
public open class FromUtf8Error(
    public var record: ByteRecord,
    public var err: Utf8Error,
) : StdError {
    public open fun clone(): FromUtf8Error = FromUtf8Error(record, err)

    /**
     * Access the underlying `ByteRecord` that failed UTF-8 validation.
     */
    public open fun intoByteRecord(): ByteRecord = this.record

    /**
     * Access the underlying UTF-8 validation error.
     */
    public open fun utf8Error(): Utf8Error = this.err

    public open fun fmt(f: StringBuilder): io.github.kotlinmania.rustlang.core.result.Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.err.fmt(f)

    public open fun source(): StdError? = this.err

    public companion object {
        /**
         * Create a new FromUtf8Error.
         */
        public fun new(record: ByteRecord, err: Utf8Error): FromUtf8Error = FromUtf8Error(record = record, err = err)
    }
}

/**
 * A UTF-8 validation error.
 *
 * This occurs when attempting to convert a `ByteRecord` into a
 * `StringRecord`.
 *
 * The error includes the index of the field that failed validation, and the
 * last byte at which valid UTF-8 was verified.
 */
public open class Utf8Error(
    /**
     * The field index of a byte record in which UTF-8 validation failed.
     */
    internal var field: Int,
    /**
     * The index into the given field up to which valid UTF-8 was verified.
     */
    internal var validUpTo: Int,
) : StdError {
    public open fun clone(): Utf8Error = Utf8Error(field, validUpTo)

    /**
     * The field index of a byte record in which UTF-8 validation failed.
     */
    public open fun field(): Int = this.field

    /**
     * The index into the given field up to which valid UTF-8 was verified.
     */
    public open fun validUpTo(): Int = this.validUpTo

    public open fun fmt(f: StringBuilder): io.github.kotlinmania.rustlang.core.result.Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append("invalid utf-8: invalid UTF-8 in field ${this.field} near byte index ${this.validUpTo}"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public companion object
}

/**
 * Create a new UTF-8 error.
 */
public fun newUtf8Error(field: Int, validUpTo: Int): Utf8Error = Utf8Error(field = field, validUpTo = validUpTo)

/**
 * `IntoInnerError` occurs when consuming a `Writer` fails.
 *
 * Consuming the `Writer` causes a flush to happen. If the flush fails, then
 * this error is returned, which contains both the original `Writer` and
 * the error that occurred.
 *
 * The type parameter `W` is the unconsumed writer.
 */
public open class IntoInnerError<W>(
    public var wtr: W,
    public var err: io.github.kotlinmania.rustlang.core.io.error.Error,
) {
    /**
     * Returns the error which caused the call to `intoInner` to fail.
     *
     * This error was returned when attempting to flush the internal buffer.
     */
    public open fun error(): io.github.kotlinmania.rustlang.core.io.error.Error = this.err

    /**
     * Consumes the [IntoInnerError] and returns the error which caused the
     * call to [`Writer.intoInner`](Writer.intoInner) to fail.
     *
     * Unlike [IntoInnerError.error], this can be used to obtain ownership
     * of the underlying error.
     */
    public open fun intoError(): io.github.kotlinmania.rustlang.core.io.error.Error = this.err

    /**
     * Returns the underlying writer which generated the error.
     *
     * The returned value can be used for error recovery, such as
     * re-inspecting the buffer.
     */
    public open fun intoInner(): W = this.wtr

    public open fun fmt(f: StringBuilder): io.github.kotlinmania.rustlang.core.result.Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.err.fmt(f)

    public open fun fmtDebug(f: StringBuilder): io.github.kotlinmania.rustlang.core.result.Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.err.fmt(f)

    public companion object {
        /**
         * Creates a new `IntoInnerError`.
         *
         * (This is a visibility Note. It's public in this module, but not in the
         * crate.)
         */
        public fun <W> new(wtr: W, err: io.github.kotlinmania.rustlang.core.io.error.Error): IntoInnerError<W> = IntoInnerError(wtr = wtr, err = err)
    }
}
