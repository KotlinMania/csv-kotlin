// port-lint: source reader.rs
package io.github.kotlinmania.csv.reader

import io.github.kotlinmania.csv.Terminator
import io.github.kotlinmania.csv.Trim
import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.byterecord.Position
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.error.Result
import io.github.kotlinmania.csv.error.Utf8Error
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.csvcore.readrecordresult.*
import io.github.kotlinmania.rustlang.alloc.io.buffered.bufreader.BufReader
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.io.seek.Seek
import io.github.kotlinmania.rustlang.core.io.seek.SeekFrom
import io.github.kotlinmania.rustlang.core.marker.PhantomData
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.fs.File
import io.github.kotlinmania.rustlang.std.path.Path
import io.github.kotlinmania.serdecore.de.DeserializeOwned
import io.github.kotlinmania.csvcore.Reader as CoreReader
import io.github.kotlinmania.csvcore.ReaderBuilder as CoreReaderBuilder
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * Builds a CSV reader with various configuration knobs.
 *
 * This builder can be used to tweak the field delimiter, record terminator
 * and more. Once a CSV `Reader` is built, its configuration cannot be
 * changed.
 */
public open class ReaderBuilder(
    public var capacity: Int,
    internal var flexible: Boolean,
    internal var hasHeaders: Boolean,
    internal var trim: Trim,
    /**
     * The underlying CSV parser builder.
     *
     * We explicitly put this on the heap because CoreReaderBuilder embeds an
     * entire DFA transition table, which along with other things, tallies up
     * to almost 500 bytes on the stack.
     */
    public var builder: CoreReaderBuilder,
) {
    /**
     * Build a CSV parser from this configuration that reads data from the
     * given file path.
     *
     * If there was a problem opening the file at the given path, then this
     * returns the corresponding error.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     var rdr = when (val tryResult = ReaderBuilder.new().fromPath("foo.csv")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *     for (result in rdr.records()) {
     *         val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *         println("$record")
     *     }
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun fromPath(path: Path): Result<Reader<File>> {
        return RustResult.Ok(Reader.new(this, when (val tryResult = File.open(path)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }))
    }

    /**
     * Build a CSV parser from this configuration that reads data from `rdr`.
     *
     * Note that the CSV reader is buffered automatically, so you should not
     * wrap `rdr` in a buffered reader like `io.BufReader`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\nBoston,United States,4628910\nConcord,United States,42695\n"
     *     var rdr = ReaderBuilder.new().fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     for (result in rdr.records()) {
     *         val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *         println("$record")
     *     }
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> fromReader(rdr: R): Reader<R> = Reader.new(this, rdr)

    /**
     * The field delimiter to use when parsing CSV.
     *
     * The default is `b','`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city;country;pop\nBoston;United States;4628910\n"
     *     var rdr = ReaderBuilder.new().delimiter(59u.toUByte()).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun delimiter(delimiter: UByte): ReaderBuilder {
        this.builder.delimiter(delimiter)
        return this
    }

    /**
     * Whether to treat the first row as a special header row.
     *
     * By default, the first row is treated as a special header row, which
     * means the header is never returned by any of the record reading methods
     * or iterators. When this is disabled (`yes` set to `false`), the first
     * row is not treated specially.
     *
     * Note that the `headers` and `byteHeaders` methods are unaffected by
     * whether this is set. Those methods always return the first record.
     *
     * # Example
     *
     * This example shows what happens when `hasHeaders` is disabled.
     * Namely, the first row is treated just like any other row.
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\nBoston,United States,4628910\n"
     *     var rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     var iter = rdr.records()
     *     // Read the first record.
     *     when (val matchVal = iter.next()) {
     *         null -> {
     *             return Result.Err<Unit, Error>(From.from("expected at least two records but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("city", "country", "pop")))
     *         }
     *     }
     *     // Read the second record.
     *     when (val matchVal1 = iter.next()) {
     *         null -> {
     *             return Result.Err<Unit, Error>(From.from("expected at least two records but got one"))
     *         }
     *         else -> {
     *             val result1 = matchVal1
     *             val record1 = when (val tryResult = result1) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record1 == Vec.from(listOf("Boston", "United States", "4628910")))
     *         }
     *     }
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun hasHeaders(yes: Boolean): ReaderBuilder {
        this.hasHeaders = yes
        return this
    }

    /**
     * Whether the number of fields in records is allowed to change or not.
     *
     * When disabled (which is the default), parsing CSV data will return an
     * error if a record is found with a number of fields different from the
     * number of fields in a previous record.
     *
     * When enabled, this error checking is turned off.
     *
     * # Example: flexible records enabled
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     // Notice that the first row is missing the population count.
     *     val data = "city,country,pop\nBoston,United States\n"
     *     var rdr = ReaderBuilder.new().flexible(true).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "United States")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: flexible records disabled
     *
     * This shows the error that appears when records of unequal length
     * are found and flexible records have been disabled (which is the
     * default).
     *
     * ```kotlin
     * import csv.ErrorKind
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     // Notice that the first row is missing the population count.
     *     val data = "city,country,pop\nBoston,United States\n"
     *     var rdr = ReaderBuilder.new().flexible(false).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         is Err -> {
     *             val err = matchVal.errValue()
     *             when (val matchVal1 = err.kind()) {
     *                 is ErrorKind.UnequalLengths -> {
     *                     val expectedLen = matchVal1.expectedLen
     *                     val len = matchVal1.len
     *                     // The header row has 3 fields...
     *                     check(expectedLen == 3)
     *                     // ... but the first row has only 2 fields.
     *                     check(len == 2)
     *                     Result.Ok<Unit, Error>(Unit)
     *                 }
     *                 else -> {
     *                     val wrong = matchVal1
     *                     Result.Err<Unit, Error>(From.from(RustAllocString.from("expected UnequalLengths error but got $wrong")))
     *                 }
     *             }
     *         }
     *         else -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one errored record but got none"))
     *         }
     *     }
     * }
     * ```
     */
    public open fun flexible(yes: Boolean): ReaderBuilder {
        this.flexible = yes
        return this
    }

    /**
     * Whether fields are trimmed of leading and trailing whitespace or not.
     *
     * By default, no trimming is performed. This method permits one to
     * override that behavior and choose one of the following options:
     *
     * 1. `Trim.Headers` trims only header values.
     * 2. `Trim.Fields` trims only non-header or "field" values.
     * 3. `Trim.All` trims both header and non-header values.
     *
     * A value is only interpreted as a header value if this CSV reader is
     * configured to read a header record (which is the default).
     *
     * When reading string records, characters meeting the definition of
     * Unicode whitespace are trimmed. When reading byte records, characters
     * meeting the definition of ASCII whitespace are trimmed. ASCII
     * whitespace characters correspond to the set `[\t\n\v\f\r ]`.
     *
     * # Example
     *
     * This example shows what happens when all values are trimmed.
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import csv.StringRecord
     * import csv.Trim
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city ,   country ,  pop\nBoston,\"\n   United States\",4628910\nConcord,   United States   ,42695\n"
     *     var rdr = ReaderBuilder.new().trim(Trim.All).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     val records = when (val tryResult = rdr.records().collect<Result<Vec<StringRecord, Global>, csv.Error>>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *     check(records == Vec.from(listOf(Vec.from(listOf("Boston", "United States", "4628910")), Vec.from(listOf("Concord", "United States", "42695")))))
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun trim(trim: Trim): ReaderBuilder {
        this.trim = trim
        return this
    }

    /**
     * The record terminator to use when parsing CSV.
     *
     * A record terminator can be any single byte. The default is a special
     * value, `Terminator.CRLF`, which treats any occurrence of `\r`, `\n`
     * or `\r\n` as a single record terminator.
     *
     * # Example: `$` as a record terminator
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import csv.Terminator
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\$Boston,United States,4628910"
     *     var rdr = ReaderBuilder.new().terminator(Terminator.Any(36u.toUByte())).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun terminator(term: Terminator): ReaderBuilder {
        this.builder.terminator(term.toCore())
        return this
    }

    /**
     * The quote character to use when parsing CSV.
     *
     * The default is `b'"'`.
     *
     * # Example: single quotes instead of double quotes
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\nBoston,United States',4628910\n"
     *     var rdr = ReaderBuilder.new().quote(39u.toUByte()).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun quote(quote: UByte): ReaderBuilder {
        this.builder.quote(quote)
        return this
    }

    /**
     * The escape character to use when parsing CSV.
     *
     * In some variants of CSV, quotes are escaped using a special escape
     * character like `\` (instead of escaping quotes by doubling them).
     *
     * By default, recognizing these idiosyncratic escapes is disabled.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\nBoston,\"The \\\"United\\\" States\",4628910\n"
     *     var rdr = ReaderBuilder.new().escape(92u.toUByte()).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "The \"United\" States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun escape(escape: UByte?): ReaderBuilder {
        this.builder.escape(escape)
        return this
    }

    /**
     * Enable double quote escapes.
     *
     * This is enabled by default, but it may be disabled. When disabled,
     * doubled quotes are not interpreted as escapes.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\nBoston,\"The \"\"United\"\" States\",4628910\n"
     *     var rdr = ReaderBuilder.new().doubleQuote(false).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "The \"United\"\" States\"", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun doubleQuote(yes: Boolean): ReaderBuilder {
        this.builder.doubleQuote(yes)
        return this
    }

    /**
     * Enable or disable quoting.
     *
     * This is enabled by default, but it may be disabled. When disabled,
     * quotes are not treated specially.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\nBoston,\"The United States,4628910\n"
     *     var rdr = ReaderBuilder.new().quoting(false).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "\"The United States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun quoting(yes: Boolean): ReaderBuilder {
        this.builder.quoting(yes)
        return this
    }

    /**
     * The comment character to use when parsing CSV.
     *
     * If the start of a record begins with the byte given here, then that
     * line is ignored by the CSV parser.
     *
     * This is disabled by default.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city,country,pop\n#Concord,United States,42695\nBoston,United States,4628910\n"
     *     var rdr = ReaderBuilder.new().comment(35u.toUByte()).fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun comment(comment: UByte?): ReaderBuilder {
        this.builder.comment(comment)
        return this
    }

    /**
     * A convenience method for specifying a configuration to read ASCII
     * delimited text.
     *
     * This sets the delimiter and record terminator to the ASCII unit
     * separator (`\x1F`) and record separator (`\x1E`), respectively.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * fun example(): Result<Unit, Error> {
     *     val data = "city\u001fcountry\u001fpop\u001eBoston\u001fUnited States\u001f4628910"
     *     var rdr = ReaderBuilder.new().ascii().fromReader(data.encodeToByteArray().map { it.toUByte() })
     *     return when (val matchVal = rdr.records().next()) {
     *         null -> {
     *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
     *         }
     *         else -> {
     *             val result = matchVal
     *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
     *             Result.Ok<Unit, Error>(Unit)
     *         }
     *     }
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun ascii(): ReaderBuilder {
        this.builder.ascii()
        return this
    }

    /**
     * Set the capacity (in bytes) of the buffer used in the CSV reader.
     * This defaults to a reasonable setting.
     */
    public open fun bufferCapacity(capacity: Int): ReaderBuilder {
        this.capacity = capacity
        return this
    }

    /**
     * Enable or disable the NFA for parsing CSV.
     *
     * This is intended to be a debug option. The NFA is always slower than
     * the DFA.
     */
    public open fun nfa(yes: Boolean): ReaderBuilder {
        this.builder.nfa(yes)
        return this
    }

    public companion object {
        public fun default(): ReaderBuilder = ReaderBuilder(capacity = 8 * (1 shl 10), flexible = false, hasHeaders = true, trim = Trim.default(), builder = CoreReaderBuilder.default())

        /**
         * Create a new builder for configuring CSV parsing.
         *
         * To convert a builder into a reader, call one of the methods starting
         * with `from_`.
         *
         * # Example
         *
         * ```kotlin
         * import csv.ReaderBuilder
         * import csv.StringRecord
         * import io.github.kotlinmania.rustlang.core.error.Error
         * import io.github.kotlinmania.rustlang.core.result.Result
         *
         * fun example(): Result<Unit, Error> {
         *     val data = "city,country,pop\nBoston,United States,4628910\nConcord,United States,42695\n"
         *     var rdr = ReaderBuilder.new().fromReader(data.encodeToByteArray().map { it.toUByte() })
         *     val records = when (val tryResult = rdr.records().collect<Result<Vec<StringRecord, Global>, csv.Error>>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
         *     check(records == Vec.from(listOf(Vec.from(listOf("Boston", "United States", "4628910")), Vec.from(listOf("Concord", "United States", "42695")))))
         *     return Result.Ok<Unit, Error>(Unit)
         * }
         * return Result.Ok(Unit)
         * ```
         */
        public fun new(): ReaderBuilder = ReaderBuilder.default()
    }
}

/**
 * A already configured CSV reader.
 *
 * A CSV reader takes as input CSV data and transforms that into standard Rust
 * values. The most flexible way to read CSV data is as a sequence of records,
 * where a record is a sequence of fields and each field is a string. However,
 * a reader can also deserialize CSV data into Rust types like `Long` or
 * `(String, Double, Double, Double)` or even a custom struct automatically using
 * Serde.
 *
 * # Configuration
 *
 * A CSV reader has a couple convenient constructor methods like `fromPath`
 * and `fromReader`. However, if you want to configure the CSV reader to use
 * a different delimiter or quote character (among many other things), then
 * you should use a [`ReaderBuilder`](struct.ReaderBuilder.html) to construct
 * a `Reader`. For example, to change the field delimiter:
 *
 * ```kotlin
 * import csv.ReaderBuilder
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city;country;pop\nBoston;United States;4628910\n"
 *     var rdr = ReaderBuilder.new().delimiter(59u.toUByte()).fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     return when (val matchVal = rdr.records().next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 *
 * # Error handling
 *
 * In general, CSV *parsing* does not ever return an error. That is, there is
 * no such thing as malformed CSV data. Instead, this reader will prioritize
 * finding a parse over rejecting CSV data that it does not understand. This
 * choice was inspired by other popular CSV parsers, but also because it is
 * pragmatic. CSV data varies wildly, so even if the CSV data is malformed,
 * it might still be possible to work with the data. In the land of CSV, there
 * is no "right" or "wrong," only "right" and "less right."
 *
 * With that said, a number of errors can occur while reading CSV data:
 *
 * * By default, all records in CSV data must have the same number of fields.
 *   If a record is found with a different number of fields than a prior
 *   record, then an error is returned. This behavior can be disabled by
 *   enabling flexible parsing via the `flexible` method on
 *   [`ReaderBuilder`](struct.ReaderBuilder.html).
 * * When reading CSV data from a resource (like a file), it is possible for
 *   reading from the underlying resource to fail. This will return an error.
 *   For subsequent calls to the `Reader` after encountering a such error
 *   (unless `seek` is used), it will behave as if end of file had been
 *   reached, in order to avoid running into infinite loops when still
 *   attempting to read the next record when one has errored.
 * * When reading CSV data into `String` or `String` fields (e.g., via a
 *   [`StringRecord`](struct.StringRecord.html)), UTF-8 is strictly
 *   enforced. If CSV data is invalid UTF-8, then an error is returned. If
 *   you want to read invalid UTF-8, then you should use the byte oriented
 *   APIs such as [`ByteRecord`](struct.ByteRecord.html). If you need explicit
 *   support for another encoding entirely, then you'll need to use another
 *   crate to transcode your CSV data to UTF-8 before parsing it.
 * * When using Serde to deserialize CSV data into Rust types, it is possible
 *   for a number of additional errors to occur. For example, deserializing
 *   a field `xyz` into an `Int` field will result in an error.
 *
 * For more details on the precise semantics of errors, see the
 * [`Error`](enum.Error.html) type.
 */
public open class Reader<R>(
    /**
     * The underlying CSV parser.
     *
     * We explicitly put this on the heap because CoreReader embeds an entire
     * DFA transition table, which along with other things, tallies up to
     * almost 500 bytes on the stack.
     */
    public var core: CoreReader,
    /**
     * The underlying reader.
     */
    public var rdr: BufReader<R>,
    /**
     * Various state tracking.
     *
     * There is more state embedded in the `CoreReader`.
     */
    public var state: ReaderState,
) {
    public companion object {
        /**
         * Create a new CSV reader given a builder and a source of underlying
         * bytes.
         */
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> new(builder: ReaderBuilder, rdr: R): Reader<R> = Reader(core = builder.builder.build(), rdr = BufReader.withCapacity(builder.capacity, rdr), state = ReaderState(headers = null, hasHeaders = builder.hasHeaders, flexible = builder.flexible, trim = builder.trim, firstFieldCount = null, curPos = Position.new(), first = false, seeked = false, eof = ReaderEofState.NotEof))

        /**
         * Create a new CSV parser with a default configuration for the given
         * reader.
         *
         * To customize CSV parsing, use a `ReaderBuilder`.
         *
         * # Example
         *
         * ```kotlin
         * import csv.Reader
         * import io.github.kotlinmania.rustlang.core.error.Error
         * import io.github.kotlinmania.rustlang.core.result.Result
         *
         * fun example(): Result<Unit, Error> {
         *     val data = "city,country,pop\nBoston,United States,4628910\nConcord,United States,42695\n"
         *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
         *     for (result in rdr.records()) {
         *         val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
         *         println("$record")
         *     }
         *     return Result.Ok<Unit, Error>(Unit)
         * }
         * return Result.Ok(Unit)
         * ```
         */
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> fromReader(rdr: R): Reader<R> = ReaderBuilder.new().fromReader(rdr)
    }
}

public open class ReaderState(
    /**
     * When set, this contains the first row of any parsed CSV data.
     *
     * This is always populated, regardless of whether `hasHeaders` is set.
     */
    public var headers: Headers?,
    /**
     * When set, the first row of parsed CSV data is excluded from things
     * that read records, like iterators and `readRecord`.
     */
    public var hasHeaders: Boolean,
    /**
     * When set, there is no restriction on the length of records. When not
     * set, every record must have the same number of fields, or else an error
     * is reported.
     */
    public var flexible: Boolean,
    public var trim: Trim,
    /**
     * The number of fields in the first record parsed.
     */
    public var firstFieldCount: ULong?,
    /**
     * The current position of the parser.
     *
     * Note that this position is only observable by callers at the start
     * of a record. More granular positions are not supported.
     */
    public var curPos: Position,
    /**
     * Whether the first record has been read or not.
     */
    public var first: Boolean,
    /**
     * Whether the reader has been seeked or not.
     */
    public var seeked: Boolean,
    /**
     * Whether EOF of the underlying reader has been reached or not.
     *
     * IO errors on the underlying reader will be considered as an EOF for
     * subsequent read attempts, as it would be incorrect to keep on trying
     * to read when the underlying reader has broken.
     *
     * For clarity, having the best `Debug` impl and in case they need to be
     * treated differently at some point, we store whether the `EOF` is
     * considered because an actual EOF happened, or because we encoundered
     * an IO error.
     * This has no additional runtime cost.
     */
    public var eof: ReaderEofState,
) {
    public open fun addRecord(record: ByteRecord): Result<Unit> {
        val i = this.curPos.record()
        this.curPos.setRecord(i.checkedAdd(1uL)!!)
        if (!this.flexible) {
            when (val matchVal = this.firstFieldCount) {
                null -> this.firstFieldCount = record.len().toULong()
                else -> {
                    val expected = matchVal
                    if (record.len().toULong() != expected) {
                        return RustResult.Err(Error.new(ErrorKind.UnequalLengths(pos = record.position(), expectedLen = expected, len = record.len().toULong())))
                    }
                }
            }
        }
        return RustResult.Ok(Unit)
    }

    public companion object
}

/**
 * Whether EOF of the underlying reader has been reached or not.
 *
 * IO errors on the underlying reader will be considered as an EOF for
 * subsequent read attempts, as it would be incorrect to keep on trying
 * to read when the underlying reader has broken.
 *
 * For clarity, having the best `Debug` impl and in case they need to be
 * treated differently at some point, we store whether the `EOF` is
 * considered because an actual EOF happened, or because we encoundered
 * an IO error
 */
public sealed class ReaderEofState {
    public data object NotEof : ReaderEofState()
    public data object Eof : ReaderEofState()
    public data object IOError : ReaderEofState()

    public fun rustEquals(other: ReaderEofState): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        NotEof -> 0
        Eof -> 1
        IOError -> 2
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
 * Headers encapsulates any data associated with the headers of CSV data.
 *
 * The headers always correspond to the first row.
 */
public open class Headers internal constructor(
    /**
     * The header, as raw bytes.
     */
    public var byteRecord: ByteRecord,
    stringRecordCtorArg: RustResult<StringRecord, Utf8Error>,
) {
    /**
     * The header, as valid UTF-8 (or a UTF-8 error).
     */
    public var stringRecord: RustResult<StringRecord, Utf8Error> = stringRecordCtorArg
        internal set

    public companion object {
        public operator fun invoke(
            byteRecord: ByteRecord,
            stringRecord: RustResult<StringRecord, Utf8Error>,
        ): Headers = Headers(
            byteRecord = byteRecord,
            stringRecordCtorArg = stringRecord,
        )
    }
}

/**
 * Create a new CSV parser with a default configuration for the given
 * file path.
 *
 * To customize CSV parsing, use a `ReaderBuilder`.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     var rdr = when (val tryResult = Reader.fromPath("foo.csv")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *     for (result in rdr.records()) {
 *         val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *         println("$record")
 *     }
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun Reader.Companion.fromPath(path: Path): Result<Reader<File>> = ReaderBuilder.new().fromPath(path)

/**
 * Returns a borrowed iterator over deserialized records.
 *
 * Each item yielded by this iterator is a `Result<D, Error>`.
 * Therefore, in order to access the record, callers must handle the
 * possibility of error (typically with `tryBlock` or `?`).
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this does not include the first record. Additionally,
 * if `hasHeaders` is enabled, then deserializing into a struct will
 * automatically align the values in each row to the fields of a struct
 * based on the header row.
 *
 * # Example
 *
 * This shows how to deserialize CSV data into normal Rust structs. The
 * fields of the header row are used to match up the values in each row
 * to the fields of the struct.
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * open class Row(
 *     public var city: RustAllocString,
 *     public var country: RustAllocString,
 *     @serde(rename = "popcount")
 *     public var population: ULong,
 * )
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,popcount\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.deserialize()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record: Row = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Row(city = RustAllocString.from("Boston"), country = RustAllocString.from("United States"), population = 4628910uL))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 *
 * # Rules
 *
 * For the most part, any Rust type that maps straight-forwardly to a CSV
 * record is supported. This includes maps, structs, tuples and tuple
 * structs. Other Rust types, such as `Vec`s, arrays, and enums have
 * a more complicated story. In general, when working with CSV data, one
 * should avoid *nested sequences* as much as possible.
 *
 * Maps, structs, tuples and tuple structs map to CSV records in a simple
 * way. Tuples and tuple structs decode their fields in the order that
 * they are defined. Structs will do the same only if `hasHeaders` has
 * been disabled using [`ReaderBuilder`](struct.ReaderBuilder.html),
 * otherwise, structs and maps are deserialized based on the fields
 * defined in the header row. (If there is no header row, then
 * deserializing into a map will result in an error.)
 *
 * Nested sequences are supported in a limited capacity. Namely, they
 * are flattened. As a result, it's often useful to use a `Vec` to capture
 * a "tail" of fields in a record:
 *
 * ```kotlin
 * import csv.ReaderBuilder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * open class Row(public var label: RustAllocString, public var values: Vec<Int, Global>)
 * fun example(): Result<Unit, Error> {
 *     val data = "foo,1,2,3"
 *     var rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.deserialize()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record: Row = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Row(label = RustAllocString.from("foo"), values = Vec.from(listOf(1, 2, 3))))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 *
 * In the above example, adding another field to the `Row` struct after
 * the `values` field will result in a deserialization error. This is
 * because the deserializer doesn't know when to stop reading fields
 * into the `values` vector, so it will consume the rest of the fields in
 * the record leaving none left over for the additional field.
 *
 * Finally, simple enums in Rust can be deserialized as well. Namely,
 * enums must either be variants with no arguments or variants with a
 * single argument. Variants with no arguments are deserialized based on
 * which variant name the field matches. Variants with a single argument
 * are deserialized based on which variant can store the data. The latter
 * is only supported when using "untagged" enum deserialization. The
 * following example shows both forms in action:
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * @serde(renameAll = "lowercase")
 * sealed class Label {
 *     public data object Celsius : Label()
 *     public data object Fahrenheit : Label()
 *
 *     public fun rustEquals(other: Label): Boolean = this == other
 *
 *     private fun kmDiscriminant(): Int =
 *         when (this) {
 *         Celsius -> 0
 *         Fahrenheit -> 1
 *         }
 *
 *     public fun toByte(): Byte = kmDiscriminant().toByte()
 *
 *     public fun toUByte(): UByte = kmDiscriminant().toUByte()
 *
 *     public fun toShort(): Short = kmDiscriminant().toShort()
 *
 *     public fun toUShort(): UShort = kmDiscriminant().toUShort()
 *
 *     public fun toInt(): Int = kmDiscriminant()
 *
 *     public fun toUInt(): UInt = kmDiscriminant().toUInt()
 *
 *     public fun toLong(): Long = kmDiscriminant().toLong()
 *
 *     public fun toULong(): ULong = kmDiscriminant().toULong()
 * }
 * @serde(untagged)
 * sealed class Number {
 *     public data class Integer(public var value: Long) : Number()
 *     public data class Float(public var value: Double) : Number()
 *
 *     public fun rustEquals(other: Number): Boolean = this == other
 * }
 * open class Row(public var label: Label, public var value: Number)
 * fun example(): Result<Unit, Error> {
 *     val data = "label,value\ncelsius,22.2222\nfahrenheit,72\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.deserialize()
 *     // Read the first record.
 *     when (val matchVal = iter.next()) {
 *         null -> {
 *             return Result.Err<Unit, Error>(From.from("expected at least two records but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record: Row = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Row(label = Label.Celsius, value = Number.Float(22.2222)))
 *         }
 *     }
 *     // Read the second record.
 *     return when (val matchVal1 = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least two records but got only one"))
 *         }
 *         else -> {
 *             val result1 = matchVal1
 *             val record1: Row = when (val tryResult = result1) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record1 == Row(label = Label.Fahrenheit, value = Number.Integer(72L)))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D> Reader<R>.deserialize(): DeserializeRecordsIter<R, D> where D : DeserializeOwned = DeserializeRecordsIter.new(this)

/**
 * Returns an owned iterator over deserialized records.
 *
 * Each item yielded by this iterator is a `Result<D, Error>`.
 * Therefore, in order to access the record, callers must handle the
 * possibility of error (typically with `tryBlock` or `?`).
 *
 * This is mostly useful when you want to return a CSV iterator or store
 * it somewhere.
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this does not include the first record. Additionally,
 * if `hasHeaders` is enabled, then deserializing into a struct will
 * automatically align the values in each row to the fields of a struct
 * based on the header row.
 *
 * For more detailed deserialization rules, see the documentation on the
 * `deserialize` method.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * open class Row(
 *     public var city: RustAllocString,
 *     public var country: RustAllocString,
 *     @serde(rename = "popcount")
 *     public var population: ULong,
 * )
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,popcount\nBoston,United States,4628910\n"
 *     val rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.intoDeserialize()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record: Row = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Row(city = RustAllocString.from("Boston"), country = RustAllocString.from("United States"), population = 4628910uL))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D> Reader<R>.intoDeserialize(): DeserializeRecordsIntoIter<R, D> where D : DeserializeOwned = DeserializeRecordsIntoIter.new(this)

/**
 * Returns a borrowed iterator over all records as strings.
 *
 * Each item yielded by this iterator is a `Result<StringRecord, Error>`.
 * Therefore, in order to access the record, callers must handle the
 * possibility of error (typically with `tryBlock` or `?`).
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this does not include the first record.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.records()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.records(): StringRecordsIter<R> = StringRecordsIter.new(this)

/**
 * Returns an owned iterator over all records as strings.
 *
 * Each item yielded by this iterator is a `Result<StringRecord, Error>`.
 * Therefore, in order to access the record, callers must handle the
 * possibility of error (typically with `tryBlock` or `?`).
 *
 * This is mostly useful when you want to return a CSV iterator or store
 * it somewhere.
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this does not include the first record.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     val rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.intoRecords()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.intoRecords(): StringRecordsIntoIter<R> = StringRecordsIntoIter.new(this)

/**
 * Returns a borrowed iterator over all records as raw bytes.
 *
 * Each item yielded by this iterator is a `Result<ByteRecord, Error>`.
 * Therefore, in order to access the record, callers must handle the
 * possibility of error (typically with `tryBlock` or `?`).
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this does not include the first record.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.byteRecords()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.byteRecords(): ByteRecordsIter<R> = ByteRecordsIter.new(this)

/**
 * Returns an owned iterator over all records as raw bytes.
 *
 * Each item yielded by this iterator is a `Result<ByteRecord, Error>`.
 * Therefore, in order to access the record, callers must handle the
 * possibility of error (typically with `tryBlock` or `?`).
 *
 * This is mostly useful when you want to return a CSV iterator or store
 * it somewhere.
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this does not include the first record.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     val rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var iter = rdr.intoByteRecords()
 *     return when (val matchVal = iter.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.intoByteRecords(): ByteRecordsIntoIter<R> = ByteRecordsIntoIter.new(this)

/**
 * Returns a reference to the first row read by this parser.
 *
 * If no row has been read yet, then this will force parsing of the first
 * row.
 *
 * If there was a problem parsing the row or if it wasn't valid UTF-8,
 * then this returns an error.
 *
 * If the underlying reader emits EOF before any data, then this returns
 * an empty record.
 *
 * Note that this method may be used regardless of whether `hasHeaders`
 * was enabled (but it is enabled by default).
 *
 * # Example
 *
 * This example shows how to get the header row of CSV data. Notice that
 * the header row does not appear as a record in the iterator!
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     // We can read the headers before iterating.
 *     run {
 *         // `headers` borrows from the reader, so we put this in its
 *         // own scope. That way, the borrow ends before we try iterating
 *         // below. Alternatively, we could clone the headers.
 *         val headers = when (val tryResult = rdr.headers()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *         check(headers == Vec.from(listOf("city", "country", "pop")))
 *     }
 *     when (val matchVal = rdr.records().next()) {
 *         null -> {
 *             return Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *         }
 *     }
 *     // We can also read the headers after iterating.
 *     val headers1 = when (val tryResult = rdr.headers()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *     check(headers1 == Vec.from(listOf("city", "country", "pop")))
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.headers(): Result<StringRecord> {
    if (this.state.headers == null) {
        val record = ByteRecord.new()
        when (val tryResult = this.readByteRecordImpl(record)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
        this.setHeadersImpl(RustResult.Err<StringRecord, ByteRecord>(record))
    }
    val headers = this.state.headers!!
    return run {
        val matchVal = headers.stringRecord
        when (matchVal) { is RustResult.Ok -> {
            val record1 = matchVal.okValue()
            RustResult.Ok(record1)
        }; is RustResult.Err -> {
            val err = matchVal.errValue()
            RustResult.Err(Error.new(ErrorKind.Utf8(pos = headers.byteRecord.position(), err = err.clone())))
        } }
    }
}

/**
 * Returns a reference to the first row read by this parser as raw bytes.
 *
 * If no row has been read yet, then this will force parsing of the first
 * row.
 *
 * If there was a problem parsing the row then this returns an error.
 *
 * If the underlying reader emits EOF before any data, then this returns
 * an empty record.
 *
 * Note that this method may be used regardless of whether `hasHeaders`
 * was enabled (but it is enabled by default).
 *
 * # Example
 *
 * This example shows how to get the header row of CSV data. Notice that
 * the header row does not appear as a record in the iterator!
 *
 * ```kotlin
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     // We can read the headers before iterating.
 *     run {
 *         // `headers` borrows from the reader, so we put this in its
 *         // own scope. That way, the borrow ends before we try iterating
 *         // below. Alternatively, we could clone the headers.
 *         val headers = when (val tryResult = rdr.byteHeaders()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *         check(headers == Vec.from(listOf("city", "country", "pop")))
 *     }
 *     when (val matchVal = rdr.byteRecords().next()) {
 *         null -> {
 *             return Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *         }
 *     }
 *     // We can also read the headers after iterating.
 *     val headers1 = when (val tryResult = rdr.byteHeaders()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *     check(headers1 == Vec.from(listOf("city", "country", "pop")))
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.byteHeaders(): Result<ByteRecord> {
    if (this.state.headers == null) {
        val record = ByteRecord.new()
        when (val tryResult = this.readByteRecordImpl(record)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
        this.setHeadersImpl(RustResult.Err<StringRecord, ByteRecord>(record))
    }
    return RustResult.Ok(this.state.headers!!.byteRecord)
}

/**
 * Set the headers of this CSV parser manually.
 *
 * This overrides any other setting (including `setByteHeaders`). Any
 * automatic detection of headers is disabled. This may be called at any
 * time.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import csv.StringRecord
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     check(when (val tryResult = rdr.headers()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) } == Vec.from(listOf("city", "country", "pop")))
 *     rdr.setHeaders(StringRecord.from(Vec.from(listOf("a", "b", "c"))))
 *     check(when (val tryResult = rdr.headers()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) } == Vec.from(listOf("a", "b", "c")))
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.setHeaders(headers: StringRecord) {
    this.setHeadersImpl(RustResult.Ok<StringRecord, ByteRecord>(headers))
}

/**
 * Set the headers of this CSV parser manually as raw bytes.
 *
 * This overrides any other setting (including `setHeaders`). Any
 * automatic detection of headers is disabled. This may be called at any
 * time.
 *
 * # Example
 *
 * ```kotlin
 * import csv.ByteRecord
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     check(when (val tryResult = rdr.byteHeaders()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) } == Vec.from(listOf("city", "country", "pop")))
 *     rdr.setByteHeaders(ByteRecord.from(Vec.from(listOf("a", "b", "c"))))
 *     check(when (val tryResult = rdr.byteHeaders()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) } == Vec.from(listOf("a", "b", "c")))
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.setByteHeaders(headers: ByteRecord) {
    this.setHeadersImpl(RustResult.Err<StringRecord, ByteRecord>(headers))
}

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.setHeadersImpl(headers: RustResult<StringRecord, ByteRecord>) {
    // If we have string headers, then get byte headers. But if we have
    // byte headers, then get the string headers (or a UTF-8 error).
    var (strHeaders1, byteHeaders) =
        when (headers) { is RustResult.Ok -> {
            val string = headers.okValue()
            val bytes = string.clone().intoByteRecord()
            Pair(RustResult.Ok(string), bytes)
        }; is RustResult.Err -> {
            val bytes1 = headers.errValue()
            run {
                val matchVal = StringRecord.fromByteRecord(bytes1.clone())
                when (matchVal) { is RustResult.Ok -> {
                    val strHeaders = matchVal.okValue()
                    Pair(RustResult.Ok(strHeaders), bytes1)
                }; is RustResult.Err -> {
                    val err = matchVal.errValue()
                    Pair(RustResult.Err(err.utf8Error().clone()), bytes1)
                } }
            }
        } }
    if (this.state.trim.shouldTrimHeaders()) {
        when (val matchVal1 = strHeaders1.asMut()) {
            is RustResult.Ok -> {
                val strHeaders2 = matchVal1.okValue()
                strHeaders2.trim()
            }
            else -> {}
        }
        byteHeaders.trim()
    }
    this.state.headers = Headers(byteRecord = byteHeaders, stringRecord = strHeaders1)
}

/**
 * Read a single row into the given record. Returns false when no more
 * records could be read.
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this will never read the first record.
 *
 * This method is useful when you want to read records as fast as
 * as possible. It's less ergonomic than an iterator, but it permits the
 * caller to reuse the `StringRecord` allocation, which usually results
 * in higher throughput.
 *
 * Records read via this method are guaranteed to have a position set
 * on them, even if the reader is at EOF or if an error is returned.
 *
 * # Example
 *
 * ```kotlin
 * import csv.Reader
 * import csv.StringRecord
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var record = StringRecord.new()
 *     return if (when (val tryResult = rdr.readRecord(record)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }) {
 *         check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *         Result.Ok<Unit, Error>(Unit)
 *     } else {
 *         Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.readRecord(record: StringRecord): Result<Boolean> {
    val result = record.read(this)
    // We need to trim again because trimming string records includes
    // Unicode whitespace. (ByteRecord trimming only includes ASCII
    // whitespace.)
    if (this.state.trim.shouldTrimFields()) {
        record.trim()
    }
    return result
}

/**
 * Read a single row into the given byte record. Returns false when no
 * more records could be read.
 *
 * If `hasHeaders` was enabled via a `ReaderBuilder` (which is the
 * default), then this will never read the first record.
 *
 * This method is useful when you want to read records as fast as
 * as possible. It's less ergonomic than an iterator, but it permits the
 * caller to reuse the `ByteRecord` allocation, which usually results
 * in higher throughput.
 *
 * Records read via this method are guaranteed to have a position set
 * on them, even if the reader is at EOF or if an error is returned.
 *
 * # Example
 *
 * ```kotlin
 * import csv.ByteRecord
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,pop\nBoston,United States,4628910\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     var record = ByteRecord.new()
 *     return if (when (val tryResult = rdr.readByteRecord(record)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }) {
 *         check(record == Vec.from(listOf("Boston", "United States", "4628910")))
 *         Result.Ok<Unit, Error>(Unit)
 *     } else {
 *         Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.readByteRecord(record: ByteRecord): Result<Boolean> {
    if (!this.state.seeked && !this.state.hasHeaders && !this.state.first) {
        // If the caller indicated "no headers" and we haven't yielded the
        // first record yet, then we should yield our header row if we have
        // one.
        when (val matchVal = this.state.headers) {
            null -> {}
            else -> {
                val headers = matchVal
                this.state.first = true
                record.cloneFrom(headers.byteRecord)
                if (this.state.trim.shouldTrimFields()) {
                    record.trim()
                }
                return RustResult.Ok(!record.isEmpty())
            }
        }
    }
    val ok = when (val tryResult = this.readByteRecordImpl(record)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
    this.state.first = true
    if (!this.state.seeked && this.state.headers == null) {
        this.setHeadersImpl(RustResult.Err<StringRecord, ByteRecord>(record.clone()))
        // If the end user indicated that we have headers, then we should
        // never return the first row. Instead, we should attempt to
        // read and return the next one.
        if (this.state.hasHeaders) {
            val result = this.readByteRecordImpl(record)
            if (this.state.trim.shouldTrimFields()) {
                record.trim()
            }
            return result
        }
    }
    if (this.state.trim.shouldTrimFields()) {
        record.trim()
    }
    return RustResult.Ok(ok)
}

/**
 * Read a byte record from the underlying CSV reader, without accounting
 * for headers.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.readByteRecordImpl(record: ByteRecord): Result<Boolean> {
    record.clear()
    record.setPosition(this.state.curPos.clone())
    if (this.state.eof != ReaderEofState.NotEof) {
        return RustResult.Ok(false)
    }
    var (outlen, endlen) = Pair(0, 0)
    while (true) {
        val (res, nin, nout, nend) = run {
            val inputRes = this.rdr.fillBuf()
            if (inputRes.isErr()) {
                this.state.eof = ReaderEofState.IOError
            }
            val input = when (val tryResult = inputRes) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
            val (fields, ends) = record.asParts()
            run { val subSlice1 = fields.asSlice().subList(outlen, fields.len()).toMutableList(); val subSlice2 = ends.asSlice().subList(endlen, ends.len()).toMutableList(); try { this.core.readRecord(input, subSlice1, subSlice2) } finally { for (subIdx1 in subSlice1.indices) fields.set((outlen) + subIdx1, subSlice1[subIdx1]); for (subIdx2 in subSlice2.indices) ends.set((endlen) + subIdx2, subSlice2[subIdx2]) } }
        }
        this.rdr.consume(nin)
        val byte = this.state.curPos.byte()
        this.state.curPos.setByte(byte + nin.toULong()).setLine(this.core.line())
        outlen += nout
        endlen += nend
        when (res) {
            InputEmpty -> { continue }
            OutputFull -> {
                record.expandFields()
                continue
            }
            OutputEndsFull -> {
                record.expandEnds()
                continue
            }
            Record -> {
                record.setLen(endlen)
                when (val tryResult = this.state.addRecord(record)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
                return RustResult.Ok(true)
            }
            End -> {
                this.state.eof = ReaderEofState.Eof
                return RustResult.Ok(false)
            }
        }
    }
}

/**
 * Return the current position of this CSV reader.
 *
 * The byte offset in the position returned can be used to `seek` this
 * reader. In particular, seeking to a position returned here on the same
 * data will result in parsing the same subsequent record.
 *
 * # Example: reading the position
 *
 * ```kotlin
 * import csv.Position
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.Cursor
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,popcount\nBoston,United States,4628910\nConcord,United States,42695\n"
 *     val rdr = Reader.fromReader(Cursor.new(data))
 *     var iter = rdr.intoRecords()
 *     var pos = Position.new()
 *     while (true) {
 *         // Read the position immediately before each record.
 *         val nextPos = iter.reader().position()
 *         if (iter.next() == null) {
 *             break
 *         }
 *         pos = nextPos
 *     }
 *     // `pos` should now be the position immediately before the last
 *     // record.
 *     check(pos.byte() == 51)
 *     check(pos.line() == 3)
 *     check(pos.record() == 2)
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.position(): Position = this.state.curPos

/**
 * Returns true if and only if this reader has been exhausted.
 *
 * When this returns true, no more records can be read from this reader
 * (unless it has been seeked to another position).
 *
 * # Example
 *
 * ```kotlin
 * import csv.Position
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.Cursor
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,popcount\nBoston,United States,4628910\nConcord,United States,42695\n"
 *     var rdr = Reader.fromReader(Cursor.new(data))
 *     check(!rdr.isDone())
 *     for (result in rdr.records()) {
 *         when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *     }
 *     check(rdr.isDone())
 *     return Result.Ok<Unit, Error>(Unit)
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.isDone(): Boolean = this.state.eof != ReaderEofState.NotEof

/**
 * Returns true if and only if this reader has been configured to
 * interpret the first record as a header record.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.hasHeaders(): Boolean = this.state.hasHeaders

/**
 * Returns a reference to the underlying reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.getRef(): R = this.rdr.getRef()

/**
 * Returns a mutable reference to the underlying reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.getMut(): R = this.rdr.getMut()

/**
 * Unwraps this CSV reader, returning the underlying reader.
 *
 * Note that any leftover data inside this reader's internal buffer is
 * lost.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> Reader<R>.intoInner(): R = this.rdr.intoInner()

/**
 * Seeks the underlying reader to the position given.
 *
 * This comes with a few caveats:
 *
 * * Any internal buffer associated with this reader is cleared.
 * * If the given position does not correspond to a position immediately
 *   before the start of a record, then the behavior of this reader is
 *   unspecified.
 * * Any special logic that skips the first record in the CSV reader
 *   when reading or iterating over records is disabled.
 *
 * If the given position has a byte offset equivalent to the current
 * position, then no seeking is performed.
 *
 * If the header row has not already been read, then this will attempt
 * to read the header row before seeking. Therefore, it is possible that
 * this returns an error associated with reading CSV data.
 *
 * Note that seeking is performed based only on the byte offset in the
 * given position. Namely, the record or line numbers in the position may
 * be incorrect, but this will cause any future position generated by
 * this CSV reader to be similarly incorrect.
 *
 * # Example: seek to parse a record twice
 *
 * ```kotlin
 * import csv.Position
 * import csv.Reader
 * import io.github.kotlinmania.rustlang.core.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.Cursor
 *
 * fun example(): Result<Unit, Error> {
 *     val data = "city,country,popcount\nBoston,United States,4628910\nConcord,United States,42695\n"
 *     val rdr = Reader.fromReader(Cursor.new(data))
 *     var iter = rdr.intoRecords()
 *     var pos = Position.new()
 *     while (true) {
 *         // Read the position immediately before each record.
 *         val nextPos = iter.reader().position()
 *         if (iter.next() == null) {
 *             break
 *         }
 *         pos = nextPos
 *     }
 *     // Now seek the reader back to `pos`. This will let us read the
 *     // last record again.
 *     when (val tryResult = iter.readerMut().seek(pos)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *     var iter1 = iter.intoReader().intoRecords()
 *     return when (val matchVal = iter1.next()) {
 *         null -> {
 *             Result.Err<Unit, Error>(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record = when (val tryResult = result) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
 *             check(record == Vec.from(listOf("Concord", "United States", "42695")))
 *             Result.Ok<Unit, Error>(Unit)
 *         }
 *     }
 * }
 * return Result.Ok(Unit)
 * ```
 */
public fun <R> Reader<R>.seek(pos: Position): Result<Unit> where R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, R : io.github.kotlinmania.rustlang.core.io.seek.Seek {
    when (val tryResult = this.byteHeaders()) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
    this.state.seeked = true
    if (pos.byte() == this.state.curPos.byte()) {
        return RustResult.Ok(Unit)
    }
    when (val tryResult = this.rdr.seek(SeekFrom.Start(pos.byte()))) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
    this.core.reset()
    this.core.setLine(pos.line())
    this.state.curPos = pos
    this.state.eof = ReaderEofState.NotEof
    return RustResult.Ok(Unit)
}

/**
 * This is like `seek`, but provides direct control over how the seeking
 * operation is performed via `io.SeekFrom`.
 *
 * The `pos` position given *should* correspond the position indicated
 * by `seekFrom`, but there is no requirement. If the `pos` position
 * given is incorrect, then the position information returned by this
 * reader will be similarly incorrect.
 *
 * If the header row has not already been read, then this will attempt
 * to read the header row before seeking. Therefore, it is possible that
 * this returns an error associated with reading CSV data.
 *
 * Unlike `seek`, this will always cause an actual seek to be performed.
 */
public fun <R> Reader<R>.seekRaw(seekFrom: SeekFrom, pos: Position): Result<Unit> where R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, R : io.github.kotlinmania.rustlang.core.io.seek.Seek {
    when (val tryResult = this.byteHeaders()) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
    this.state.seeked = true
    when (val tryResult = this.rdr.seek(seekFrom)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err(tryResult.errValue()) }
    this.core.reset()
    this.core.setLine(pos.line())
    this.state.curPos = pos
    this.state.eof = ReaderEofState.NotEof
    return RustResult.Ok(Unit)
}

/**
 * An owned iterator over deserialized records.
 *
 * The type parameter `R` refers to the underlying `io.Read` type, and `D`
 * refers to the type that this iterator will deserialize a record into.
 */
public open class DeserializeRecordsIntoIter<R, D>(
    public var rdr: Reader<R>,
    public var rec: StringRecord,
    public var headers: StringRecord?,
    public var priv: PhantomData<D>,
) {
    public companion object {
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> new(rdr: Reader<R>): DeserializeRecordsIntoIter<R, D> {
            val headers =
                if (!rdr.state.hasHeaders) {
                    null
                } else {
                    rdr.headers().ok()
                }
            return DeserializeRecordsIntoIter<R, D>(rdr = rdr, rec = StringRecord.new(), headers = headers, priv = PhantomData())
        }
    }
}

/**
 * Return a reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIntoIter<R, D>.reader(): Reader<R> = this.rdr

/**
 * Return a mutable reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIntoIter<R, D>.readerMut(): kotlin.reflect.KMutableProperty0<Reader<R>> {
    return this::rdr
}

/**
 * Drop this iterator and return the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIntoIter<R, D>.intoReader(): Reader<R> = this.rdr

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIntoIter<R, D>.next(deserializeDFn: (DeRecordWrap) -> Any?): Result<D>? =
    run {
        val matchVal = this.rdr.readRecord(this.rec)
        when {
            matchVal is RustResult.Err -> {
                val err = matchVal.errValue()
                RustResult.Err<D, Error>(err)
            }
            matchVal is RustResult.Ok && matchVal.okValue() == false -> null
            matchVal is RustResult.Ok && matchVal.okValue() == true -> this.rec.deserialize(this.headers, deserializeDFn)
            else -> error("unreachable")
        }
    }

/**
 * A borrowed iterator over deserialized records.
 *
 * The scope parameter `r` refers to the scope of the underlying
 * CSV `Reader`. The type parameter `R` refers to the underlying `io.Read`
 * type, and `D` refers to the type that this iterator will deserialize a
 * record into.
 */
public open class DeserializeRecordsIter<R, D>(
    public var rdr: Reader<R>,
    public var rec: StringRecord,
    public var headers: StringRecord?,
    public var priv: PhantomData<D>,
) {
    public companion object {
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> new(rdr: Reader<R>): DeserializeRecordsIter<R, D> {
            val headers =
                if (!rdr.state.hasHeaders) {
                    null
                } else {
                    rdr.headers().ok()
                }
            return DeserializeRecordsIter<R, D>(rdr = rdr, rec = StringRecord.new(), headers = headers, priv = PhantomData())
        }
    }
}

/**
 * Return a reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIter<R, D>.reader(): Reader<R> = this.rdr

/**
 * Return a mutable reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIter<R, D>.readerMut(): Reader<R> = this.rdr

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>, D : DeserializeOwned> DeserializeRecordsIter<R, D>.next(deserializeDFn: (DeRecordWrap) -> Any?): Result<D>? =
    run {
        val matchVal = this.rdr.readRecord(this.rec)
        when {
            matchVal is RustResult.Err -> {
                val err = matchVal.errValue()
                RustResult.Err<D, Error>(err)
            }
            matchVal is RustResult.Ok && matchVal.okValue() == false -> null
            matchVal is RustResult.Ok && matchVal.okValue() == true -> this.rec.deserialize(this.headers, deserializeDFn)
            else -> error("unreachable")
        }
    }

/**
 * An owned iterator over records as strings.
 */
public open class StringRecordsIntoIter<R>(
    public var rdr: Reader<R>,
    public var rec: StringRecord,
) {
    public companion object {
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> new(rdr: Reader<R>): StringRecordsIntoIter<R> = StringRecordsIntoIter(rdr = rdr, rec = StringRecord.new())
    }
}

/**
 * Return a reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIntoIter<R>.reader(): Reader<R> = this.rdr

/**
 * Return a mutable reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIntoIter<R>.readerMut(): kotlin.reflect.KMutableProperty0<Reader<R>> {
    return this::rdr
}

/**
 * Drop this iterator and return the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIntoIter<R>.intoReader(): Reader<R> = this.rdr

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIntoIter<R>.next(): Result<StringRecord>? =
    run {
        val matchVal = this.rdr.readRecord(this.rec)
        when {
            matchVal is RustResult.Err -> {
                val err = matchVal.errValue()
                RustResult.Err<StringRecord, Error>(err)
            }
            matchVal is RustResult.Ok && matchVal.okValue() == true -> RustResult.Ok<StringRecord, Error>(this.rec.cloneTruncated())
            matchVal is RustResult.Ok && matchVal.okValue() == false -> null
            else -> error("unreachable")
        }
    }

/**
 * A borrowed iterator over records as strings.
 *
 * The scope parameter `r` refers to the scope of the underlying
 * CSV `Reader`.
 */
public open class StringRecordsIter<R>(
    public var rdr: Reader<R>,
    public var rec: StringRecord,
) {
    public companion object {
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> new(rdr: Reader<R>): StringRecordsIter<R> = StringRecordsIter(rdr = rdr, rec = StringRecord.new())
    }
}

/**
 * Return a reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIter<R>.reader(): Reader<R> = this.rdr

/**
 * Return a mutable reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIter<R>.readerMut(): Reader<R> = this.rdr

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> StringRecordsIter<R>.next(): Result<StringRecord>? =
    run {
        val matchVal = this.rdr.readRecord(this.rec)
        when {
            matchVal is RustResult.Err -> {
                val err = matchVal.errValue()
                RustResult.Err<StringRecord, Error>(err)
            }
            matchVal is RustResult.Ok && matchVal.okValue() == true -> RustResult.Ok<StringRecord, Error>(this.rec.cloneTruncated())
            matchVal is RustResult.Ok && matchVal.okValue() == false -> null
            else -> error("unreachable")
        }
    }

/**
 * An owned iterator over records as raw bytes.
 */
public open class ByteRecordsIntoIter<R>(
    public var rdr: Reader<R>,
    public var rec: ByteRecord,
) {
    public companion object {
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> new(rdr: Reader<R>): ByteRecordsIntoIter<R> = ByteRecordsIntoIter(rdr = rdr, rec = ByteRecord.new())
    }
}

/**
 * Return a reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIntoIter<R>.reader(): Reader<R> = this.rdr

/**
 * Return a mutable reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIntoIter<R>.readerMut(): kotlin.reflect.KMutableProperty0<Reader<R>> {
    return this::rdr
}

/**
 * Drop this iterator and return the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIntoIter<R>.intoReader(): Reader<R> = this.rdr

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIntoIter<R>.next(): Result<ByteRecord>? =
    run {
        val matchVal = this.rdr.readByteRecord(this.rec)
        when {
            matchVal is RustResult.Err -> {
                val err = matchVal.errValue()
                RustResult.Err<ByteRecord, Error>(err)
            }
            matchVal is RustResult.Ok && matchVal.okValue() == true -> RustResult.Ok<ByteRecord, Error>(this.rec.cloneTruncated())
            matchVal is RustResult.Ok && matchVal.okValue() == false -> null
            else -> error("unreachable")
        }
    }

/**
 * A borrowed iterator over records as raw bytes.
 *
 * The scope parameter `r` refers to the scope of the underlying
 * CSV `Reader`.
 */
public open class ByteRecordsIter<R>(
    public var rdr: Reader<R>,
    public var rec: ByteRecord,
) {
    public companion object {
        public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> new(rdr: Reader<R>): ByteRecordsIter<R> = ByteRecordsIter(rdr = rdr, rec = ByteRecord.new())
    }
}

/**
 * Return a reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIter<R>.reader(): Reader<R> = this.rdr

/**
 * Return a mutable reference to the underlying CSV reader.
 */
public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIter<R>.readerMut(): Reader<R> = this.rdr

public fun <R : io.github.kotlinmania.rustlang.alloc.io.read.Read<R>> ByteRecordsIter<R>.next(): Result<ByteRecord>? =
    run {
        val matchVal = this.rdr.readByteRecord(this.rec)
        when {
            matchVal is RustResult.Err -> {
                val err = matchVal.errValue()
                RustResult.Err<ByteRecord, Error>(err)
            }
            matchVal is RustResult.Ok && matchVal.okValue() == true -> RustResult.Ok<ByteRecord, Error>(this.rec.cloneTruncated())
            matchVal is RustResult.Ok && matchVal.okValue() == false -> null
            else -> error("unreachable")
        }
    }
