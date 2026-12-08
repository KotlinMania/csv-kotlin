// port-lint: source writer.rs
package io.github.kotlinmania.csv.writer

import io.github.kotlinmania.csv.QuoteStyle
import io.github.kotlinmania.csv.Terminator
import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.error.IntoInnerError
import io.github.kotlinmania.csv.error.Result
import io.github.kotlinmania.csv.serializer.serialize
import io.github.kotlinmania.csv.serializer.serializeHeader
import io.github.kotlinmania.rustlang.core.num.saturatingSub
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * Builds a CSV writer with various configuration knobs.
 *
 * This builder can be used to tweak the field delimiter, record terminator
 * and more. Once a CSV `Writer` is built, its configuration cannot be
 * changed.
 */
public open class WriterBuilder(
    public var builder: CoreWriterBuilder,
    public var capacity: Int,
    public var flexible: Boolean,
    public var hasHeaders: Boolean,
) {
    /**
     * Build a CSV writer from this configuration that writes data to the
     * given file path. The file is truncated if it already exists.
     *
     * If there was a problem opening the file at the given path, then this
     * returns the corresponding error.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().fromPath("foo.csv").getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     wtr.flush().getOrElse { return Result.failure(it) }
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun fromPath(path: Path): Result<Writer<File>> {
        return RustResult.Ok(Writer.new(this, when (val tryResult = File.create(path)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }))
    }

    /**
     * Build a CSV writer from this configuration that writes data to `wtr`.
     *
     * Note that the CSV writer is buffered automatically, so you should not
     * wrap `wtr` in a buffered writer like `io.BufWriter`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,b,c\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun <W : Write<W>> fromWriter(wtr: W): Writer<W> = Writer.new(this, wtr)

    /**
     * The field delimiter to use when writing CSV.
     *
     * The default is `b','`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().delimiter(59u.toUByte()).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a;b;c\nx;y;z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun delimiter(delimiter: UByte): WriterBuilder {
        this.builder.delimiter(delimiter)
        return this
    }

    /**
     * Whether to write a header row before writing any other row.
     *
     * When this is enabled and the `serialize` method is used to write data
     * with something that contains field names (i.e., a struct), then a
     * header row is written containing the field names before any other row
     * is written.
     *
     * This option has no effect when using other methods to write rows. That
     * is, if you don't use `serialize`, then you must write your header row
     * explicitly if you want a header row.
     *
     * This is enabled by default.
     *
     * # Example: with headers
     *
     * This shows how the header will be automatically written from the field
     * names of a struct.
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * open class Row(
     *     public var city: String,
     *     public var country: String,
     *     // Serde allows us to name our headers exactly,
     *     // even if they don't match our struct field names.
     *     @serde(rename = "popcount")
     *     public var population: ULong,
     * )
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().fromWriter(mutableListOf())
     *     wtr.serialize(Row(city = "Boston", country = "United States", population = 4628910uL)).getOrElse { return Result.failure(it) }
     *     wtr.serialize(Row(city = "Concord", country = "United States", population = 42695uL)).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "city,country,popcount\nBoston,United States,4628910\nConcord,United States,42695\n")
     *     return Result.success(Unit)
     * }
     * ```
     *
     * # Example: without headers
     *
     * This shows that serializing things that aren't structs (in this case,
     * a tuple struct) won't result in a header row being written. This means
     * you usually don't need to set `hasHeaders(false)` unless you
     * explicitly want to both write custom headers and serialize structs.
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().fromWriter(mutableListOf())
     *     wtr.serialize(Triple("Boston", "United States", 4628910)).getOrElse { return Result.failure(it) }
     *     wtr.serialize(Triple("Concord", "United States", 42695)).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "Boston,United States,4628910\nConcord,United States,42695\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun hasHeaders(yes: Boolean): WriterBuilder {
        this.hasHeaders = yes
        return this
    }

    /**
     * Whether the number of fields in records is allowed to change or not.
     *
     * When disabled (which is the default), writing CSV data will return an
     * error if a record is written with a number of fields different from the
     * number of fields written in a previous record.
     *
     * When enabled, this error checking is turned off.
     *
     * # Example: writing flexible records
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().flexible(true).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "b")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,b\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     *
     * # Example: error when `flexible` is disabled
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().flexible(false).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "b")).getOrElse { return Result.failure(it) }
     *     val err = wtr.writeRecord(listOf("x", "y", "z")).unwrapErr()
     *     when (val matchVal = err.kind()) {
     *         is ErrorKind.UnequalLengths -> {
     *             val expectedLen = matchVal.expectedLen
     *             val len = matchVal.len
     *             check(expectedLen == 2)
     *             check(len == 3)
     *         }
     *         else -> {
     *             val wrong = matchVal
     *             error("expected UnequalLengths but got $wrong")
     *         }
     *     }
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun flexible(yes: Boolean): WriterBuilder {
        this.flexible = yes
        return this
    }

    /**
     * The record terminator to use when writing CSV.
     *
     * A record terminator can be any single byte. The default is `\n`.
     *
     * Note that RFC 4180 specifies that record terminators should be `\r\n`.
     * To use `\r\n`, use the special `Terminator.CRLF` value.
     *
     * # Example: CRLF
     *
     * This shows how to use RFC 4180 compliant record terminators.
     *
     * ```kotlin
     * import csv.Terminator
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().terminator(Terminator.CRLF).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,b,c\r\nx,y,z\r\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun terminator(term: Terminator): WriterBuilder {
        this.builder.terminator(term.toCore())
        return this
    }

    /**
     * The quoting style to use when writing CSV.
     *
     * By default, this is set to `QuoteStyle.Necessary`, which will only
     * use quotes when they are necessary to preserve the integrity of data.
     *
     * Note that unless the quote style is set to `Never`, an empty field is
     * quoted if it is the only field in a record.
     *
     * # Example: non-numeric quoting
     *
     * This shows how to quote non-numeric fields only.
     *
     * ```kotlin
     * import csv.QuoteStyle
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().quoteStyle(QuoteStyle.NonNumeric).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "5", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("3.14", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "\"a\",5,\"c\"\n3.14,\"y\",\"z\"\n")
     *     return Result.success(Unit)
     * }
     * ```
     *
     * # Example: never quote
     *
     * This shows how the CSV writer can be made to never write quotes, even
     * if it sacrifices the integrity of the data.
     *
     * ```kotlin
     * import csv.QuoteStyle
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().quoteStyle(QuoteStyle.Never).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "foo\nbar", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("g\"h\"i", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,foo\nbar,c\ng\"h\"i,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun quoteStyle(style: QuoteStyle): WriterBuilder {
        this.builder.quoteStyle(style.toCore())
        return this
    }

    /**
     * The quote character to use when writing CSV.
     *
     * The default is `b'"'`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().quote(39u.toUByte()).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "foo\nbar", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("g'h'i", "y\"y\"y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,foo\nbar',c\n'g''h''i',y\"y\"y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun quote(quote: UByte): WriterBuilder {
        this.builder.quote(quote)
        return this
    }

    /**
     * Enable double quote escapes.
     *
     * This is enabled by default, but it may be disabled. When disabled,
     * quotes in field data are escaped instead of doubled.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().doubleQuote(false).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "foo\"bar", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,\"foo\\\"bar\",c\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun doubleQuote(yes: Boolean): WriterBuilder {
        this.builder.doubleQuote(yes)
        return this
    }

    /**
     * The escape character to use when writing CSV.
     *
     * In some variants of CSV, quotes are escaped using a special escape
     * character like `\` (instead of escaping quotes by doubling them).
     *
     * By default, writing these idiosyncratic escapes is disabled, and is
     * only used when `doubleQuote` is disabled.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().doubleQuote(false).escape(36u.toUByte()).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "foo\"bar", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,\"foo\$\"bar\",c\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun escape(escape: UByte): WriterBuilder {
        this.builder.escape(escape)
        return this
    }

    /**
     * The comment character that will be used when later reading the file.
     *
     * If `quoteStyle` is set to `QuoteStyle.Necessary`, a field will
     * be quoted if the comment character is detected anywhere in the field.
     *
     * The default value is None.
     *
     * # Example
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().comment(35u.toUByte()).fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("# comment", "another")).unwrap()
     *     val buf = wtr.intoInner().unwrap()
     *     check(String.fromUtf8(buf).unwrap() == "\"# comment\",another\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun comment(comment: UByte?): WriterBuilder {
        this.builder.comment(comment)
        return this
    }

    /**
     * Set the capacity (in bytes) of the internal buffer used in the CSV
     * writer. This defaults to a reasonable setting.
     */
    public open fun bufferCapacity(capacity: Int): WriterBuilder {
        this.capacity = capacity
        return this
    }

    public companion object {
        public fun default(): WriterBuilder = WriterBuilder(builder = CoreWriterBuilder.default(), capacity = 8 * (1 shl 10), flexible = false, hasHeaders = true)

        /**
         * Create a new builder for configuring CSV writing.
         *
         * To convert a builder into a writer, call one of the methods starting
         * with `from_`.
         *
         * # Example
         *
         * ```kotlin
         * import csv.WriterBuilder
         * import io.github.kotlinmania.rustlang.core.error.Error
         *
         * fun example(): Result<Unit> {
         *     var wtr = WriterBuilder.new().fromWriter(mutableListOf())
         *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
         *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
         *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
         *     check(data == "a,b,c\nx,y,z\n")
         *     return Result.success(Unit)
         * }
         * ```
         */
        public fun new(): WriterBuilder = WriterBuilder.default()
    }
}

/**
 * An already configured CSV writer.
 *
 * A CSV writer takes as input Rust values and writes those values in a valid
 * CSV format as output.
 *
 * While CSV writing is considerably easier than parsing CSV, a proper writer
 * will do a number of things for you:
 *
 * 1. Quote fields when necessary.
 * 2. Check that all records have the same number of fields.
 * 3. Write records with a single empty field correctly.
 * 4. Automatically serialize normal Rust types to CSV records. When that
 *    type is a struct, a header row is automatically written corresponding
 *    to the fields of that struct.
 * 5. Use buffering intelligently and otherwise avoid allocation. (This means
 *    that callers should not do their own buffering.)
 *
 * All of the above can be configured using a
 * [`WriterBuilder`](struct.WriterBuilder.html).
 * However, a `Writer` has a couple of convenience constructors (`fromPath`
 * and `fromWriter`) that use the default configuration.
 *
 * Note that the default configuration of a `Writer` uses `\n` for record
 * terminators instead of `\r\n` as specified by RFC 4180. Use the
 * `terminator` method on `WriterBuilder` to set the terminator to `\r\n` if
 * it's desired.
 */
public open class Writer<W : Write<W>>(
    public var core: CoreWriter,
    public var wtr: W?,
    public var buf: Buffer,
    public var state: WriterState,
) : AutoCloseable {
    override fun close() {
        this.drop()
    }

    public open fun drop() {
        if (this.wtr != null && !this.state.panicked) {
            this.flush()
        }
    }

    /**
     * Serialize a single record using Serde.
     *
     * # Example
     *
     * This shows how to serialize normal Rust structs as CSV records. The
     * fields of the struct are used to write a header row automatically.
     * (Writing the header row automatically can be disabled by building the
     * CSV writer with a [`WriterBuilder`](struct.WriterBuilder.html) and
     * calling the `hasHeaders` method.)
     *
     * ```kotlin
     * import csv.Writer
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * open class Row(
     *     public var city: String,
     *     public var country: String,
     *     // Serde allows us to name our headers exactly,
     *     // even if they don't match our struct field names.
     *     @serde(rename = "popcount")
     *     public var population: ULong,
     * )
     * fun example(): Result<Unit> {
     *     var wtr = Writer.fromWriter(mutableListOf())
     *     wtr.serialize(Row(city = "Boston", country = "United States", population = 4628910uL)).getOrElse { return Result.failure(it) }
     *     wtr.serialize(Row(city = "Concord", country = "United States", population = 42695uL)).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "city,country,popcount\nBoston,United States,4628910\nConcord,United States,42695\n")
     *     return Result.success(Unit)
     * }
     * ```
     *
     * # Rules
     *
     * The behavior of `serialize` is fairly simple:
     *
     * 1. Nested containers (tuples, `List`s, structs, etc.) are always
     *    flattened (depth-first order).
     *
     * 2. If `hasHeaders` is `true` and the type contains field names, then
     *    a header row is automatically generated.
     *
     * However, some container types cannot be serialized, and if
     * `hasHeaders` is `true`, there are some additional restrictions on the
     * types that can be serialized. See below for details.
     *
     * For the purpose of this section, Rust types can be divided into three
     * categories: scalars, non-struct containers, and structs.
     *
     * ## Scalars
     *
     * Single values with no field names are written like the following. Note
     * that some of the outputs may be quoted, according to the selected
     * quoting style.
     *
     * | Name | Example Type | Example Value | Output |
     * | ---- | ---- | ---- | ---- |
     * | boolean | `Boolean` | `true` | `true` |
     * | integers | `Byte`, `Short`, `Int`, `Long`, `Long`, `UByte`, `UShort`, `UInt`, `ULong`, `ULong` | `5` | `5` |
     * | floats | `Float`, `Double` | `3.14` | `3.14` |
     * | character | `char` | `'☃'` | `☃` |
     * | string | `String` | `"hi"` | `hi` |
     * | bytes | `[UByte]` | `b"hi"[..]` | `hi` |
     * | option | `Option` | `None` | *empty* |
     * | option |          | `Some(5)` | `5` |
     * | unit | `()` | `()` | *empty* |
     * | unit struct | `class Foo;` | `Foo` | `Foo` |
     * | unit enum variant | `sealed class E ( A, B )` | `E.A` | `A` |
     * | newtype struct | `class Foo(UByte);` | `Foo(5)` | `5` |
     * | newtype enum variant | `sealed class E ( A(UByte) )` | `E.A(5)` | `5` |
     *
     * Note that this table includes simple structs and enums. For example, to
     * serialize a field from either an integer or a float type, one can do
     * this:
     *
     * ```kotlin
     * import csv.Writer
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * sealed class Value {
     *     public data class Integer(public var value: Long) : Value()
     *     public data class Float(public var value: Double) : Value()
     * }
     * open class Row(public var label: String, public var value: Value)
     * fun example(): Result<Unit> {
     *     var wtr = Writer.fromWriter(mutableListOf())
     *     wtr.serialize(Row(label = "foo".toString(), value = Value.Integer(3))).getOrElse { return Result.failure(it) }
     *     wtr.serialize(Row(label = "bar".toString(), value = Value.Float(3.14))).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "label,value\nfoo,3\nbar,3.14\n")
     *     return Result.success(Unit)
     * }
     * ```
     *
     * ## Non-Struct Containers
     *
     * Nested containers are flattened to their scalar components, with the
     * exception of a few types that are not allowed:
     *
     * | Name | Example Type | Example Value | Output |
     * | ---- | ---- | ---- | ---- |
     * | sequence | `List<UByte>` | `listOf(1, 2, 3)` | `1, 2, 3` |
     * | tuple | `(UByte, Boolean)` | `(5, true)` | `5, true` |
     * | tuple struct | `Foo(UByte, Boolean)` | `Foo(5, true)` | `5, true` |
     * | tuple enum variant | `sealed class E ( A(UByte, Boolean) )` | `E.A(5, true)` | *error* |
     * | struct enum variant | `sealed class E ( V ( a: UByte, b: Boolean ) )` | `E.V ( a: 5, b: true )` | *error* |
     * | map | `BTreeMap<K, V>` | `BTreeMap.new()` | *error* |
     *
     * ## Structs
     *
     * Like the other containers, structs are flattened to their scalar
     * components:
     *
     * | Name | Example Type | Example Value | Output |
     * | ---- | ---- | ---- | ---- |
     * | struct | `class Foo ( a: UByte, b: Boolean )` | `Foo ( a: 5, b: true )` | `5, true` |
     *
     * If `hasHeaders` is `false`, then there are no additional restrictions;
     * types can be nested arbitrarily. For example:
     *
     * ```kotlin
     * import csv.WriterBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * open class Row(public var label: String, public var values: List<Double>)
     * fun example(): Result<Unit> {
     *     var wtr = WriterBuilder.new().hasHeaders(false).fromWriter(mutableListOf())
     *     wtr.serialize(Row(label = "foo".toString(), values = mutableListOf(1.1234, 2.5678, 3.14))).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "foo,1.1234,2.5678,3.14\n")
     *     return Result.success(Unit)
     * }
     * ```
     *
     * However, if `hasHeaders` were enabled in the above example, then
     * serialization would return an error. Specifically, when `hasHeaders` is
     * `true`, there are two restrictions:
     *
     * 1. Named field values in structs must be scalars.
     *
     * 2. All scalars must be named field values in structs.
     *
     * Other than these two restrictions, types can be nested arbitrarily.
     * Here are a few examples:
     *
     * | Value | Header | Record |
     * | ---- | ---- | ---- |
     * | `(Foo ( x: 5, y: 6 ), Bar ( z: true ))` | `x, y, z` | `5, 6, true` |
     * | `listOf(Foo ( x: 5, y: 6 ), Foo ( x: 7, y: 8 ))` | `x, y, x, y` | `5, 6, 7, 8` |
     * | `(Foo ( x: 5, y: 6 ), listOf(Bar ( z: Baz(true) )))` | `x, y, z` | `5, 6, true` |
     * | `Foo ( x: 5, y: (6, 7) )` | *error: restriction 1* | `5, 6, 7` |
     * | `(5, Foo ( x: 6, y: 7 )` | *error: restriction 2* | `5, 6, 7` |
     * | `(Foo ( x: 5, y: 6 ), true)` | *error: restriction 2* | `5, 6, true` |
     */
    public open fun <S : Serialize> serialize(record: S): Result<Unit> {
        if (this.state.header == HeaderState.Write) {
            val wroteHeader = when (val tryResult = serializeHeader(this, record)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
            if (wroteHeader) {
                when (val tryResult = this.writeTerminator()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
                this.state.header = HeaderState.DidWrite
            } else {
                this.state.header = HeaderState.DidNotWrite
            }
        }
        when (val tryResult = serialize(this, record)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        when (val tryResult = this.writeTerminator()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        return RustResult.Ok(Unit)
    }

    /**
     * Write a single record.
     *
     * This method accepts something that can be turned into an iterator that
     * yields elements that can be represented by a `[UByte]`.
     *
     * This may be called with an empty iterator, which will cause a record
     * terminator to be written. If no fields had been written, then a single
     * empty field is written before the terminator.
     *
     * # Example
     *
     * ```kotlin
     * import csv.Writer
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = Writer.fromWriter(mutableListOf())
     *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,b,c\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun <I> writeRecord(record: I): Result<Unit> where I : Iterable<List<UByte>> {
        for (field in record.iterator()) {
            when (val tryResult = this.writeFieldImpl(field)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        }
        return this.writeTerminator()
    }

    /**
     * Write a single `ByteRecord`.
     *
     * This method accepts a borrowed `ByteRecord` and writes its contents
     * to the underlying writer.
     *
     * This is similar to `writeRecord` except that it specifically requires
     * a `ByteRecord`. This permits the writer to possibly write the record
     * more quickly than the more generic `writeRecord`.
     *
     * This may be called with an empty record, which will cause a record
     * terminator to be written. If no fields had been written, then a single
     * empty field is written before the terminator.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     * import csv.Writer
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = Writer.fromWriter(mutableListOf())
     *     wtr.writeByteRecord(ByteRecord.from(listOf("a", "b", "c"))).getOrElse { return Result.failure(it) }
     *     wtr.writeByteRecord(ByteRecord.from(listOf("x", "y", "z"))).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,b,c\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun writeByteRecord(record: ByteRecord): Result<Unit> {
        if (record.asSlice().isEmpty()) {
            return this.writeRecord(record)
        }
        // The idea here is to find a fast path for shuffling our record into
        // our buffer as quickly as possible. We do this because the underlying
        // "core" CSV writer does a lot of book-keeping to maintain its state
        // oriented API.
        //
        // The fast path occurs when we know our record will fit in whatever
        // space we have left in our buffer. We can actually quickly compute
        // the upper bound on the space required:
        val upperBound = (2 * record.asSlice().len()) + (record.len().saturatingSub(1)) + (2 * record.len()) + 2
        if (this.buf.writable().size < upperBound) {
            return this.writeRecord(record)
        }
        var first = true
        for (field in record.iter()) {
            if (!first) {
                this.buf.writable()[0] = this.core.getDelimiter()
                this.buf.written(1)
            }
            first = false
            if (!this.core.shouldQuote(field)) {
                run { val dstTmp0 = this.buf.writable(); val srcTmp0 = field; for (idxTmp0 in srcTmp0.indices) dstTmp0[idxTmp0] = srcTmp0[idxTmp0] }
                this.buf.written(field.len())
            } else {
                this.buf.writable()[0] = this.core.getQuote()
                this.buf.written(1)
                val (res, nin, nout) = csvcore.quote(field, this.buf.writable(), this.core.getQuote(), this.core.getEscape(), this.core.getDoubleQuote())
                check(res == WriteResult.InputEmpty)
                check(nin == field.len())
                this.buf.written(nout)
                this.buf.writable()[0] = this.core.getQuote()
                this.buf.written(1)
            }
        }
        this.state.fieldsWritten = record.len().toULong()
        return this.writeTerminatorIntoBuffer()
    }

    /**
     * Write a single field.
     *
     * One should prefer using `writeRecord` over this method. It is provided
     * for cases where writing a field at a time is more convenient than
     * writing a record at a time.
     *
     * Note that if this API is used, `writeRecord` should be called with an
     * empty iterator to write a record terminator.
     *
     * # Example
     *
     * ```kotlin
     * import csv.Writer
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var wtr = Writer.fromWriter(mutableListOf())
     *     wtr.writeField("a").getOrElse { return Result.failure(it) }
     *     wtr.writeField("b").getOrElse { return Result.failure(it) }
     *     wtr.writeField("c").getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(null).getOrElse { return Result.failure(it) }
     *     wtr.writeField("x").getOrElse { return Result.failure(it) }
     *     wtr.writeField("y").getOrElse { return Result.failure(it) }
     *     wtr.writeField("z").getOrElse { return Result.failure(it) }
     *     wtr.writeRecord(null).getOrElse { return Result.failure(it) }
     *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
     *     check(data == "a,b,c\nx,y,z\n")
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun writeField(field: List<UByte>): Result<Unit> = this.writeFieldImpl(field)

    /**
     * Implementation of writeField.
     *
     * This is a separate method so we can force the compiler to inline it
     * into writeRecord.
     */
    public open fun writeFieldImpl(field: List<UByte>): Result<Unit> {
        val field1 = field
        if (this.state.fieldsWritten > 0uL) {
            when (val tryResult = this.writeDelimiter()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        }
        var field2 = field1
        while (true) {
            val (res, nin, nout) = this.core.field(field2, this.buf.writable())
            field2 = field2[nin until field2.size]
            this.buf.written(nout)
            when (res) {
                WriteResult.InputEmpty -> {
                    this.state.fieldsWritten += 1uL
                    return RustResult.Ok(Unit)
                }
                WriteResult.OutputFull -> when (val tryResult = this.flushBuf()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
            }
        }
    }

    /**
     * Flush the contents of the internal buffer to the underlying writer.
     *
     * If there was a problem writing to the underlying writer, then an error
     * is returned.
     *
     * Note that this also flushes the underlying writer.
     */
    public open fun flush(): RustResult<Unit, Error> {
        when (val tryResult = this.flushBuf()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = this.wtr!!.flush()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
        return RustResult.Ok<Unit, Error>(Unit)
    }

    /**
     * Flush the contents of the internal buffer to the underlying writer,
     * without flushing the underlying writer.
     */
    public open fun flushBuf(): RustResult<Unit, Error> {
        this.state.panicked = true
        val result = this.wtr!!.writeAll(this.buf.readable())
        this.state.panicked = false
        when (val tryResult = result) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
        this.buf.clear()
        return RustResult.Ok<Unit, Error>(Unit)
    }

    /**
     * Return a reference to the underlying writer.
     */
    public open fun getRef(): W = this.wtr!!

    /**
     * Flush the contents of the internal buffer and return the underlying
     * writer.
     */
    public open fun intoInner(): RustResult<W, IntoInnerError<Writer<W>>> =
        run {
            val matchVal = this.flush()
            when (matchVal) { is RustResult.Ok<*, *> -> {
                RustResult.Ok<W, IntoInnerError<Writer<W>>>((this.wtr.also { this.wtr = null })!!)
            }; is RustResult.Err<*, *> -> {
                val err = matchVal.errValue()
                RustResult.Err<W, IntoInnerError<Writer<W>>>(IntoInnerError.new(this, err))
            } }
        }

    /**
     * Write a CSV delimiter.
     */
    public open fun writeDelimiter(): Result<Unit> {
        while (true) {
            val (res, nout) = this.core.delimiter(this.buf.writable())
            this.buf.written(nout)
            when (res) {
                WriteResult.InputEmpty -> { return RustResult.Ok<Unit, Error>(Unit) }
                WriteResult.OutputFull -> when (val tryResult = this.flushBuf()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
    }

    /**
     * Write a CSV terminator.
     */
    public open fun writeTerminator(): Result<Unit> {
        when (val tryResult = this.checkFieldCount()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
        while (true) {
            val (res, nout) = this.core.terminator(this.buf.writable())
            this.buf.written(nout)
            when (res) {
                WriteResult.InputEmpty -> {
                    this.state.fieldsWritten = 0uL
                    return RustResult.Ok<Unit, Error>(Unit)
                }
                WriteResult.OutputFull -> when (val tryResult = this.flushBuf()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
    }

    /**
     * Write a CSV terminator that is guaranteed to fit into the current
     * buffer.
     */
    public open fun writeTerminatorIntoBuffer(): Result<Unit> {
        when (val tryResult = this.checkFieldCount()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
        when (val matchVal = this.core.getTerminator()) {
            csvcore.Terminator.Crlf -> {
                this.buf.writable()[0] = 13u.toUByte()
                this.buf.writable()[1] = 10u.toUByte()
                this.buf.written(2)
            }
            is csvcore.Terminator.Any -> {
                val (b) = matchVal
                this.buf.writable()[0] = b
                this.buf.written(1)
            }
            else -> error("unreachable")
        }
        this.state.fieldsWritten = 0uL
        return RustResult.Ok<Unit, Error>(Unit)
    }

    public open fun checkFieldCount(): Result<Unit> {
        if (!this.state.flexible) {
            run {
                val matchVal = this.state.firstFieldCount
                when {
                    matchVal == null -> {
                        this.state.firstFieldCount = this.state.fieldsWritten
                    }
                    matchVal != null && matchVal != this.state.fieldsWritten -> {
                        val expected = matchVal
                        return RustResult.Err<Unit, Error>(Error.new(ErrorKind.UnequalLengths(pos = null, expectedLen = expected, len = this.state.fieldsWritten)))
                    }
                    else -> {}
                }
            }
        }
        return RustResult.Ok<Unit, Error>(Unit)
    }

    public companion object {
        public fun <W : Write<W>> new(builder: WriterBuilder, wtr: W): Writer<W> {
            val headerState =
                if (builder.hasHeaders) {
                    HeaderState.Write
                } else {
                    HeaderState.None
                }
            return Writer(core = builder.builder.build(), wtr = wtr, buf = Buffer(buf = MutableList(builder.capacity) { 0u.toUByte() }, len = 0), state = WriterState(header = headerState, flexible = builder.flexible, firstFieldCount = null, fieldsWritten = 0uL, panicked = false))
        }

        /**
         * Build a CSV writer with a default configuration that writes data to
         * `wtr`.
         *
         * Note that the CSV writer is buffered automatically, so you should not
         * wrap `wtr` in a buffered writer like `io.BufWriter`.
         *
         * # Example
         *
         * ```kotlin
         * import csv.Writer
         * import io.github.kotlinmania.rustlang.core.error.Error
         *
         * fun example(): Result<Unit> {
         *     var wtr = Writer.fromWriter(mutableListOf())
         *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
         *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
         *     val data = String.fromUtf8(wtr.intoInner().getOrElse { return Result.failure(it) }).getOrElse { return Result.failure(it) }
         *     check(data == "a,b,c\nx,y,z\n")
         *     return Result.success(Unit)
         * }
         * ```
         */
        public fun <W : Write<W>> fromWriter(wtr: W): Writer<W> = WriterBuilder.new().fromWriter(wtr)
    }
}

public open class WriterState(
    /**
     * Whether the Serde serializer should attempt to write a header row.
     */
    public var header: HeaderState,
    /**
     * Whether inconsistent record lengths are allowed.
     */
    public var flexible: Boolean,
    /**
     * The number of fields written in the first record. This is compared
     * with `fieldsWritten` on all subsequent records to check for
     * inconsistent record lengths.
     */
    public var firstFieldCount: ULong?,
    /**
     * The number of fields written in this record. This is used to report
     * errors for inconsistent record lengths if `flexible` is disabled.
     */
    public var fieldsWritten: ULong,
    /**
     * This is set immediately before flushing the buffer and then unset
     * immediately after flushing the buffer. This avoids flushing the buffer
     * twice if the inner writer panics.
     */
    public var panicked: Boolean,
) {
    public companion object
}

/**
 * HeaderState encodes a small state machine for handling header writes.
 */
public sealed class HeaderState {
    /**
     * Indicates that we should attempt to write a header.
     */
    public data object Write : HeaderState()
    /**
     * Indicates that writing a header was attempted, and a header was written.
     */
    public data object DidWrite : HeaderState()
    /**
     * Indicates that writing a header was attempted, but no headers were
     * written or the attempt failed.
     */
    public data object DidNotWrite : HeaderState()
    /**
     * This state is used when headers are disabled. It cannot transition
     * to any other state.
     */
    public data object None : HeaderState()

    private fun kmDiscriminant(): Int =
        when (this) {
        Write -> 0
        DidWrite -> 1
        DidNotWrite -> 2
        None -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()
}

/**
 * A simple internal buffer for buffering writes.
 *
 * We need this because the `csvCore` APIs want to write into a `[UByte]`,
 * which is not available with the `std.io.BufWriter` API.
 */
public open class Buffer(
    /**
     * The contents of the buffer.
     */
    public var buf: List<UByte>,
    /**
     * The number of bytes written to the buffer.
     */
    public var len: Int,
) {
    /**
     * Returns a slice of the buffer's current contents.
     *
     * The slice returned may be empty.
     */
    public open fun readable(): List<UByte> = ((this.buf).subList(0, this.len))

    /**
     * Returns a mutable slice of the remaining space in this buffer.
     *
     * The slice returned may be empty.
     */
    public open fun writable(): MutableList<UByte> = ((this.buf).subList(this.len, (this.buf).size))

    /**
     * Indicates that `n` bytes have been written to this buffer.
     */
    public open fun written(n: Int) {
        this.len += n
    }

    /**
     * Clear the buffer.
     */
    public open fun clear() {
        this.len = 0
    }

    public companion object
}

/**
 * Build a CSV writer with a default configuration that writes data to the
 * given file path. The file is truncated if it already exists.
 *
 * If there was a problem opening the file at the given path, then this
 * returns the corresponding error.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Writer
 * import io.github.kotlinmania.rustlang.core.error.Error
 *
 * fun example(): Result<Unit> {
 *     var wtr = Writer.fromPath("foo.csv").getOrElse { return Result.failure(it) }
 *     wtr.writeRecord(listOf("a", "b", "c")).getOrElse { return Result.failure(it) }
 *     wtr.writeRecord(listOf("x", "y", "z")).getOrElse { return Result.failure(it) }
 *     wtr.flush().getOrElse { return Result.failure(it) }
 *     return Result.success(Unit)
 * }
 * ```
 */
public fun Writer.Companion.fromPath(path: Path): Result<Writer<File>> = WriterBuilder.new().fromPath(path)
