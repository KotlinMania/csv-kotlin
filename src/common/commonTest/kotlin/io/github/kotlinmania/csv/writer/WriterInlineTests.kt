// port-lint: tests writer.rs
package io.github.kotlinmania.csv.writer

import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.serializer.serialize
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.string.fromUtf8String
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.serde.Serialize
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

internal fun wtrAsString(wtr: Writer<Vec<UByte, Global>>): RustAllocString = fromUtf8String(wtr.intoInner().unwrap()).unwrap()

public class WriterInlineTests {
    @kotlin.test.Test
    public fun oneRecord() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeRecord(listOf("a", "b", "c")).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun oneStringRecord() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeRecord(StringRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun oneByteRecord() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeRecord(ByteRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun rawOneByteRecord() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\n")
    }

    @kotlin.test.Test
    public fun oneEmptyRecord() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeRecord(listOf("")).unwrap()
        check(wtrAsString(wtr) == "\"\"\n")
    }

    @kotlin.test.Test
    public fun rawOneEmptyRecord() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("")))).unwrap()
        check(wtrAsString(wtr) == "\"\"\n")
    }

    @kotlin.test.Test
    public fun twoEmptyRecords() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeRecord(listOf("")).unwrap()
        wtr.writeRecord(listOf("")).unwrap()
        check(wtrAsString(wtr) == "\"\"\n\"\"\n")
    }

    @kotlin.test.Test
    public fun rawTwoEmptyRecords() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("")))).unwrap()
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("")))).unwrap()
        check(wtrAsString(wtr) == "\"\"\n\"\"\n")
    }

    @kotlin.test.Test
    public fun unequalRecordsBad() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeRecord(ByteRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        val err = wtr.writeRecord(ByteRecord.from(Vec.from(listOf("a")))).unwrapErr()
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
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        val err = wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("a")))).unwrapErr()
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
        val wtr = WriterBuilder.new().flexible(true).fromWriter(Vec.new())
        wtr.writeRecord(ByteRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        wtr.writeRecord(ByteRecord.from(Vec.from(listOf("a")))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\na\n")
    }

    @kotlin.test.Test
    public fun rawUnequalRecordsOk() {
        val wtr = WriterBuilder.new().flexible(true).fromWriter(Vec.new())
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("a", "b", "c")))).unwrap()
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("a")))).unwrap()
        check(wtrAsString(wtr) == "a,b,c\na\n")
    }

    @kotlin.test.Test
    public fun fullBufferShouldNotFlushUnderlying() {
        FullBufferShouldNotFlushUnderlyingScope.run()
    }

    @kotlin.test.Test
    public fun serializeWithHeaders() {
        SerializeWithHeadersScope.run()
    }

    @kotlin.test.Test
    public fun serializeNoHeaders() {
        SerializeNoHeadersScope.run()
    }

    @kotlin.test.Test
    public fun serializeNoHeaders128() {
        SerializeNoHeaders128Scope.run()
    }

    @kotlin.test.Test
    public fun serializeTuple() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.serialize(Triple(true, 1.3, "hi")).unwrap()
        check(wtrAsString(wtr) == "true,1.3,hi\n")
    }

    @kotlin.test.Test
    public fun commentCharIsAutomaticallyQuoted() {
        val wtr = WriterBuilder.new().comment(35u.toUByte()).fromWriter(Vec.new())
        wtr.writeRecord(listOf("# comment", "another")).unwrap()
        val buf = wtr.intoInner().unwrap()
        check(fromUtf8String(buf).unwrap() == "\"# comment\",another\n")
    }
}

private object FullBufferShouldNotFlushUnderlyingScope {
    public open class MarkWriteAndFlush internal constructor(
        valueCtorArg: Vec<UByte, Global>,
    ) : Write<MarkWriteAndFlush> {
        public var value: Vec<UByte, Global> = valueCtorArg
            internal set

        public var field0: Vec<UByte, Global>
            get() = value
            set(v) {
                value = v
            }

        public open fun intoString(): RustAllocString = fromUtf8String(this.value).unwrap()

        public override fun write(data: List<UByte>): RustResult<Int, io.github.kotlinmania.rustlang.core.io.error.Error> {
            when (val tryResult = this.value.write(">".encodeToByteArray().map { it.toUByte() })) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
            val written = when (val tryResult = this.value.write(data)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
            when (val tryResult = this.value.write("<".encodeToByteArray().map { it.toUByte() })) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
            return RustResult.Ok<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(written)
        }

        public override fun flush(): RustResult<Unit, io.github.kotlinmania.rustlang.core.io.error.Error> {
            when (val tryResult = this.value.write("!".encodeToByteArray().map { it.toUByte() })) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
            return RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(Unit)
        }

        public companion object {
            public operator fun invoke(
                value: Vec<UByte, Global>,
            ): MarkWriteAndFlush = MarkWriteAndFlush(
                valueCtorArg = value,
            )
        }
    }

    internal fun run() {
        val underlying = MarkWriteAndFlush(Vec.new())
        val wtr = WriterBuilder.new().bufferCapacity(4).fromWriter(underlying)
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("a", "b")))).unwrap()
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("c", "d")))).unwrap()
        wtr.flush().unwrap()
        wtr.writeByteRecord(ByteRecord.from(Vec.from(listOf("e", "f")))).unwrap()
        val got = wtr.intoInner().unwrap().intoString()
        // As the buffer size is 4 we should write each record separately, and
        // flush when explicitly called and implictly in intoInner.
        check(got == ">a,b\n<>c,d\n<!>e,f\n<!")
    }
}

private object SerializeWithHeadersScope {
    public open class Row(
        public var foo: Int,
        public var bar: Double,
        public var baz: Boolean,
    ) {
        public companion object
    }

    internal fun run() {
        val wtr = WriterBuilder.new().fromWriter(Vec.new())
        wtr.serialize(Row(foo = 42, bar = 42.5, baz = true)).unwrap()
        check(wtrAsString(wtr) == "foo,bar,baz\n42,42.5,true\n")
    }
}

private object SerializeNoHeadersScope {
    public open class Row(
        public var foo: Int,
        public var bar: Double,
        public var baz: Boolean,
    ) {
        public companion object
    }

    internal fun run() {
        val wtr = WriterBuilder.new().hasHeaders(false).fromWriter(Vec.new())
        wtr.serialize(Row(foo = 42, bar = 42.5, baz = true)).unwrap()
        check(wtrAsString(wtr) == "42,42.5,true\n")
    }
}

private object SerializeNoHeaders128Scope {
    public open class Row(
        public var foo: I128,
        public var bar: Double,
        public var baz: Boolean,
    ) {
        public companion object
    }

    internal fun run() {
        val wtr = WriterBuilder.new().hasHeaders(false).fromWriter(Vec.new())
        wtr.serialize(Row(foo = I128(0x0L, 0x8000000000000000uL), bar = 42.5, baz = true)).unwrap()
        check(wtrAsString(wtr) == "9223372036854775808,42.5,true\n")
    }
}
