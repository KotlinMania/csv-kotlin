// port-lint: tests deserializer.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.csv.deserializer

import io.github.kotlinmania.bstr.BString
import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serde.Deserialize
import io.github.kotlinmania.serde.de.DeserializeOwned

internal fun <D : DeserializeOwned> de(fields: List<String>): Result<D, Error> {
    val record = StringRecord.from(fields)
    return deserializeStringRecord(record, null)
}

internal fun <D : DeserializeOwned> deHeaders(headers: List<String>, fields: List<String>): Result<D, Error> {
    val headers1 = StringRecord.from(headers)
    val record = StringRecord.from(fields)
    return deserializeStringRecord(record, headers1)
}

internal fun b(bytes: List<UByte>): List<UByte> = bytes

public class DeserializerInlineTests {
    @kotlin.test.Test
    public fun withHeader() {
        WithHeaderScope.run()
    }

    @kotlin.test.Test
    public fun withHeaderUnknown() {
        WithHeaderUnknownScope.run()
    }

    @kotlin.test.Test
    public fun withHeaderMissing() {
        WithHeaderMissingScope.run()
    }

    @kotlin.test.Test
    public fun withHeaderMissingOk() {
        WithHeaderMissingOkScope.run()
    }

    @kotlin.test.Test
    public fun withHeaderNoFields() {
        WithHeaderNoFieldsScope.run()
    }

    @kotlin.test.Test
    public fun withHeaderEmpty() {
        WithHeaderEmptyScope.run()
    }

    @kotlin.test.Test
    public fun withHeaderEmptyOk() {
        WithHeaderEmptyOkScope.run()
    }

    @kotlin.test.Test
    public fun withoutHeader() {
        WithoutHeaderScope.run()
    }

    @kotlin.test.Test
    public fun noFields() {
        check(de<RustAllocString>(listOf()).isErr())
    }

    @kotlin.test.Test
    public fun oneField() {
        val got: Int = de(listOf("42")).unwrap()
        check(got == 42)
    }

    @kotlin.test.Test
    public fun oneField128() {
        val got: I128 = de(listOf("2010223372036854775808")).unwrap()
        check(got == U128(0x6cuL, 0xf974123f64a40000uL))
    }

    @kotlin.test.Test
    public fun twoFields() {
        TwoFieldsScope.run()
    }

    @kotlin.test.Test
    public fun twoFieldsTooMany() {
        val got: Pair<Int, Boolean> = de(listOf("42", "true", "z", "z")).unwrap()
        check(got == Pair(42, true))
    }

    @kotlin.test.Test
    public fun twoFieldsTooFew() {
        check(de<Pair<Int, Boolean>>(listOf("42")).isErr())
    }

    @kotlin.test.Test
    public fun oneChar() {
        val got: Char = de(listOf("a")).unwrap()
        check(got == 'a')
    }

    @kotlin.test.Test
    public fun noChars() {
        check(de<Char>(listOf("")).isErr())
    }

    @kotlin.test.Test
    public fun tooManyChars() {
        check(de<Char>(listOf("ab")).isErr())
    }

    @kotlin.test.Test
    public fun simpleSeq() {
        val got: Vec<Int, Global> = de(listOf("1", "5", "10")).unwrap()
        check(got == Vec.from(listOf(1, 5, 10)))
    }

    @kotlin.test.Test
    public fun simpleHexSeq() {
        val got: Vec<Int, Global> = de(listOf("0x7F", "0xA9", "0x10")).unwrap()
        check(got == Vec.from(listOf(0x7F, 0xA9, 0x10)))
    }

    @kotlin.test.Test
    public fun mixedHexSeq() {
        val got: Vec<Int, Global> = de(listOf("0x7F", "0xA9", "10")).unwrap()
        check(got == Vec.from(listOf(0x7F, 0xA9, 10)))
    }

    @kotlin.test.Test
    public fun badHexSeq() {
        check(de<Vec<UByte, Global>>(listOf("7F", "0xA9", "10")).isErr())
    }

    @kotlin.test.Test
    public fun seqInStruct() {
        SeqInStructScope.run()
    }

    @kotlin.test.Test
    public fun seqInStructTail() {
        SeqInStructTailScope.run()
    }

    @kotlin.test.Test
    public fun mapHeaders() {
        val got: MutableMap<RustAllocString, Int> = deHeaders(listOf("a", "b", "c"), listOf("1", "5", "10")).unwrap()
        check(got.size == 3)
        check(got["a"] == 1)
        check(got["b"] == 5)
        check(got["c"] == 10)
    }

    @kotlin.test.Test
    public fun mapNoHeaders() {
        val got = de<MutableMap<RustAllocString, Int>>(listOf("1", "5", "10"))
        check(got.isErr())
    }

    @kotlin.test.Test
    public fun bytes() {
        val got: Vec<UByte, Global> = de<BString>(listOf("foobar")).unwrap().into()
        check(got == "foobar".encodeToByteArray().toVec())
    }

    @kotlin.test.Test
    public fun adjacentFixedArrays() {
        val got: Pair<UIntArray, UIntArray> = de(listOf("1", "5", "10", "15")).unwrap()
        check(got == Pair(listOf(1, 5), listOf(10, 15)))
    }

    @kotlin.test.Test
    public fun enumLabelSimpleTagged() {
        EnumLabelSimpleTaggedScope.run()
    }

    @kotlin.test.Test
    public fun enumUntagged() {
        EnumUntaggedScope.run()
    }

    @kotlin.test.Test
    public fun optionEmptyField() {
        OptionEmptyFieldScope.run()
    }

    @kotlin.test.Test
    public fun optionInvalidField() {
        OptionInvalidFieldScope.run()
    }

    @kotlin.test.Test
    public fun borrowed() {
        BorrowedScope.run()
    }

    @kotlin.test.Test
    public fun borrowedMap() {
        val headers = StringRecord.from(Vec.from(listOf("a", "b", "c")))
        val record = StringRecord.from(Vec.from(listOf("aardvark", "bee", "cat")))
        val got: MutableMap<String, String> = deserializeStringRecord(record, headers, { wArg0 -> MutableMap.deserialize(wArg0) }).unwrap()
        val expected: MutableMap<String, String> = (headers.iter().zip(record)).toMap(LinkedHashMap())
        check(got == expected)
    }

    @kotlin.test.Test
    public fun borrowedMapBytes() {
        val headers = ByteRecord.from(Vec.from(listOf("a".encodeToByteArray(), "ÿ".encodeToByteArray(), "c".encodeToByteArray())))
        val record = ByteRecord.from(Vec.from(listOf("aardvark", "bee", "cat")))
        val got: MutableMap<List<UByte>, List<UByte>> = deserializeByteRecord(record, headers, { wArg0 -> MutableMap.deserialize(wArg0) }).unwrap()
        val expected: MutableMap<List<UByte>, List<UByte>> = (headers.iter().zip(record)).toMap(LinkedHashMap())
        check(got == expected)
    }

    @kotlin.test.Test
    public fun flatten() {
        FlattenScope.run()
    }

    @kotlin.test.Test
    public fun partiallyInvalidUtf8() {
        PartiallyInvalidUtf8Scope.run()
    }
}

private object WithHeaderScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString,
    ) {
        public companion object
    }

    internal fun run() {
        val got: Foo = deHeaders(listOf("x", "y", "z"), listOf("hi", "42", "1.3")).unwrap()
        check(got == Foo(x = "hi", y = 42, z = 1.3))
    }
}

private object WithHeaderUnknownScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString,
    ) {
        public companion object
    }

    internal fun run() {
        check(deHeaders<Foo>(listOf("a", "x", "y", "z"), listOf("foo", "hi", "42", "1.3")).isErr())
    }
}

private object WithHeaderMissingScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString,
    ) {
        public companion object
    }

    internal fun run() {
        check(deHeaders<Foo>(listOf("y", "z"), listOf("42", "1.3")).isErr())
    }
}

private object WithHeaderMissingOkScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString?,
    ) {
        public companion object
    }

    internal fun run() {
        val got: Foo = deHeaders(listOf("y", "z"), listOf("42", "1.3")).unwrap()
        check(got == Foo(x = null, y = 42, z = 1.3))
    }
}

private object WithHeaderNoFieldsScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString?,
    ) {
        public companion object
    }

    internal fun run() {
        val got = deHeaders<Foo>(listOf("y", "z"), listOf())
        check(got.isErr())
    }
}

private object WithHeaderEmptyScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString?,
    ) {
        public companion object
    }

    internal fun run() {
        val got = deHeaders<Foo>(listOf(), listOf())
        check(got.isErr())
    }
}

private object WithHeaderEmptyOkScope {
    public open class Foo {
        public companion object
    }

    public open class Bar {
        public companion object
    }

    internal fun run() {
        val got = deHeaders<Foo>(listOf(), listOf())
        check(got.unwrap() == Foo())
        val got1 = deHeaders<Bar>(listOf(), listOf())
        check(got1.unwrap() == Bar())
        val got2 = deHeaders<Unit>(listOf(), listOf())
        check(got2.unwrap() == Unit)
    }
}

private object WithoutHeaderScope {
    public open class Foo(
        public var z: Double,
        public var y: Int,
        public var x: RustAllocString,
    ) {
        public companion object
    }

    internal fun run() {
        val got: Foo = de(listOf("1.3", "42", "hi")).unwrap()
        check(got == Foo(x = "hi", y = 42, z = 1.3))
    }
}

private object TwoFieldsScope {
    public open class Foo(
        public var field0: Int,
        public var field1: Boolean,
    ) {
        public companion object
    }

    internal fun run() {
        val got: Pair<Int, Boolean> = de(listOf("42", "true")).unwrap()
        check(got == Pair(42, true))
        val got1: Foo = de(listOf("42", "true")).unwrap()
        check(got1 == Foo(42, true))
    }
}

private object SeqInStructScope {
    public open class Foo internal constructor(
        xsCtorArg: Vec<Int, Global>,
    ) {
        public var xs: Vec<Int, Global> = xsCtorArg
            internal set

        public companion object {
            public operator fun invoke(
                xs: Vec<Int, Global>,
            ): Foo = Foo(
                xsCtorArg = xs,
            )
        }
    }

    internal fun run() {
        val got: Foo = de(listOf("1", "5", "10")).unwrap()
        check(got == Foo(xs = Vec.from(listOf(1, 5, 10))))
    }
}

private object SeqInStructTailScope {
    public open class Foo internal constructor(
        public var label: RustAllocString,
        xsCtorArg: Vec<Int, Global>,
    ) {
        public var xs: Vec<Int, Global> = xsCtorArg
            internal set

        public companion object {
            public operator fun invoke(
                label: RustAllocString,
                xs: Vec<Int, Global>,
            ): Foo = Foo(
                label = label,
                xsCtorArg = xs,
            )
        }
    }

    internal fun run() {
        val got: Foo = de(listOf("foo", "1", "5", "10")).unwrap()
        check(got == Foo(label = "foo", xs = Vec.from(listOf(1, 5, 10))))
    }
}

private object EnumLabelSimpleTaggedScope {
    public open class Row(
        public var label: Label,
        public var x: Double,
    ) {
        public companion object
    }

    public sealed class Label {
        public data object Foo : Label()
        public data object Bar : Label()
        public data object Baz : Label()

        public fun rustEquals(other: Label): Boolean = this == other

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
        val got: Row = deHeaders(listOf("label", "x"), listOf("bar", "5")).unwrap()
        check(got == Row(label = Label.Bar, x = 5.0))
    }
}

private object EnumUntaggedScope {
    public open class Row(
        public var x: Boolish,
        public var y: Boolish,
        public var z: Boolish,
    ) {
        public companion object
    }

    public sealed class Boolish {
        public data class Bool(public var value: Boolean) : Boolish()
        public data class Number(public var value: Long) : Boolish()
        public data class String(public var value: RustAllocString) : Boolish()

        public fun rustEquals(other: Boolish): Boolean = this == other
    }

    internal fun run() {
        val got: Row = deHeaders(listOf("x", "y", "z"), listOf("true", "null", "1")).unwrap()
        check(got == Row(x = Boolish.Bool(true), y = Boolish.String("null"), z = Boolish.Number(1L)))
    }
}

private object OptionEmptyFieldScope {
    public open class Foo(
        public var a: Int?,
        public var b: RustAllocString,
        public var c: Int?,
    ) {
        public companion object
    }

    internal fun run() {
        val got: Foo = deHeaders(listOf("a", "b", "c"), listOf("", "foo", "5")).unwrap()
        check(got == Foo(a = null, b = "foo", c = 5))
    }
}

private object OptionInvalidFieldScope {
    public open class Foo(
        public var a: Int?,
        public var b: Int?,
        public var c: Int?,
    ) {
        public companion object
    }

    internal fun run() {
        val got: Foo = deHeaders(listOf("a", "b", "c"), listOf("xyz", "", "5")).unwrap()
        check(got == Foo(a = null, b = null, c = 5))
    }
}

private object BorrowedScope {
    public open class Foo(
        public var a: String,
        public var b: Int,
        public var c: String,
    ) {
        public companion object
    }

    internal fun run() {
        val headers = StringRecord.from(Vec.from(listOf("a", "b", "c")))
        val record = StringRecord.from(Vec.from(listOf("foo", "5", "bar")))
        val got: Foo = deserializeStringRecord(record, headers, { wArg0 -> Foo.deserialize(wArg0) }).unwrap()
        check(got == Foo(a = "foo", b = 5, c = "bar"))
    }
}

private object FlattenScope {
    public open class Input(
        public var x: Double,
        public var y: Double,
    ) {
        public companion object
    }

    public open class Properties(
        public var prop1: Double,
        public var prop2: Double,
    ) {
        public companion object
    }

    public open class Row(
        public var input: Input,
        public var properties: Properties,
    ) {
        public companion object
    }

    internal fun run() {
        val header = StringRecord.from(Vec.from(listOf("x", "y", "prop1", "prop2")))
        val record = StringRecord.from(Vec.from(listOf("1", "2", "3", "4")))
        val got: Row = record.deserialize(header, { wArg0 -> Row.deserialize(wArg0) }).unwrap()
        check(got == Row(input = Input(x = 1.0, y = 2.0), properties = Properties(prop1 = 3.0, prop2 = 4.0)))
    }
}

private object PartiallyInvalidUtf8Scope {
    public open class Row(
        public var h1: RustAllocString,
        public var h2: BString,
        public var h3: RustAllocString,
    ) {
        public companion object
    }

    internal fun run() {
        val headers = ByteRecord.from(Vec.from(listOf("h1".encodeToByteArray(), "h2".encodeToByteArray(), "h3".encodeToByteArray())))
        val record = ByteRecord.from(Vec.from(listOf(b("baz".encodeToByteArray()), b("fooÿbar".encodeToByteArray()), b("quux".encodeToByteArray()))))
        val got: Row = deserializeByteRecord(record, headers, { wArg0 -> Row.deserialize(wArg0) }).unwrap()
        check(got == Row(h1 = RustAllocString.from("baz"), h2 = BString.from("fooÿbar".encodeToByteArray().toVec()), h3 = RustAllocString.from("quux")))
    }
}
