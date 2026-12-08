// port-lint: tests serializer.rs
package io.github.kotlinmania.csv.serializer

import io.github.kotlinmania.bstr.ByteSlice
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.writer.Writer
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.string.fromUtf8String
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.serdecore.ser.Serialize

internal fun <S : Serialize> serialize(s: S): RustAllocString {
    var wtr = Writer.fromWriter(Vec.new())
    s.serialize(SeRecord(wtr = wtr)).unwrap()
    wtr.writeRecord(null).unwrap()
    return fromUtf8String(wtr.intoInner().unwrap()).unwrap()
}

/**
 * Serialize using `SeHeader`. Returns whether a header was written and
 * the output of the writer.
 */
internal fun <S : Serialize> serializeHeader(s: S): Pair<Boolean, RustAllocString> {
    val wtr = Writer.fromWriter(Vec.new())
    val wrote = run {
        val ser = SeHeader.new(wtr)
        s.serialize(ser).unwrap()
        ser.wroteHeader()
    }
    return Pair(wrote, fromUtf8String(wtr.intoInner().unwrap()).unwrap())
}

internal fun <S : Serialize> serializeErr(s: S): Error {
    var wtr = Writer.fromWriter(Vec.new())
    return s.serialize(SeRecord(wtr = wtr)).unwrapErr()
}

internal fun <S : Serialize> serializeHeaderErr(s: S): Error {
    val wtr = Writer.fromWriter(Vec.new())
    return s.serialize(SeHeader.new(wtr)).unwrapErr()
}

public class SerializerInlineTests {
    @kotlin.test.Test
    public fun bool() {
        val got = serialize(true)
        check(got == "true\n")
        val (wrote, got1) = serializeHeader(true)
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun integer() {
        val got = serialize(12345)
        check(got == "12345\n")
        val (wrote, got1) = serializeHeader(12345)
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun integerU128() {
        val got = serialize(I128.MAX_VALUE.toU128() + U128(0x0uL, 0x1uL))
        check(got == "170141183460469231731687303715884105728\n")
        val (wrote, got1) = serializeHeader(12345)
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun integerI128() {
        val got = serialize(I128.MAX_VALUE)
        check(got == "170141183460469231731687303715884105727\n")
        val (wrote, got1) = serializeHeader(12345)
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun float() {
        val got = serialize(1.23)
        check(got == "1.23\n")
        val (wrote, got1) = serializeHeader(1.23)
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun floatNan() {
        val got = serialize(Double.NaN)
        check(got == "NaN\n")
        val (wrote, got1) = serializeHeader(Double.NaN)
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun char() {
        val got = serialize('\u2603')
        check(got == "☃\n")
        val (wrote, got1) = serializeHeader('\u2603')
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun str() {
        val got = serialize("how\nare\n\"you\"?")
        check(got == "\"how\nare\n\"\"you\"\"?\"\n")
        val (wrote, got1) = serializeHeader("how\nare\n\"you\"?")
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun bytes() {
        val got = serialize("how\nare\n\"you\"?".encodeToByteArray().asBstr())
        check(got == "\"how\nare\n\"\"you\"\"?\"\n")
        val (wrote, got1) = serializeHeader("how\nare\n\"you\"?".encodeToByteArray())
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun option() {
        val got = serialize(null)
        check(got == "\"\"\n")
        val (wrote, got1) = serializeHeader(null)
        check(!wrote)
        check(got1 == "")
        val got2 = serialize(5)
        check(got2 == "5\n")
        val (wrote1, got3) = serializeHeader(5)
        check(!wrote1)
        check(got3 == "")
    }

    @kotlin.test.Test
    public fun unit() {
        val got = serialize(Unit)
        check(got == "\"\"\n")
        val (wrote, got1) = serializeHeader(Unit)
        check(!wrote)
        check(got1 == "")
        val got2 = serialize(Pair(5, Unit))
        check(got2 == "5,\n")
        val (wrote1, got3) = serializeHeader(Unit)
        check(!wrote1)
        check(got3 == "")
    }

    @kotlin.test.Test
    public fun structUnit() {
        StructUnitScope.run()
    }

    @kotlin.test.Test
    public fun structNewtype() {
        StructNewtypeScope.run()
    }

    @kotlin.test.Test
    public fun enumUnits() {
        EnumUnitsScope.run()
    }

    @kotlin.test.Test
    public fun enumNewtypes() {
        EnumNewtypesScope.run()
    }

    @kotlin.test.Test
    public fun seq() {
        val got = serialize(Vec.from(listOf(1, 2, 3)))
        check(got == "1,2,3\n")
        val (wrote, got1) = serializeHeader(Vec.from(listOf(1, 2, 3)))
        check(!wrote)
        check(got1 == "")
    }

    @kotlin.test.Test
    public fun tuple() {
        val row = Triple(true, 1.5, "hi")
        val got = serialize(row)
        check(got == "true,1.5,hi\n")
        val (wrote, got1) = serializeHeader(row)
        check(!wrote)
        check(got1 == "")
        val row1 = Triple(true, 1.5, Vec.from(listOf(1, 2, 3)))
        val got2 = serialize(row1.clone())
        check(got2 == "true,1.5,1,2,3\n")
        val (wrote1, got3) = serializeHeader(row1.clone())
        check(!wrote1)
        check(got3 == "")
    }

    @kotlin.test.Test
    public fun tupleStruct() {
        TupleStructScope.run()
    }

    @kotlin.test.Test
    public fun tupleVariant() {
        TupleVariantScope.run()
    }

    @kotlin.test.Test
    public fun enumStructVariant() {
        EnumStructVariantScope.run()
    }

    @kotlin.test.Test
    public fun structNoHeaders() {
        StructNoHeadersScope.run()
    }

    @kotlin.test.Test
    public fun structNoHeaders128() {
        StructNoHeaders128Scope.run()
    }

    @kotlin.test.Test
    public fun structHeaders() {
        StructHeadersScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersNested() {
        StructHeadersNestedScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersNestedSeq() {
        StructHeadersNestedSeqScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersInsideTuple() {
        StructHeadersInsideTupleScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersInsideTupleScalarBefore() {
        StructHeadersInsideTupleScalarBeforeScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersInsideTupleScalarAfter() {
        StructHeadersInsideTupleScalarAfterScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersInsideSeq() {
        StructHeadersInsideSeqScope.run()
    }

    @kotlin.test.Test
    public fun structHeadersInsideNestedTupleSeq() {
        StructHeadersInsideNestedTupleSeqScope.run()
    }
}

private object StructUnitScope {
    public open class Foo {
        public companion object
    }

    internal fun run() {
        val got = serialize(Foo())
        check(got == "Foo\n")
        val (wrote, got1) = serializeHeader(Foo())
        check(!wrote)
        check(got1 == "")
    }
}

private object StructNewtypeScope {
    public open class Foo(
        public var value: Double,
    ) {
        public var field0: Double
            get() = value
            set(v) {
                value = v
            }

        public companion object
    }

    internal fun run() {
        val got = serialize(Foo(1.5))
        check(got == "1.5\n")
        val (wrote, got1) = serializeHeader(Foo(1.5))
        check(!wrote)
        check(got1 == "")
    }
}

private object EnumUnitsScope {
    public sealed class Wat {
        public data object Foo : Wat()
        public data object Bar : Wat()
        public data object Baz : Wat()

        private fun kmDiscriminant(): Int =
            when (this) {
            Foo -> 0
            Bar -> 1
            Baz -> 2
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

    internal fun run() {
        val got = serialize({ Wat.Foo(it) })
        check(got == "Foo\n")
        val (wrote, got1) = serializeHeader({ Wat.Foo(it) })
        check(!wrote)
        check(got1 == "")
        val got2 = serialize({ Wat.Bar(it) })
        check(got2 == "Bar\n")
        val (wrote1, got3) = serializeHeader({ Wat.Bar(it) })
        check(!wrote1)
        check(got3 == "")
        val got4 = serialize({ Wat.Baz(it) })
        check(got4 == "Baz\n")
        val (wrote2, got5) = serializeHeader({ Wat.Baz(it) })
        check(!wrote2)
        check(got5 == "")
    }
}

private object EnumNewtypesScope {
    public sealed class Wat {
        public data class Foo(public var value: Int) : Wat()
        public data class Bar(public var value: Float) : Wat()
        public data class Baz(public var value: Boolean) : Wat()
    }

    internal fun run() {
        val got = serialize(Wat.Foo(5))
        check(got == "5\n")
        val (wrote, got1) = serializeHeader(Wat.Foo(5))
        check(!wrote)
        check(got1 == "")
        val got2 = serialize(Wat.Bar(1.5f))
        check(got2 == "1.5\n")
        val (wrote1, got3) = serializeHeader(Wat.Bar(1.5f))
        check(!wrote1)
        check(got3 == "")
        val got4 = serialize(Wat.Baz(true))
        check(got4 == "true\n")
        val (wrote2, got5) = serializeHeader(Wat.Baz(true))
        check(!wrote2)
        check(got5 == "")
    }
}

private object TupleStructScope {
    public open class Foo(
        public var field0: Boolean,
        public var field1: Int,
        public var field2: RustAllocString,
    ) {
        public open fun clone(): Foo = Foo(field0, field1, field2)

        public companion object
    }

    internal fun run() {
        val row = Foo(false, 42, RustAllocString.from("hi"))
        val got = serialize(row.clone())
        check(got == "false,42,hi\n")
        val (wrote, got1) = serializeHeader(row.clone())
        check(!wrote)
        check(got1 == "")
    }
}

private object TupleVariantScope {
    public sealed class Foo {
        public data class X(public var field0: Boolean, public var field1: Int, public var field2: RustAllocString) : Foo()
    }

    internal fun run() {
        val row = Foo.X(false, 42, RustAllocString.from("hi"))
        val err = serializeErr(row.clone())
        when (val matchVal = err.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x = matchVal
                error("expected ErrorKind::Serialize but got '$x'")
            }
        }
        val err1 = serializeHeaderErr(row.clone())
        when (val matchVal1 = err1.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x1 = matchVal1
                error("expected ErrorKind::Serialize but got '$x1'")
            }
        }
    }
}

private object EnumStructVariantScope {
    public sealed class Foo {
        public data class X(public var a: Boolean, public var b: Int, public var c: RustAllocString) : Foo()
    }

    internal fun run() {
        val row = Foo.X(a = false, b = 1, c = "hi")
        val err = serializeErr(row.clone())
        when (val matchVal = err.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x = matchVal
                error("expected ErrorKind::Serialize but got '$x'")
            }
        }
        val err1 = serializeHeaderErr(row.clone())
        when (val matchVal1 = err1.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x1 = matchVal1
                error("expected ErrorKind::Serialize but got '$x1'")
            }
        }
    }
}

private object StructNoHeadersScope {
    public open class Foo(
        public var x: Boolean,
        public var y: Int,
        public var z: RustAllocString,
    ) {
        public companion object
    }

    internal fun run() {
        val got = serialize(Foo(x = true, y = 5, z = "hi"))
        check(got == "true,5,hi\n")
    }
}

private object StructNoHeaders128Scope {
    public open class Foo(
        public var x: I128,
        public var y: U128,
    ) {
        public companion object
    }

    internal fun run() {
        val got = serialize(Foo(x = I128.MAX_VALUE, y = U128.MAX_VALUE))
        check(got == "170141183460469231731687303715884105727,340282366920938463463374607431768211455\n")
    }
}

private object StructHeadersScope {
    public open class Foo(
        public var x: Boolean,
        public var y: Int,
        public var z: RustAllocString,
    ) {
        public open fun clone(): Foo = Foo(x, y, z)

        public companion object
    }

    internal fun run() {
        val row = Foo(x = true, y = 5, z = "hi")
        val (wrote, got) = serializeHeader(row.clone())
        check(wrote)
        check(got == "x,y,z")
        val got1 = serialize(row.clone())
        check(got1 == "true,5,hi\n")
    }
}

private object StructHeadersNestedScope {
    public open class Foo(
        public var label: RustAllocString,
        public var nest: Nested,
    ) {
        public open fun clone(): Foo = Foo(label, nest)

        public companion object
    }

    public open class Nested(
        public var label2: RustAllocString,
        public var value: Int,
    ) {
        public open fun clone(): Nested = Nested(label2, value)

        public companion object
    }

    internal fun run() {
        val row = Foo(label = "foo", nest = Nested(label2 = "bar", value = 5))
        val got = serialize(row.clone())
        check(got == "foo,bar,5\n")
        val err = serializeHeaderErr(row.clone())
        when (val matchVal = err.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x = matchVal
                error("expected ErrorKind::Serialize but got '$x'")
            }
        }
    }
}

private object StructHeadersNestedSeqScope {
    public open class Foo internal constructor(
        public var label: RustAllocString,
        valuesCtorArg: Vec<Int, Global>,
    ) {
        public var values: Vec<Int, Global> = valuesCtorArg
            internal set

        public open fun clone(): Foo = Foo(label, values)

        public companion object {
            public operator fun invoke(
                label: RustAllocString,
                values: Vec<Int, Global>,
            ): Foo = Foo(
                label = label,
                valuesCtorArg = values,
            )
        }
    }

    internal fun run() {
        val row = Foo(label = "foo", values = Vec.from(listOf(1, 2, 3)))
        val got = serialize(row.clone())
        check(got == "foo,1,2,3\n")
        val err = serializeHeaderErr(row.clone())
        when (val matchVal = err.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x = matchVal
                error("expected ErrorKind::Serialize but got '$x'")
            }
        }
    }
}

private object StructHeadersInsideTupleScope {
    public open class Foo(
        public var label: RustAllocString,
        public var num: Double,
    ) {
        public open fun clone(): Foo = Foo(label, num)

        public companion object
    }

    public open class Bar(
        public var label2: Boolean,
        public var value: Int,
        public var empty: Unit,
    ) {
        public open fun clone(): Bar = Bar(label2, value, empty)

        public companion object
    }

    internal fun run() {
        val row = Triple(Foo(label = RustAllocString.from("hi"), num = 5.0), Bar(label2 = true, value = 3, empty = Unit), Foo(label = RustAllocString.from("baz"), num = 2.3))
        val got = serialize(row.clone())
        check(got == "hi,5.0,true,3,,baz,2.3\n")
        val (wrote, got1) = serializeHeader(row.clone())
        check(wrote)
        check(got1 == "label,num,label2,value,empty,label,num")
    }
}

private object StructHeadersInsideTupleScalarBeforeScope {
    public open class Foo(
        public var label: RustAllocString,
        public var num: Double,
    ) {
        public open fun clone(): Foo = Foo(label, num)

        public companion object
    }

    internal fun run() {
        val row = Pair(3.14, Foo(label = RustAllocString.from("hi"), num = 5.0))
        val got = serialize(row.clone())
        check(got == "3.14,hi,5.0\n")
        val err = serializeHeaderErr(row.clone())
        when (val matchVal = err.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x = matchVal
                error("expected ErrorKind::Serialize but got '$x'")
            }
        }
    }
}

private object StructHeadersInsideTupleScalarAfterScope {
    public open class Foo(
        public var label: RustAllocString,
        public var num: Double,
    ) {
        public open fun clone(): Foo = Foo(label, num)

        public companion object
    }

    internal fun run() {
        val row = Pair(Foo(label = RustAllocString.from("hi"), num = 5.0), 3.14)
        val got = serialize(row.clone())
        check(got == "hi,5.0,3.14\n")
        val err = serializeHeaderErr(row.clone())
        when (val matchVal = err.kind()) {
            is ErrorKind.Serialize -> {}
            else -> {
                val x = matchVal
                error("expected ErrorKind::Serialize but got '$x'")
            }
        }
    }
}

private object StructHeadersInsideSeqScope {
    public open class Foo(
        public var label: RustAllocString,
        public var num: Double,
    ) {
        public open fun clone(): Foo = Foo(label, num)

        public companion object
    }

    internal fun run() {
        val row = Vec.from(listOf(Foo(label = RustAllocString.from("hi"), num = 5.0), Foo(label = RustAllocString.from("baz"), num = 2.3)))
        val got = serialize(row.clone())
        check(got == "hi,5.0,baz,2.3\n")
        val (wrote, got1) = serializeHeader(row.clone())
        check(wrote)
        check(got1 == "label,num,label,num")
    }
}

private object StructHeadersInsideNestedTupleSeqScope {
    public open class Foo(
        public var label: RustAllocString,
        public var num: Double,
    ) {
        public open fun clone(): Foo = Foo(label, num)

        public companion object
    }

    public open class Bar(
        public var label2: Baz,
        public var value: Int,
        public var empty: Unit,
    ) {
        public open fun clone(): Bar = Bar(label2, value, empty)

        public companion object
    }

    public open class Baz(
        public var value: Boolean,
    ) {
        public var field0: Boolean
            get() = value
            set(v) {
                value = v
            }

        public open fun clone(): Baz = Baz(value)

        public companion object
    }

    internal fun run() {
        val row = Pair(Pair(Foo(label = RustAllocString.from("hi"), num = 5.0), Bar(label2 = Baz(true), value = 3, empty = Unit)), Vec.from(listOf(Foo(label = RustAllocString.from("baz"), num = 2.3))))
        val got = serialize(row.clone())
        check(got == "hi,5.0,true,3,,baz,2.3\n")
        val (wrote, got1) = serializeHeader(row.clone())
        check(wrote)
        check(got1 == "label,num,label2,value,empty,label,num")
    }
}
