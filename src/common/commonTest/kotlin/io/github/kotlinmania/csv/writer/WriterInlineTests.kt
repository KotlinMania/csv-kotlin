// port-lint: tests writer.rs
package io.github.kotlinmania.csv.writer

import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.serializer.serialize
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public fun wtrAsString(wtr: Writer<List<UByte>>): String = String.fromUtf8(wtr.intoInner().unwrap()).unwrap()

public class WriterInlineTests {
    @kotlin.test.Test
    public fun oneRecord() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeRecord(listOf("a", "b", "c")).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun oneStringRecord() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeRecord(StringRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun oneByteRecord() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeRecord(ByteRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun rawOneByteRecord() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun oneEmptyRecord() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeRecord(listOf("")).unwrap()
        check(wtrAsString(wtr) == "\"\"\n")
    }

    @kotlin.test.Test
    public fun rawOneEmptyRecord() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeByteRecord(ByteRecord.from(mutableListOf(""))).unwrap()
        check(wtrAsString(wtr) == "\"\"\n")
    }

    @kotlin.test.Test
    public fun twoEmptyRecords() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeRecord(listOf("")).unwrap()
        wtr.writeRecord(listOf("")).unwrap()
        check(wtrAsString(wtr) == "\"\"\n\"\"\n")
    }

    @kotlin.test.Test
    public fun rawTwoEmptyRecords() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeByteRecord(ByteRecord.from(mutableListOf(""))).unwrap()
        wtr.writeByteRecord(ByteRecord.from(mutableListOf(""))).unwrap()
        check(wtrAsString(wtr) == "\"\"\n\"\"\n")
    }

    @kotlin.test.Test
    public fun unequalRecordsBad() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeRecord(ByteRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        val err = wtr.writeRecord(ByteRecord.from(mutableListOf("a"))).unwrapErr()
        when (val matchVal = err.kind()) {
            is ErrorKind.UnequalLengths -> {
                val pos = matchVal.pos
                val expectedLen = matchVal.expectedLen
                val len = matchVal.len
                check(pos == null)
                check(expectedLen == 3)
                check(len == 1)
            }
            else -> {
                val x = matchVal
                error("expected UnequalLengths error, but got '$x'")
            }
        }
    }

    @kotlin.test.Test
    public fun rawUnequalRecordsBad() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        val err = wtr.writeByteRecord(ByteRecord.from(mutableListOf("a"))).unwrapErr()
        when (val matchVal = err.kind()) {
            is ErrorKind.UnequalLengths -> {
                val pos = matchVal.pos
                val expectedLen = matchVal.expectedLen
                val len = matchVal.len
                check(pos == null)
                check(expectedLen == 3)
                check(len == 1)
            }
            else -> {
                val x = matchVal
                error("expected UnequalLengths error, but got '$x'")
            }
        }
    }

    @kotlin.test.Test
    public fun unequalRecordsOk() {
        val wtr = WriterBuilder.new().flexible(true).fromWriter(mutableListOf())
        wtr.writeRecord(ByteRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        wtr.writeRecord(ByteRecord.from(mutableListOf("a"))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\na\n")
    }

    @kotlin.test.Test
    public fun rawUnequalRecordsOk() {
        val wtr = WriterBuilder.new().flexible(true).fromWriter(mutableListOf())
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("a", "b", "c"))).unwrap()
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("a"))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\na\n")
    }

    @kotlin.test.Test
    public fun fullBufferShouldNotFlushUnderlying() {
        open class MarkWriteAndFlush(
            public var value: List<UByte>,
        ) : Write<MarkWriteAndFlush> {
            public var field0: List<UByte>
                get() = value
                set(v) {
                    value = v
                }

            public open fun intoString(): String = String.fromUtf8(this.value).unwrap()

            public override fun write(data: List<UByte>): RustResult<Int, Error> {
                when (val tryResult = this.value.write(">".encodeToByteArray())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Int, Error>(tryResult.errValue()) }
                val written = when (val tryResult = this.value.write(data)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Int, Error>(tryResult.errValue()) }
                when (val tryResult = this.value.write("<".encodeToByteArray())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Int, Error>(tryResult.errValue()) }
                return RustResult.Ok<Int, Error>(written)
            }

            public override fun flush(): RustResult<Unit, Error> {
                when (val tryResult = this.value.write("!".encodeToByteArray())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err<Unit, Error>(tryResult.errValue()) }
                return RustResult.Ok<Unit, Error>(Unit)
            }
        }
        val underlying = MarkWriteAndFlush(mutableListOf())
        val wtr = WriterBuilder.new().bufferCapacity(4).fromWriter(underlying)
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("a", "b"))).unwrap()
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("c", "d"))).unwrap()
        wtr.flush().unwrap()
        wtr.writeByteRecord(ByteRecord.from(mutableListOf("e", "f"))).unwrap()
        val got = wtr.intoInner().unwrap().intoString()
        // As the buffer size is 4 we should write each record separately, and
        // flush when explicitly called and implictly in intoInner.
        check(got == ">a,b\n<>c,d\n<!>e,f\n<!")
    }

    @kotlin.test.Test
    public fun serializeWithHeaders() {
        open class Row(
            public var foo: Int,
            public var bar: Double,
            public var baz: Boolean,
        )
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.serialize(Row(foo = I128(0x0L, 0x2auL), bar = 42.5, baz = true)).unwrap()
        check(wtrAsString(wtr) == "foo,bar,baz\n42,42.5,true\n")
    }

    @kotlin.test.Test
    public fun serializeNoHeaders() {
        open class Row(
            public var foo: Int,
            public var bar: Double,
            public var baz: Boolean,
        )
        val wtr = WriterBuilder.new().hasHeaders(false).fromWriter(mutableListOf())
        wtr.serialize(Row(foo = I128(0x0L, 0x2auL), bar = 42.5, baz = true)).unwrap()
        check(wtrAsString(wtr) == "42,42.5,true\n")
    }

    @kotlin.test.Test
    public fun serializeNoHeaders128() {
        open class Row(
            public var foo: I128,
            public var bar: Double,
            public var baz: Boolean,
        )
        val wtr = WriterBuilder.new().hasHeaders(false).fromWriter(mutableListOf())
        wtr.serialize(Row(foo = I128(0x0L, 0x8000000000000000uL), bar = 42.5, baz = true)).unwrap()
        check(wtrAsString(wtr) == "9223372036854775808,42.5,true\n")
    }

    @kotlin.test.Test
    public fun serializeTuple() {
        val wtr = WriterBuilder.new().fromWriter(mutableListOf())
        wtr.serialize(Triple(true, 1.3, "hi")).unwrap()
        check(wtrAsString(wtr) == "true,1.3,hi\n")
    }

    @kotlin.test.Test
    public fun commentCharIsAutomaticallyQuoted() {
        val wtr = WriterBuilder.new().comment(35u.toUByte()).fromWriter(mutableListOf())
        wtr.writeRecord(listOf("# comment", "another")).unwrap()
        val buf = wtr.intoInner().unwrap()
        check(String.fromUtf8(buf).unwrap() == "\"# comment\",another\n")
    }
}
