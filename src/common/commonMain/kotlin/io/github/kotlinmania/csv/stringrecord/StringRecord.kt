// port-lint: source string_record.rs
package io.github.kotlinmania.csv.stringrecord

import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.byterecord.ByteRecordIter
import io.github.kotlinmania.csv.byterecord.Position
import io.github.kotlinmania.csv.byterecord.intoIter
import io.github.kotlinmania.csv.deserializer.deserializeStringRecord
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.error.FromUtf8Error
import io.github.kotlinmania.csv.error.Result
import io.github.kotlinmania.csv.reader.Reader
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.alloc.io.read.Read
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.ops.range.Range
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.rustlang.core.str.fromUtf8Unchecked
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.serdecore.de.Deserialize
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * A single CSV record stored as valid UTF-8 bytes.
 *
 * A string record permits reading or writing CSV rows that are valid UTF-8.
 * If string records are used to read CSV data that is not valid UTF-8, then
 * the CSV reader will return an invalid UTF-8 error. If you do need to read
 * possibly invalid UTF-8 data, then you should prefer using a
 * [`ByteRecord`](struct.ByteRecord.html),
 * since it makes no assumptions about UTF-8.
 *
 * If you are using the Serde (de)serialization APIs, then you probably never
 * need to interact with a `ByteRecord` or a `StringRecord`. However, there
 * are some circumstances in which you might need to use a raw record type
 * while still using Serde. For example, if you need to deserialize possibly
 * invalid UTF-8 fields, then you'll need to first read your record into a
 * `ByteRecord`, and then use `ByteRecord.deserialize` to run Serde. Another
 * reason for using the raw record deserialization APIs is if you're using
 * Serde to read into borrowed data such as a `String` or a `[UByte]`.
 *
 * Two `StringRecord`s are compared on the basis of their field data. Any
 * position information associated with the records is ignored.
 */
public open class StringRecord(
    public var value: ByteRecord,
) {
    public var field0: ByteRecord
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): StringRecord = StringRecord(value)

    public open fun eq(other: StringRecord): Boolean = this.value.iterEq(other.value)

    public open fun fmt(f: StringBuilder): RustResult<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val fields: Vec<String, Global> = Vec.from(this.iter().toList())
        return run { f.append("StringRecord($fields)"); RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
    }

    /**
     * Deserialize this record.
     *
     * The `D` type parameter refers to the type that this record should be
     * deserialized into. The `de` scope refers to the scope of the
     * `StringRecord`. The `de` scope permits deserializing into structs
     * that borrow field data from this record.
     *
     * An optional `headers` parameter permits deserializing into a struct
     * based on its field names (corresponding to header values) rather than
     * the order in which the fields are defined.
     *
     * # Example: without headers
     *
     * This shows how to deserialize a single row into a struct based on the
     * order in which fields occur. This example also shows how to borrow
     * fields from the `StringRecord`, which results in zero allocation
     * deserialization.
     *
     * ```kotlin
     * import csv.StringRecord
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * open class Row(
     *     public var city: String,
     *     public var country: String,
     *     public var population: ULong,
     * )
     * fun example(): Result<Unit, Error> {
     *     val record = StringRecord.from(Vec.from(listOf("Boston", "United States", "4628910")))
     *     val row: Row = when (val tryResult = record.deserialize(null)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *     check(row.city == "Boston")
     *     check(row.country == "United States")
     *     check(row.population == 4628910uL)
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: with headers
     *
     * This example is like the previous one, but shows how to deserialize
     * into a struct based on the struct's field names. For this to work,
     * you must provide a header row.
     *
     * This example also shows that you can deserialize into owned data
     * types (e.g., `String`) instead of borrowed data types (e.g., `String`).
     *
     * ```kotlin
     * import csv.StringRecord
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * open class Row(
     *     public var city: RustAllocString,
     *     public var country: RustAllocString,
     *     public var population: ULong,
     * )
     * fun example(): Result<Unit, Error> {
     *     // Notice that the fields are not in the same order
     *     // as the fields in the struct!
     *     val header = StringRecord.from(Vec.from(listOf("country", "city", "population")))
     *     val record = StringRecord.from(Vec.from(listOf("United States", "Boston", "4628910")))
     *     val row: Row = when (val tryResult = record.deserialize(header)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
     *     check(row.city == "Boston")
     *     check(row.country == "United States")
     *     check(row.population == 4628910uL)
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun <D : Deserialize> deserialize(headers: StringRecord?, deserializeDFn: (DeRecordWrap) -> Any?): Result<D> = deserializeStringRecord(this, headers, deserializeDFn)

    /**
     * Returns an iterator over all fields in this record.
     *
     * # Example
     *
     * This example shows how to iterate over each field in a `StringRecord`.
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * for (field in record.iter()) {
     *     check(field == "a" || field == "b" || field == "c")
     * }
     * ```
     */
    public open fun iter(): StringRecordIter = this.intoIter()

    /**
     * Return the field at index `i`.
     *
     * If no field at index `i` exists, then this returns `None`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * check(record.get(1) == "b")
     * check(record.get(3) == null)
     * ```
     */
    public open fun get(i: Int): String? =
        this.value.get(i)?.let({ bytes ->
            check(fromUtf8(bytes).isOk())
            // This is safe because we guarantee that all string records
            // have a valid UTF-8 buffer. It's also safe because we
            // individually check each field for valid UTF-8.
            fromUtf8Unchecked(bytes)
        })

    /**
     * Returns true if and only if this record is empty.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * check(StringRecord.new().isEmpty())
     * ```
     */
    public open fun isEmpty(): Boolean = this.len() == 0

    /**
     * Returns the number of fields in this record.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * check(record.len() == 3)
     * ```
     */
    public open fun len(): Int = this.value.len()

    /**
     * Truncate this record to `n` fields.
     *
     * If `n` is greater than the number of fields in this record, then this
     * has no effect.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * var record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * check(record.len() == 3)
     * record.truncate(1)
     * check(record.len() == 1)
     * check(record == Vec.from(listOf("a")))
     * ```
     */
    public open fun truncate(n: Int) {
        this.value.truncate(n)
    }

    /**
     * Clear this record so that it has zero fields.
     *
     * Note that it is not necessary to clear the record to reuse it with
     * the CSV reader.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * var record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * check(record.len() == 3)
     * record.clear()
     * check(record.len() == 0)
     * ```
     */
    public open fun clear() {
        this.value.clear()
    }

    /**
     * Trim the fields of this record so that leading and trailing whitespace
     * is removed.
     *
     * This method uses the Unicode definition of whitespace.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * var record = StringRecord.from(Vec.from(listOf("  ", "　\tfoo ", "bar  ", "b a z")))
     * record.trim()
     * check(record == Vec.from(listOf("", "foo", "bar", "b a z")))
     * ```
     */
    public open fun trim() {
        var selfMut = this
        val length = selfMut.len()
        if (length == 0) {
            return
        }
        // Note: We could likely do this in place, but for now, we allocate.
        val trimmed = StringRecord.withCapacity(selfMut.asSlice().length, selfMut.len())
        trimmed.setPosition(selfMut.position())
        for (field in selfMut.intoIter()) {
            trimmed.pushField(field.trim())
        }
        selfMut = trimmed
    }

    /**
     * Add a new field to this record.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * var record = StringRecord.new()
     * record.pushField("foo")
     * check(record[0] == "foo")
     * ```
     */
    public open fun pushField(field: String) {
        this.value.pushField(field.encodeToByteArray().map { it.toUByte() })
    }

    /**
     * Return the position of this record, if available.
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
     *     var record = StringRecord.new()
     *     var rdr = ReaderBuilder.new().hasHeaders(false).fromReader(("a,b,c\nx,y,z").encodeToByteArray().map { it.toUByte() })
     *     check(when (val tryResult = rdr.readRecord(record)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
     *     run {
     *         val pos = (record.position() ?: error("a record position"))
     *         check(pos.byte() == 0)
     *         check(pos.line() == 1)
     *         check(pos.record() == 0)
     *     }
     *     check(when (val tryResult = rdr.readRecord(record)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
     *     run {
     *         val pos1 = (record.position() ?: error("a record position"))
     *         check(pos1.byte() == 6)
     *         check(pos1.line() == 2)
     *         check(pos1.record() == 1)
     *     }
     *     // Finish the CSV reader for good measure.
     *     check(!when (val tryResult = rdr.readRecord(record)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
     *     return Result.Ok<Unit, Error>(Unit)
     * }
     * return Result.Ok(Unit)
     * ```
     */
    public open fun position(): Position? = this.value.position()

    /**
     * Set the position of this record.
     *
     * # Example
     *
     * ```kotlin
     * import csv.Position
     * import csv.StringRecord
     *
     * var record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * var pos = Position.new()
     * pos.setByte(100)
     * pos.setLine(4)
     * pos.setRecord(2)
     * record.setPosition(pos.clone())
     * check(record.position() == pos)
     * ```
     */
    public open fun setPosition(pos: Position?) {
        this.value.setPosition(pos)
    }

    /**
     * Return the start and end position of a field in this record.
     *
     * If no such field exists at the given index, then return `None`.
     *
     * The range returned can be used with the slice returned by `asSlice`.
     * Namely, the range returned is guaranteed to start and end at valid
     * UTF-8 sequence boundaries.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val record = StringRecord.from(Vec.from(listOf("foo", "quux", "z")))
     * val range = record.range(1).expect("a record range")
     * check(record.asSlice()[range] == "quux")
     * ```
     */
    public open fun range(i: Int): Range<Int>? = this.value.range(i)

    /**
     * Return the entire row as a single string slice. The slice returned
     * stores all fields contiguously. The boundaries of each field can be
     * determined via the `range` method.
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val record = StringRecord.from(Vec.from(listOf("foo", "quux", "z")))
     * check(record.asSlice() == "fooquuxz")
     * ```
     */
    public open fun asSlice(): String {
        check(fromUtf8(this.value.asSlice()).isOk())
        // This is safe because we guarantee that each field is valid UTF-8.
        // If each field is valid UTF-8, then the entire buffer (up to the end
        // of the last field) must also be valid UTF-8.
        return fromUtf8Unchecked(this.value.asSlice())
    }

    /**
     * Return a reference to this record's raw
     * [`ByteRecord`](struct.ByteRecord.html).
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val strRecord = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * val byteRecord = strRecord.asByteRecord()
     * check(byteRecord[2] == "c".encodeToByteArray())
     * ```
     */
    public open fun asByteRecord(): ByteRecord = this.value

    /**
     * Convert this `StringRecord` into a
     * [`ByteRecord`](struct.ByteRecord.html).
     *
     * # Example
     *
     * ```kotlin
     * import csv.StringRecord
     *
     * val strRecord = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * val byteRecord = strRecord.intoByteRecord()
     * check(byteRecord[2] == "c".encodeToByteArray())
     * ```
     *
     * Note that this can also be achieved using the `From` impl:
     *
     * ```kotlin
     * import csv.ByteRecord
     * import csv.StringRecord
     *
     * // Using ByteRecord.from...
     * val strRecord = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * check(ByteRecord.from(strRecord).len() == 3)
     * // Using StringRecord.into...
     * val strRecord1 = StringRecord.from(Vec.from(listOf("a", "b", "c")))
     * val byteRecord: ByteRecord = strRecord1.into()
     * check(byteRecord.len() == 3)
     * ```
     */
    public open fun intoByteRecord(): ByteRecord = this.value

    /**
     * Clone this record, but only copy `fields` up to the end of bounds. This
     * is useful when one wants to copy a record, but not necessarily any
     * excess capacity in that record.
     */
    public open fun cloneTruncated(): StringRecord = StringRecord(this.value.cloneTruncated())

    /**
     * A safe function for reading CSV data into a `StringRecord`.
     *
     * This relies on the internal representation of `StringRecord`.
     */
    public open fun <R : Read<R>> read(rdr: Reader<R>): Result<Boolean> {
        // SAFETY: This code is critical to upholding the safety of other code
        // blocks in this module. Namely, after calling `readByteRecord`,
        // it is possible for `record` to contain invalid UTF-8. We check for
        // this in the `validate` method, and if it does have invalid UTF-8, we
        // clear the record. (It is bad for `record` to contain invalid UTF-8
        // because other accessor methods, like `get`, assume that every field
        // is valid UTF-8.)
        val pos = rdr.position()
        val readRes = rdr.readByteRecord(this.value)
        val utf8Res =
            run {
                val matchVal = this.value.validate()
                when (matchVal) { is RustResult.Ok -> {
                    RustResult.Ok<Boolean, Error>(Unit)
                }; is RustResult.Err -> {
                    val err = matchVal.errValue()
                    // If this record isn't valid UTF-8, then completely wipe it.
                    this.value.clear()
                    RustResult.Err<Boolean, Error>(err)
                } }
            }
        return run {
            val matchVal1 = Pair(readRes, utf8Res)
            when {
                matchVal1.first is RustResult.Err -> {
                    val err1 = matchVal1.first.errValue()
                    RustResult.Err<Boolean, Error>(err1)
                }
                matchVal1.first is RustResult.Ok && matchVal1.second is RustResult.Err -> {
                    val err2 = (matchVal1.second as RustResult.Err<*, *>).errValue()
                    RustResult.Err<Boolean, Error>(Error.new(ErrorKind.Utf8(pos = pos, err = err2)))
                }
                else -> {
                    val eof = matchVal1.first.okValue()
                    RustResult.Ok<Boolean, Error>(eof)
                }
            }
        }
    }

    public open fun index(i: Int): String = this.get(i)!!

    public open fun intoIter(): StringRecordIter = StringRecordIter(this.value.iter())

    public companion object {
        public fun default(): StringRecord = StringRecord.new()

        /**
         * Create a new empty `StringRecord`.
         *
         * Note that you may find the `StringRecord.from` constructor more
         * convenient, which is provided by an impl on the `From` trait.
         *
         * # Example: create an empty record
         *
         * ```kotlin
         * import csv.StringRecord
         *
         * val record = StringRecord.new()
         * check(record.len() == 0)
         * ```
         *
         * # Example: initialize a record from a `Vec`
         *
         * ```kotlin
         * import csv.StringRecord
         *
         * val record = StringRecord.from(Vec.from(listOf("a", "b", "c")))
         * check(record.len() == 3)
         * ```
         */
        public fun new(): StringRecord = StringRecord(ByteRecord.new())

        /**
         * Create a new empty `StringRecord` with the given capacity.
         *
         * `buffer` refers to the capacity of the buffer used to store the
         * actual row contents. `fields` refers to the number of fields one
         * might expect to store.
         */
        public fun withCapacity(buffer: Int, fields: Int): StringRecord = StringRecord(ByteRecord.withCapacity(buffer, fields))

        /**
         * Create a new `StringRecord` from a `ByteRecord`.
         *
         * Note that this does UTF-8 validation. If the given `ByteRecord` does
         * not contain valid UTF-8, then this returns an error. The error includes
         * the UTF-8 error and the original `ByteRecord`.
         *
         * # Example: valid UTF-8
         *
         * ```kotlin
         * import csv.ByteRecord
         * import csv.StringRecord
         * import io.github.kotlinmania.rustlang.core.error.Error
         * import io.github.kotlinmania.rustlang.core.result.Result
         *
         * fun example(): Result<Unit, Error> {
         *     val byteRecord = ByteRecord.from(Vec.from(listOf("a", "b", "c")))
         *     val strRecord = when (val tryResult = StringRecord.fromByteRecord(byteRecord)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
         *     check(strRecord.len() == 3)
         *     return Result.Ok<Unit, Error>(Unit)
         * }
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: invalid UTF-8
         *
         * ```kotlin
         * import csv.ByteRecord
         * import csv.StringRecord
         *
         * val byteRecord = ByteRecord.from(Vec.from(listOf("quux".encodeToByteArray(), "fooÿbar".encodeToByteArray(), "c".encodeToByteArray())))
         * val err = StringRecord.fromByteRecord(byteRecord).unwrapErr()
         * check(err.utf8Error().field() == 1)
         * check(err.utf8Error().validUpTo() == 3)
         * ```
         */
        public fun fromByteRecord(record: ByteRecord): RustResult<StringRecord, FromUtf8Error> =
            run {
                val matchVal = record.validate()
                when (matchVal) { is RustResult.Ok -> {
                    RustResult.Ok<StringRecord, FromUtf8Error>(StringRecord(record))
                }; is RustResult.Err -> {
                    val err = matchVal.errValue()
                    RustResult.Err<StringRecord, FromUtf8Error>(FromUtf8Error.new(record, err))
                } }
            }

        /**
         * Lossily create a new `StringRecord` from a `ByteRecord`.
         *
         * This is like `StringRecord.fromByteRecord`, except all invalid UTF-8
         * sequences are replaced with the `U + FFFD REPLACEMENT CHARACTER`, which
         * looks like this: �.
         *
         * # Example: valid UTF-8
         *
         * ```kotlin
         * import csv.ByteRecord
         * import csv.StringRecord
         *
         * val byteRecord = ByteRecord.from(Vec.from(listOf("a", "b", "c")))
         * val strRecord = StringRecord.fromByteRecordLossy(byteRecord)
         * check(strRecord.len() == 3)
         * ```
         *
         * # Example: invalid UTF-8
         *
         * ```kotlin
         * import csv.ByteRecord
         * import csv.StringRecord
         *
         * val byteRecord = ByteRecord.from(Vec.from(listOf("quux".encodeToByteArray(), "fooÿbar".encodeToByteArray(), "c".encodeToByteArray())))
         * val strRecord = StringRecord.fromByteRecordLossy(byteRecord)
         * check(strRecord[0] == "quux")
         * check(strRecord[1] == "foo�bar")
         * check(strRecord[2] == "c")
         * ```
         */
        public fun fromByteRecordLossy(record: ByteRecord): StringRecord {
            // If the record is valid UTF-8, then take the easy path.
            when (val matchVal = record.validate()) {
                is RustResult.Ok -> {
                    return StringRecord(record)
                }
                else -> {}
            }
            // Note: We can be faster here. Not sure if it's worth it.
            val strRecord = StringRecord.withCapacity(record.asSlice().size, record.len())
            for (field in record.intoIter()) {
                strRecord.pushField(RustAllocString.fromUtf8Lossy(field))
            }
            return strRecord
        }
    }
}

public fun StringRecord.eq(other: Vec<List<UByte>, Global>): Boolean = this.value.iterEq(other)

public fun StringRecord.eqVecT(other: Vec<List<UByte>, Global>): Boolean = this.value.iterEq(other)

public fun StringRecord.eq(other: List<List<UByte>>): Boolean = this.value.iterEq(other)

public fun StringRecord.eqTSlice(other: List<List<UByte>>): Boolean = this.value.iterEq(other)

public fun fromStringRecord(xs: Vec<String, Global>): StringRecord = StringRecord.fromIter(xs)

public fun fromStringRecord(xs: List<String>): StringRecord = StringRecord.fromIter(xs)

public fun <I : Iterable<String>> fromIteratorFromIterStringRecord(iter: I): StringRecord {
    val record = StringRecord.new()
    record.extend(iter)
    return record
}

public fun <I : Iterable<String>> StringRecord.extend(iter: I) {
    for (x in iter) {
        this.pushField(x)
    }
}

/**
 * An iterator over the fields in a string record.
 *
 * The `r` scope variable refers to the scope of the `StringRecord`
 * that is being iterated over.
 */
public open class StringRecordIter(
    public var value: ByteRecordIter,
) : Iterable<String> {
    public var field0: ByteRecordIter
        get() = value
        set(v) {
            value = v
        }

    override fun iterator(): Iterator<String> = object : AbstractIterator<String>() {
        override fun computeNext() {
            when (val v = this@StringRecordIter.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): StringRecordIter = StringRecordIter(value)

    public open fun next(): String? =
        this.value.next()?.let({ bytes ->
            check(fromUtf8(bytes).isOk())
            // See StringRecord.get for safety argument.
            fromUtf8Unchecked(bytes)
        })

    public open fun sizeHint(): Pair<Int, Int?> = this.value.sizeHint()

    public open fun count(): Int = this.value.len()

    public open fun nextBack(): String? =
        this.value.nextBack()?.let({ bytes ->
            check(fromUtf8(bytes).isOk())
            // See StringRecord.get for safety argument.
            fromUtf8Unchecked(bytes)
        })

    public companion object
}
