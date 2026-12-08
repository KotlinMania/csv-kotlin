// port-lint: tests deserializer.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.csv.deserializer

import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.deserializer.DeserializeErrorKind.*
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.result.Result

public fun <D : DeserializeOwned> de(fields: List<String>): Result<D, Error> {
    val record = StringRecord.from(fields)
    return deserializeStringRecord(record, null)
}

public fun <D : DeserializeOwned> deHeaders(headers: List<String>, fields: List<String>): Result<D, Error> {
    val headers1 = StringRecord.from(headers)
    val record = StringRecord.from(fields)
    return deserializeStringRecord(record, headers1)
}

public fun b(bytes: List<UByte>): List<UByte> = bytes

public class DeserializerInlineTests {
    @kotlin.test.Test
    public fun withHeader() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String,
        )
        val got: Foo = deHeaders(listOf("x", "y", "z"), listOf("hi", "42", "1.3")).unwrap()
        check(got == Foo(x = "hi".into(), y = 42, z = 1.3))
    }

    @kotlin.test.Test
    public fun withHeaderUnknown() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String,
        )
        check(deHeaders<Foo>(listOf("a", "x", "y", "z"), listOf("foo", "hi", "42", "1.3")).isErr())
    }

    @kotlin.test.Test
    public fun withHeaderMissing() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String,
        )
        check(deHeaders<Foo>(listOf("y", "z"), listOf("42", "1.3")).isErr())
    }

    @kotlin.test.Test
    public fun withHeaderMissingOk() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String?,
        )
        val got: Foo = deHeaders(listOf("y", "z"), listOf("42", "1.3")).unwrap()
        check(got == Foo(x = null, y = 42, z = 1.3))
    }

    @kotlin.test.Test
    public fun withHeaderNoFields() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String?,
        )
        val got = deHeaders<Foo>(listOf("y", "z"), listOf())
        check(got.isErr())
    }

    @kotlin.test.Test
    public fun withHeaderEmpty() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String?,
        )
        val got = deHeaders<Foo>(listOf(), listOf())
        check(got.isErr())
    }

    @kotlin.test.Test
    public fun withHeaderEmptyOk() {
        open class Foo
        open class Bar
        val got = deHeaders<Foo>(listOf(), listOf())
        check(got.unwrap() == Foo())
        val got1 = deHeaders<Bar>(listOf(), listOf())
        check(got1.unwrap() == Bar())
        val got2 = deHeaders<Unit>(listOf(), listOf())
        check(got2.unwrap() == Unit)
    }

    @kotlin.test.Test
    public fun withoutHeader() {
        open class Foo(
            public var z: Double,
            public var y: Int,
            public var x: String,
        )
        val got: Foo = de(listOf("1.3", "42", "hi")).unwrap()
        check(got == Foo(x = "hi".into(), y = 42, z = 1.3))
    }

    @kotlin.test.Test
    public fun noFields() {
        check(de<String>(listOf()).isErr())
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
        open class Foo(
            public var field0: Int,
            public var field1: Boolean,
        )
        val got: Pair<Int, Boolean> = de(listOf("42", "true")).unwrap()
        check(got == Pair(42, true))
        val got1: Foo = de(listOf("42", "true")).unwrap()
        check(got1 == Foo(42, true))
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
        val got: List<Int> = de(listOf("1", "5", "10")).unwrap()
        check(got == mutableListOf(1, 5, 10))
    }

    @kotlin.test.Test
    public fun simpleHexSeq() {
        val got: List<Int> = de(listOf("0x7F", "0xA9", "0x10")).unwrap()
        check(got == mutableListOf(0x7F, 0xA9, 0x10))
    }

    @kotlin.test.Test
    public fun mixedHexSeq() {
        val got: List<Int> = de(listOf("0x7F", "0xA9", "10")).unwrap()
        check(got == mutableListOf(0x7F, 0xA9, 10))
    }

    @kotlin.test.Test
    public fun badHexSeq() {
        check(de<List<UByte>>(listOf("7F", "0xA9", "10")).isErr())
    }

    @kotlin.test.Test
    public fun seqInStruct() {
        open class Foo(
            public var xs: List<Int>,
        )
        val got: Foo = de(listOf("1", "5", "10")).unwrap()
        check(got == Foo(xs = mutableListOf(1, 5, 10)))
    }

    @kotlin.test.Test
    public fun seqInStructTail() {
        open class Foo(
            public var label: String,
            public var xs: List<Int>,
        )
        val got: Foo = de(listOf("foo", "1", "5", "10")).unwrap()
        check(got == Foo(label = "foo".into(), xs = mutableListOf(1, 5, 10)))
    }

    @kotlin.test.Test
    public fun mapHeaders() {
        val got: MutableMap<String, Int> = deHeaders(listOf("a", "b", "c"), listOf("1", "5", "10")).unwrap()
        check(got.size == 3)
        check(got["a"] == 1)
        check(got["b"] == 5)
        check(got["c"] == 10)
    }

    @kotlin.test.Test
    public fun mapNoHeaders() {
        val got = de<MutableMap<String, Int>>(listOf("1", "5", "10"))
        check(got.isErr())
    }

    @kotlin.test.Test
    public fun bytes() {
        val got: List<UByte> = de<BString>(listOf("foobar")).unwrap().into()
        check(got == "foobar".encodeToByteArray().toVec())
    }

    @kotlin.test.Test
    public fun adjacentFixedArrays() {
        val got: Pair<UIntArray, UIntArray> = de(listOf("1", "5", "10", "15")).unwrap()
        check(got == Pair(listOf(1, 5), listOf(10, 15)))
    }

    @kotlin.test.Test
    public fun enumLabelSimpleTagged() {
        sealed class Label {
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
        open class Row(
            public var label: Label,
            public var x: Double,
        )
        val got: Row = deHeaders(listOf("label", "x"), listOf("bar", "5")).unwrap()
        check(got == Row(label = Label.Bar, x = 5.0))
    }

    @kotlin.test.Test
    public fun enumUntagged() {
        sealed class Boolish {
            public data class Bool(public var value: Boolean) : Boolish()
            public data class Number(public var value: Long) : Boolish()
            public data class String(public var value: String) : Boolish()

            public fun rustEquals(other: Boolish): Boolean = this == other
        }
        open class Row(
            public var x: Boolish,
            public var y: Boolish,
            public var z: Boolish,
        )
        val got: Row = deHeaders(listOf("x", "y", "z"), listOf("true", "null", "1")).unwrap()
        check(got == Row(x = Boolish.Bool(true), y = Boolish.String("null".into()), z = Boolish.Number(1)))
    }

    @kotlin.test.Test
    public fun optionEmptyField() {
        open class Foo(
            public var a: Int?,
            public var b: String,
            public var c: Int?,
        )
        val got: Foo = deHeaders(listOf("a", "b", "c"), listOf("", "foo", "5")).unwrap()
        check(got == Foo(a = null, b = "foo".into(), c = 5))
    }

    @kotlin.test.Test
    public fun optionInvalidField() {
        open class Foo(
            public var a: Int?,
            public var b: Int?,
            public var c: Int?,
        )
        val got: Foo = deHeaders(listOf("a", "b", "c"), listOf("xyz", "", "5")).unwrap()
        check(got == Foo(a = null, b = null, c = 5))
    }

    @kotlin.test.Test
    public fun borrowed() {
        open class Foo(
            public var a: String,
            public var b: Int,
            public var c: String,
        )
        val headers = StringRecord.from(mutableListOf("a", "b", "c"))
        val record = StringRecord.from(mutableListOf("foo", "5", "bar"))
        val got: Foo = deserializeStringRecord(record, headers).unwrap()
        check(got == Foo(a = "foo", b = 5, c = "bar"))
    }

    @kotlin.test.Test
    public fun borrowedMap() {
        val headers = StringRecord.from(mutableListOf("a", "b", "c"))
        val record = StringRecord.from(mutableListOf("aardvark", "bee", "cat"))
        val got: MutableMap<String, String> = deserializeStringRecord(record, headers).unwrap()
        val expected: MutableMap<String, String> = (headers.iter().zip(record)).toMap(LinkedHashMap())
        check(got == expected)
    }

    @kotlin.test.Test
    public fun borrowedMapBytes() {
        val headers = ByteRecord.from(mutableListOf("a".encodeToByteArray(), "ÿ".encodeToByteArray(), "c".encodeToByteArray()))
        val record = ByteRecord.from(mutableListOf("aardvark", "bee", "cat"))
        val got: MutableMap<List<UByte>, List<UByte>> = deserializeByteRecord(record, headers).unwrap()
        val expected: MutableMap<List<UByte>, List<UByte>> = (headers.iter().zip(record)).toMap(LinkedHashMap())
        check(got == expected)
    }

    @kotlin.test.Test
    public fun flatten() {
        open class Input(
            public var x: Double,
            public var y: Double,
        )
        open class Properties(
            public var prop1: Double,
            public var prop2: Double,
        )
        open class Row(
            public var input: Input,
            public var properties: Properties,
        )
        val header = StringRecord.from(mutableListOf("x", "y", "prop1", "prop2"))
        val record = StringRecord.from(mutableListOf("1", "2", "3", "4"))
        val got: Row = record.deserialize(header).unwrap()
        check(got == Row(input = Input(x = 1.0, y = 2.0), properties = Properties(prop1 = 3.0, prop2 = 4.0)))
    }

    @kotlin.test.Test
    public fun partiallyInvalidUtf8() {
        open class Row(
            public var h1: String,
            public var h2: BString,
            public var h3: String,
        )
        val headers = ByteRecord.from(mutableListOf("h1".encodeToByteArray(), "h2".encodeToByteArray(), "h3".encodeToByteArray()))
        val record = ByteRecord.from(mutableListOf(b("baz".encodeToByteArray()), b("fooÿbar".encodeToByteArray()), b("quux".encodeToByteArray())))
        val got: Row = deserializeByteRecord(record, headers).unwrap()
        check(got == Row(h1 = "baz".toString(), h2 = BString.from("fooÿbar".encodeToByteArray().toVec()), h3 = "quux".toString()))
    }
}
