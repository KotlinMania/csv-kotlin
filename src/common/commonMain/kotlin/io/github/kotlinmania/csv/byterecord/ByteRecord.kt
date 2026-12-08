// port-lint: source byte_record.rs
package io.github.kotlinmania.csv.byterecord

import io.github.kotlinmania.csv.debug.Bytes
import io.github.kotlinmania.csv.deserializer.deserializeByteRecord
import io.github.kotlinmania.csv.error.Result
import io.github.kotlinmania.csv.error.Utf8Error
import io.github.kotlinmania.csv.error.newUtf8Error
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.rustlang.core.char.methods.isAscii
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiWhitespace
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.cmp.max
import io.github.kotlinmania.rustlang.core.fmt.DebugList
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.ops.range.Range
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * A single CSV record stored as raw bytes.
 *
 * A byte record permits reading or writing CSV rows that are not UTF-8.
 * In general, you should prefer using a
 * [`StringRecord`](struct.StringRecord.html)
 * since it is more ergonomic, but a `ByteRecord` is provided in case you need
 * it.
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
 * Two `ByteRecord`s are compared on the basis of their field data. Any
 * position information associated with the records is ignored.
 */
public open class ByteRecord(
    public var value: ByteRecordInner,
) {
    public var field0: ByteRecordInner
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): ByteRecord = ByteRecord(value)

    public open fun eq(other: ByteRecord): Boolean {
        if (this.len() != other.len()) {
            return false
        }
        return (this.iter().zip(other.iter())).all({ e -> e.value == e.field1 })
    }

    public open fun fmt(f: StringBuilder) {
        f.append("ByteRecord(")
        DebugList(f).entries(this.iter().map({ Bytes(it) })).finish()
        f.append(")")
    }

    /**
     * Deserialize this record.
     *
     * The `D` type parameter refers to the type that this record should be
     * deserialized into. The `de` scope refers to the scope of the
     * `ByteRecord`. The `de` scope permits deserializing into structs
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
     * fields from the `ByteRecord`, which results in zero allocation
     * deserialization.
     *
     * ```kotlin
     * import csv.ByteRecord
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import serde.Deserialize
     *
     * open class Row(
     *     public var city: String,
     *     public var country: String,
     *     public var population: ULong,
     * )
     * fun example(): Result<Unit> {
     *     val record = ByteRecord.from(mutableListOf("Boston", "United States", "4628910"))
     *     val row: Row = record.deserialize(null).getOrElse { return Result.failure(it) }
     *     check(row.city == "Boston")
     *     check(row.country == "United States")
     *     check(row.population == 4628910uL)
     *     return Result.success(Unit)
     * }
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
     * import csv.ByteRecord
     * import io.github.kotlinmania.rustlang.core.error.Error
     * import serde.Deserialize
     *
     * open class Row(
     *     public var city: String,
     *     public var country: String,
     *     public var population: ULong,
     * )
     * fun example(): Result<Unit> {
     *     // Notice that the fields are not in the same order
     *     // as the fields in the struct!
     *     val header = ByteRecord.from(mutableListOf("country", "city", "population"))
     *     val record = ByteRecord.from(mutableListOf("United States", "Boston", "4628910"))
     *     val row: Row = record.deserialize(header).getOrElse { return Result.failure(it) }
     *     check(row.city == "Boston")
     *     check(row.country == "United States")
     *     check(row.population == 4628910uL)
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun <D : Deserialize> deserialize(headers: ByteRecord?): Result<D> = deserializeByteRecord(this, headers)

    /**
     * Returns an iterator over all fields in this record.
     *
     * # Example
     *
     * This example shows how to iterate over each field in a `ByteRecord`.
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * val record = ByteRecord.from(mutableListOf("a", "b", "c"))
     * for (field in record.iter()) {
     *     check(field == "a".encodeToByteArray() || field == "b".encodeToByteArray() || field == "c".encodeToByteArray())
     * }
     * ```
     */
    public open fun iter(): ByteRecordIter = this.intoIter()

    /**
     * Return the field at index `i`.
     *
     * If no field at index `i` exists, then this returns `None`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * val record = ByteRecord.from(mutableListOf("a", "b", "c"))
     * check(record.get(1) == "b".encodeToByteArray())
     * check(record.get(3) == null)
     * ```
     */
    public open fun get(i: Int): List<UByte>? = this.value.bounds.get(i)?.let({ range -> this.value.fields[range] })

    /**
     * Returns true if and only if this record is empty.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * check(ByteRecord.new().isEmpty())
     * ```
     */
    public open fun isEmpty(): Boolean = this.len() == 0

    /**
     * Returns the number of fields in this record.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * val record = ByteRecord.from(mutableListOf("a", "b", "c"))
     * check(record.len() == 3)
     * ```
     */
    public open fun len(): Int = this.value.bounds.len()

    /**
     * Truncate this record to `n` fields.
     *
     * If `n` is greater than the number of fields in this record, then this
     * has no effect.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * var record = ByteRecord.from(mutableListOf("a", "b", "c"))
     * check(record.len() == 3)
     * record.truncate(1)
     * check(record.len() == 1)
     * check(record == mutableListOf("a"))
     * ```
     */
    public open fun truncate(n: Int) {
        if (n <= this.len()) {
            this.value.bounds.len = n
        }
    }

    /**
     * Clear this record so that it has zero fields.
     *
     * This is equivalent to calling `truncate(0)`.
     *
     * Note that it is not necessary to clear the record to reuse it with
     * the CSV reader.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * var record = ByteRecord.from(mutableListOf("a", "b", "c"))
     * check(record.len() == 3)
     * record.clear()
     * check(record.len() == 0)
     * ```
     */
    public open fun clear() {
        this.truncate(0)
    }

    /**
     * Trim the fields of this record so that leading and trailing whitespace
     * is removed.
     *
     * This method uses the ASCII definition of whitespace. That is, only
     * bytes in the class `[\t\n\v\f\r ]` are trimmed.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * var record = ByteRecord.from(mutableListOf("  ", "\tfoo", "bar  ", "b a z"))
     * record.trim()
     * check(record == mutableListOf("", "foo", "bar", "b a z"))
     * ```
     */
    public open fun trim() {
        var selfMut = this
        val length = selfMut.len()
        if (length == 0) {
            return
        }
        // Note: We could likely do this in place, but for now, we allocate.
        val trimmed = ByteRecord.withCapacity(selfMut.asSlice().size, selfMut.len())
        trimmed.setPosition(selfMut.position())
        for (field in selfMut.iter()) {
            trimmed.pushField(trimAscii(field))
        }
        selfMut = trimmed
    }

    /**
     * Add a new field to this record.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * var record = ByteRecord.new()
     * record.pushField("foo".encodeToByteArray())
     * check(record[0] == "foo".encodeToByteArray())
     * ```
     */
    public open fun pushField(field: List<UByte>) {
        val (s, e) = Pair(this.value.bounds.end(), this.value.bounds.end() + field.size)
        while (e > this.value.fields.size) {
            this.expandFields()
        }
        run { val dstTmp0 = this.value.fields; val srcTmp0 = field; for (idxTmp0 in srcTmp0.indices) dstTmp0[(s) + idxTmp0] = srcTmp0[idxTmp0] }
        this.value.bounds.add(e)
    }

    /**
     * Return the position of this record, if available.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     * import csv.ReaderBuilder
     * import io.github.kotlinmania.rustlang.core.error.Error
     *
     * fun example(): Result<Unit> {
     *     var record = ByteRecord.new()
     *     var rdr = ReaderBuilder.new().hasHeaders(false).fromReader(("a,b,c\nx,y,z").encodeToByteArray().map { it.toUByte() })
     *     check(rdr.readByteRecord(record).getOrElse { return Result.failure(it) })
     *     run {
     *         val pos = (record.position() ?: error("a record position"))
     *         check(pos.byte() == 0)
     *         check(pos.line() == 1)
     *         check(pos.record() == 0)
     *     }
     *     check(rdr.readByteRecord(record).getOrElse { return Result.failure(it) })
     *     run {
     *         val pos1 = (record.position() ?: error("a record position"))
     *         check(pos1.byte() == 6)
     *         check(pos1.line() == 2)
     *         check(pos1.record() == 1)
     *     }
     *     // Finish the CSV reader for good measure.
     *     check(!rdr.readByteRecord(record).getOrElse { return Result.failure(it) })
     *     return Result.success(Unit)
     * }
     * ```
     */
    public open fun position(): Position? = this.value.pos

    /**
     * Set the position of this record.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     * import csv.Position
     *
     * var record = ByteRecord.from(mutableListOf("a", "b", "c"))
     * var pos = Position.new()
     * pos.setByte(100)
     * pos.setLine(4)
     * pos.setRecord(2)
     * record.setPosition(pos.clone())
     * check(record.position() == pos)
     * ```
     */
    public open fun setPosition(pos: Position?) {
        this.value.pos = pos
    }

    /**
     * Return the start and end position of a field in this record.
     *
     * If no such field exists at the given index, then return `None`.
     *
     * The range returned can be used with the slice returned by `asSlice`.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * val record = ByteRecord.from(mutableListOf("foo", "quux", "z"))
     * val range = record.range(1).expect("a record range")
     * check(record.asSlice()[range] == "quux".encodeToByteArray())
     * ```
     */
    public open fun range(i: Int): IntRange? = this.value.bounds.get(i)

    /**
     * Return the entire row as a single byte slice. The slice returned stores
     * all fields contiguously. The boundaries of each field can be determined
     * via the `range` method.
     *
     * # Example
     *
     * ```kotlin
     * import csv.ByteRecord
     *
     * val record = ByteRecord.from(mutableListOf("foo", "quux", "z"))
     * check(record.asSlice() == "fooquuxz".encodeToByteArray())
     * ```
     */
    public open fun asSlice(): List<UByte> = ((this.value.fields).subList(0, this.value.bounds.end()))

    /**
     * Clone this record, but only copy `fields` up to the end of bounds. This
     * is useful when one wants to copy a record, but not necessarily any
     * excess capacity in that record.
     */
    public open fun cloneTruncated(): ByteRecord {
        val br = ByteRecord.new()
        br.value.pos = this.value.pos
        br.value.bounds = this.value.bounds.clone()
        br.value.fields = ((this.value.fields).subList(0, this.value.bounds.end())).toMutableList()
        return br
    }

    /**
     * Retrieve the underlying parts of a byte record.
     */
    public open fun asParts(): Pair<MutableList<UByte>, MutableList<Int>> {
        val inner = this.value
        return Pair(inner.fields, inner.bounds.ends)
    }

    /**
     * Set the number of fields in the given record record.
     */
    public open fun setLen(len: Int) {
        this.value.bounds.len = len
    }

    /**
     * Expand the capacity for storing fields.
     */
    public open fun expandFields() {
        val newLen = this.value.fields.size.checkedMul(2)!!
        this.value.fields.resize(max(4, newLen), 0)
    }

    /**
     * Expand the capacity for storing field ending positions.
     */
    public open fun expandEnds() {
        this.value.bounds.expand()
    }

    /**
     * Validate the given record as UTF-8.
     *
     * If it's not UTF-8, return an error.
     */
    public open fun validate(): RustResult<Unit, Utf8Error> {
        // If the entire buffer is ASCII, then we have nothing to fear.
        if (((this.value.fields).subList(0, this.value.bounds.end())).isAscii()) {
            return RustResult.Ok<Unit, Utf8Error>(Unit)
        }
        // Otherwise, we must check each field individually to ensure that
        // it's valid UTF-8.
        for ((i, field) in this.iter().mapIndexed { index, item -> Pair(index, item) }) {
            when (val matchVal = String.fromUtf8(field)) {
                is RustResult.Err<*, *> -> {
                    val err = matchVal.errValue()
                    return RustResult.Err<Unit, Utf8Error>(newUtf8Error(i, err.validUpTo()))
                }
                else -> {}
            }
        }
        return RustResult.Ok<Unit, Utf8Error>(Unit)
    }

    /**
     * Compare the given byte record with the iterator of fields for equality.
     */
    public open fun <I> iterEq(other: I): Boolean where I : Iterable<List<UByte>> {
        val itRecord = this.iter()
        val itOther = other.iterator()
        while (true) {
            run {
                val matchVal = Pair(itRecord.next(), itOther.next())
                when {
                    matchVal.first == null && matchVal.second == null -> { return true }
                    matchVal.first == null && matchVal.second != null -> { return false }
                    matchVal.first != null && matchVal.second == null -> { return false }
                    else -> {
                        val x = matchVal.first
                        val y = matchVal.second
                        if (x != y.asRef()) {
                            return false
                        }
                    }
                }
            }
        }
    }

    public open fun index(i: Int): List<UByte> = this.get(i)!!

    public open fun intoIter(): ByteRecordIter = ByteRecordIter(r = this, lastStart = this.asSlice().size, lastEnd = 0, iForward = 0, iReverse = this.len())

    public companion object {
        public fun default(): ByteRecord = ByteRecord.new()

        /**
         * Create a new empty `ByteRecord`.
         *
         * Note that you may find the `ByteRecord.from` constructor more
         * convenient, which is provided by an impl on the `From` trait.
         *
         * # Example: create an empty record
         *
         * ```kotlin
         * import csv.ByteRecord
         *
         * val record = ByteRecord.new()
         * check(record.len() == 0)
         * ```
         *
         * # Example: initialize a record from a `List`
         *
         * ```kotlin
         * import csv.ByteRecord
         *
         * val record = ByteRecord.from(mutableListOf("a", "b", "c"))
         * check(record.len() == 3)
         * ```
         */
        public fun new(): ByteRecord = ByteRecord.withCapacity(0, 0)

        /**
         * Create a new empty `ByteRecord` with the given capacity settings.
         *
         * `buffer` refers to the capacity of the buffer used to store the
         * actual row contents. `fields` refers to the number of fields one
         * might expect to store.
         */
        public fun withCapacity(buffer: Int, fields: Int): ByteRecord = ByteRecord(ByteRecordInner(pos = null, fields = MutableList(buffer) { 0u.toUByte() }, bounds = Bounds.withCapacity(fields)))

        public fun from(record: StringRecord): ByteRecord = record.intoByteRecord()
    }
}

public fun ByteRecord.eq(other: List<List<UByte>>): Boolean = this.iterEq(other)

public fun ByteRecord.eqVecT(other: List<List<UByte>>): Boolean = this.iterEq(other)

public fun ByteRecord.eqTSlice(other: List<List<UByte>>): Boolean = this.iterEq(other)

/**
 * The inner portion of a byte record.
 *
 * We use this memory layout so that moving a `ByteRecord` only requires
 * moving a single pointer. The optimization is dubious at best, but does
 * seem to result in slightly better numbers in microbenchmarks. Methinks this
 * may heavily depend on the underlying allocator.
 */
public open class ByteRecordInner(
    /**
     * The position of this byte record.
     */
    public var pos: Position?,
    /**
     * All fields in this record, stored contiguously.
     */
    public var fields: List<UByte>,
    /**
     * The number of and location of each field in this record.
     */
    public var bounds: Bounds,
) {
    public open fun clone(): ByteRecordInner = ByteRecordInner(pos, fields, bounds)

    public companion object
}

/**
 * A position in CSV data.
 *
 * A position is used to report errors in CSV data. All positions include the
 * byte offset, line number and record index at which the error occurred.
 *
 * Byte offsets and record indices start at `0`. Line numbers start at `1`.
 *
 * A CSV reader will automatically assign the position of each record.
 */
public open class Position(
    public var byte: ULong,
    public var line: ULong,
    public var record: ULong,
) {
    public open fun clone(): Position = Position(byte, line, record)

    /**
     * The byte offset, starting at `0`, of this position.
     */
    public open fun byte(): ULong = this.byte

    /**
     * The line number, starting at `1`, of this position.
     */
    public open fun line(): ULong = this.line

    /**
     * The record index, starting with the first record at `0`.
     */
    public open fun record(): ULong = this.record

    /**
     * Set the byte offset of this position.
     */
    public open fun setByte(byte: ULong): Position {
        this.byte = byte
        return this
    }

    /**
     * Set the line number of this position.
     *
     * If the line number is less than `1`, then this method panics.
     */
    public open fun setLine(line: ULong): Position {
        check(line > 0uL)
        this.line = line
        return this
    }

    /**
     * Set the record index of this position.
     */
    public open fun setRecord(record: ULong): Position {
        this.record = record
        return this
    }

    public companion object {
        /**
         * Returns a new position initialized to the start value.
         */
        public fun new(): Position = Position(byte = 0uL, line = 1uL, record = 0uL)
    }
}

/**
 * The bounds of fields in a single record.
 */
public open class Bounds(
    /**
     * The ending index of each field.
     */
    public var ends: List<Int>,
    /**
     * The number of fields in this record.
     *
     * Technically, we could drop this field and maintain an invariant that
     * `ends.len()` is always the number of fields, but doing that efficiently
     * requires attention to safety. We play it safe at essentially no cost.
     */
    public var len: Int,
) {
    public open fun clone(): Bounds = Bounds(ends, len)

    /**
     * Returns the bounds of field `i`.
     */
    public open fun get(i: Int): IntRange? {
        if (i >= this.len) {
            return null
        }
        val end1 =
            when (val matchVal = this.ends.getOrNull(i)) {
                null -> { return null }
                else -> {
                    val end = matchVal
                    end
                }
            }
        val start1 =
            when (val matchVal1 = i.checkedSub(1)?.let({ i1 -> this.ends.getOrNull(i1) })) {
                null -> 0
                else -> {
                    val start = matchVal1
                    start
                }
            }
        return Range(start = start1, end = end1)
    }

    /**
     * Returns a slice of ending positions of all fields.
     */
    public open fun ends(): List<Int> = ((this.ends).subList(0, this.len))

    /**
     * Return the last position of the last field.
     *
     * If there are no fields, this returns `0`.
     */
    public open fun end(): Int = (this.ends().last() ?: 0)

    /**
     * Returns the number of fields in these bounds.
     */
    public open fun len(): Int = this.len

    /**
     * Expand the capacity for storing field ending positions.
     */
    public open fun expand() {
        val newLen = this.ends.size.checkedMul(2)!!
        this.ends.resize(max(4, newLen), 0)
    }

    /**
     * Add a new field with the given ending position.
     */
    public open fun add(pos: Int) {
        if (this.len >= this.ends.size) {
            this.expand()
        }
        this.ends[this.len] = pos
        this.len += 1
    }

    public companion object {
        public fun default(): Bounds = Bounds.withCapacity(0)

        /**
         * Create a new set of bounds with the given capacity for storing the
         * ends of fields.
         */
        public fun withCapacity(capacity: Int): Bounds = Bounds(ends = MutableList(capacity) { 0 }, len = 0)
    }
}

public fun fromByteRecord(xs: List<List<UByte>>): ByteRecord = ByteRecord.fromIter(xs)

public fun <I : Iterable<List<UByte>>> fromIteratorFromIterByteRecord(iter: I): ByteRecord {
    val record = ByteRecord.new()
    record.extend(iter)
    return record
}

public fun <I : Iterable<List<UByte>>> ByteRecord.extend(iter: I) {
    for (x in iter) {
        this.pushField(x.asRef())
    }
}

/**
 * A double-ended iterator over the fields in a byte record.
 *
 * The `r` scope variable refers to the scope of the `ByteRecord` that
 * is being iterated over.
 */
public open class ByteRecordIter(
    /**
     * The record we are iterating over.
     */
    public var r: ByteRecord,
    /**
     * The starting index of the previous field. (For reverse iteration.)
     */
    public var lastStart: Int,
    /**
     * The ending index of the previous field. (For forward iteration.)
     */
    public var lastEnd: Int,
    /**
     * The index of forward iteration.
     */
    public var iForward: Int,
    /**
     * The index of reverse iteration.
     */
    public var iReverse: Int,
) : Iterable<List<UByte>> {
    override fun iterator(): Iterator<List<UByte>> = object : AbstractIterator<List<UByte>>() {
        override fun computeNext() {
            when (val v = this@ByteRecordIter.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): ByteRecordIter = ByteRecordIter(r, lastStart, lastEnd, iForward, iReverse)

    public open fun next(): List<UByte>? =
        if (this.iForward == this.iReverse) {
            null
        } else {
            val start = this.lastEnd
            val end = this.r.value.bounds.ends()[this.iForward]
            this.iForward += 1
            this.lastEnd = end
            ((this.r.value.fields).subList(start, end))
        }

    public open fun sizeHint(): Pair<Int, Int?> {
        val x = this.iReverse - this.iForward
        return Pair(x, x)
    }

    public open fun count(): Int = this.len()

    public open fun nextBack(): List<UByte>? =
        if (this.iForward == this.iReverse) {
            null
        } else {
            this.iReverse -= 1
            val start = (this.iReverse.checkedSub(1)?.let({ i -> this.r.value.bounds.ends()[i] }) ?: 0)
            val end = this.lastStart
            this.lastStart = start
            ((this.r.value.fields).subList(start, end))
        }

    public companion object
}

public fun trimAscii(bytes: List<UByte>): List<UByte> = trimAsciiStart(trimAsciiEnd(bytes))

public fun trimAsciiStart(bytes: List<UByte>): List<UByte> {
    var bytes1 = bytes
    while (bytes1 != null) {
        val first = bytes1[0]
        val rest = bytes1.subList(1, bytes1.size)
        if (first.isAsciiWhitespace()) {
            bytes1 = rest
        } else {
            break
        }
    }
    return bytes1
}

public fun trimAsciiEnd(bytes: List<UByte>): List<UByte> {
    var bytes1 = bytes
    while (bytes1 != null) {
        val rest = bytes1.subList(0, bytes1.size - 1)
        val last = bytes1[bytes1.size - 1]
        if (last.isAsciiWhitespace()) {
            bytes1 = rest
        } else {
            break
        }
    }
    return bytes1
}
