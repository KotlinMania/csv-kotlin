// port-lint: tests byte_record.rs
package io.github.kotlinmania.csv.byterecord

import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.rustlang.core.str.len

internal fun b(s: String): List<UByte> = s.encodeToByteArray().map { it.toUByte() }

public class ByteRecordInlineTests {
    @kotlin.test.Test
    public fun record1() {
        val rec = ByteRecord.new()
        rec.pushField("foo".encodeToByteArray().map { it.toUByte() })
        check(rec.len() == 1)
        check(rec.get(0) == b("foo"))
        check(rec.get(1) == null)
        check(rec.get(2) == null)
    }

    @kotlin.test.Test
    public fun record2() {
        val rec = ByteRecord.new()
        rec.pushField("foo".encodeToByteArray().map { it.toUByte() })
        rec.pushField("quux".encodeToByteArray().map { it.toUByte() })
        check(rec.len() == 2)
        check(rec.get(0) == b("foo"))
        check(rec.get(1) == b("quux"))
        check(rec.get(2) == null)
        check(rec.get(3) == null)
    }

    @kotlin.test.Test
    public fun emptyRecord() {
        val rec = ByteRecord.new()
        check(rec.len() == 0)
        check(rec.get(0) == null)
        check(rec.get(1) == null)
    }

    @kotlin.test.Test
    public fun trimWhitespaceOnly() {
        val rec = ByteRecord.from(Vec.from(listOf(" \t\n\r\u000c".encodeToByteArray())))
        rec.trim()
        check(rec.get(0) == b(""))
    }

    @kotlin.test.Test
    public fun trimFront() {
        val rec = ByteRecord.from(Vec.from(listOf(" abc".encodeToByteArray())))
        rec.trim()
        check(rec.get(0) == b("abc"))
        val rec1 = ByteRecord.from(Vec.from(listOf(b(" abc"), b("  xyz"))))
        rec1.trim()
        check(rec1.get(0) == b("abc"))
        check(rec1.get(1) == b("xyz"))
    }

    @kotlin.test.Test
    public fun trimBack() {
        val rec = ByteRecord.from(Vec.from(listOf("abc ".encodeToByteArray())))
        rec.trim()
        check(rec.get(0) == b("abc"))
        val rec1 = ByteRecord.from(Vec.from(listOf(b("abc "), b("xyz  "))))
        rec1.trim()
        check(rec1.get(0) == b("abc"))
        check(rec1.get(1) == b("xyz"))
    }

    @kotlin.test.Test
    public fun trimBoth() {
        val rec = ByteRecord.from(Vec.from(listOf(" abc ".encodeToByteArray())))
        rec.trim()
        check(rec.get(0) == b("abc"))
        val rec1 = ByteRecord.from(Vec.from(listOf(b(" abc "), b("  xyz  "))))
        rec1.trim()
        check(rec1.get(0) == b("abc"))
        check(rec1.get(1) == b("xyz"))
    }

    @kotlin.test.Test
    public fun trimDoesNotPanicOnEmptyRecords1() {
        val rec = ByteRecord.from(Vec.from(listOf("".encodeToByteArray())))
        rec.trim()
        check(rec.get(0) == b(""))
    }

    @kotlin.test.Test
    public fun trimDoesNotPanicOnEmptyRecords2() {
        val rec = ByteRecord.from(Vec.from(listOf("".encodeToByteArray(), "".encodeToByteArray())))
        rec.trim()
        check(rec.get(0) == b(""))
        check(rec.get(1) == b(""))
    }

    @kotlin.test.Test
    public fun trimDoesNotPanicOnEmptyRecords3() {
        val rec = ByteRecord.new()
        rec.trim()
        check(rec.asSlice().size == 0)
    }

    @kotlin.test.Test
    public fun emptyField1() {
        val rec = ByteRecord.new()
        rec.pushField("".encodeToByteArray().map { it.toUByte() })
        check(rec.len() == 1)
        check(rec.get(0) == b(""))
        check(rec.get(1) == null)
        check(rec.get(2) == null)
    }

    @kotlin.test.Test
    public fun emptyField2() {
        val rec = ByteRecord.new()
        rec.pushField("".encodeToByteArray().map { it.toUByte() })
        rec.pushField("".encodeToByteArray().map { it.toUByte() })
        check(rec.len() == 2)
        check(rec.get(0) == b(""))
        check(rec.get(1) == b(""))
        check(rec.get(2) == null)
        check(rec.get(3) == null)
    }

    @kotlin.test.Test
    public fun emptySurround1() {
        val rec = ByteRecord.new()
        rec.pushField("foo".encodeToByteArray().map { it.toUByte() })
        rec.pushField("".encodeToByteArray().map { it.toUByte() })
        rec.pushField("quux".encodeToByteArray().map { it.toUByte() })
        check(rec.len() == 3)
        check(rec.get(0) == b("foo"))
        check(rec.get(1) == b(""))
        check(rec.get(2) == b("quux"))
        check(rec.get(3) == null)
        check(rec.get(4) == null)
    }

    @kotlin.test.Test
    public fun emptySurround2() {
        val rec = ByteRecord.new()
        rec.pushField("foo".encodeToByteArray().map { it.toUByte() })
        rec.pushField("".encodeToByteArray().map { it.toUByte() })
        rec.pushField("quux".encodeToByteArray().map { it.toUByte() })
        rec.pushField("".encodeToByteArray().map { it.toUByte() })
        check(rec.len() == 4)
        check(rec.get(0) == b("foo"))
        check(rec.get(1) == b(""))
        check(rec.get(2) == b("quux"))
        check(rec.get(3) == b(""))
        check(rec.get(4) == null)
        check(rec.get(5) == null)
    }

    @kotlin.test.Test
    public fun utf8Error1() {
        val rec = ByteRecord.new()
        rec.pushField("foo".encodeToByteArray().map { it.toUByte() })
        rec.pushField("bÿar".encodeToByteArray().map { it.toUByte() })
        val err = StringRecord.fromByteRecord(rec).unwrapErr()
        check(err.utf8Error().field() == 1)
        check(err.utf8Error().validUpTo() == 1)
    }

    @kotlin.test.Test
    public fun utf8Error2() {
        val rec = ByteRecord.new()
        rec.pushField("ÿ".encodeToByteArray().map { it.toUByte() })
        val err = StringRecord.fromByteRecord(rec).unwrapErr()
        check(err.utf8Error().field() == 0)
        check(err.utf8Error().validUpTo() == 0)
    }

    @kotlin.test.Test
    public fun utf8Error3() {
        val rec = ByteRecord.new()
        rec.pushField("aÿ".encodeToByteArray().map { it.toUByte() })
        val err = StringRecord.fromByteRecord(rec).unwrapErr()
        check(err.utf8Error().field() == 0)
        check(err.utf8Error().validUpTo() == 1)
    }

    @kotlin.test.Test
    public fun utf8Error4() {
        val rec = ByteRecord.new()
        rec.pushField("a".encodeToByteArray().map { it.toUByte() })
        rec.pushField("b".encodeToByteArray().map { it.toUByte() })
        rec.pushField("c".encodeToByteArray().map { it.toUByte() })
        rec.pushField("d".encodeToByteArray().map { it.toUByte() })
        rec.pushField("xyzÿ".encodeToByteArray().map { it.toUByte() })
        val err = StringRecord.fromByteRecord(rec).unwrapErr()
        check(err.utf8Error().field() == 4)
        check(err.utf8Error().validUpTo() == 3)
    }

    @kotlin.test.Test
    public fun utf8Error5() {
        val rec = ByteRecord.new()
        rec.pushField("a".encodeToByteArray().map { it.toUByte() })
        rec.pushField("b".encodeToByteArray().map { it.toUByte() })
        rec.pushField("c".encodeToByteArray().map { it.toUByte() })
        rec.pushField("d".encodeToByteArray().map { it.toUByte() })
        rec.pushField("ÿxyz".encodeToByteArray().map { it.toUByte() })
        val err = StringRecord.fromByteRecord(rec).unwrapErr()
        check(err.utf8Error().field() == 4)
        check(err.utf8Error().validUpTo() == 0)
    }

    // This tests a tricky case where a single field on its own isn't valid
    // UTF-8, but the concatenation of all fields is.
    @kotlin.test.Test
    public fun utf8Error6() {
        val rec = ByteRecord.new()
        rec.pushField("aÉ".encodeToByteArray().map { it.toUByte() })
        rec.pushField("b".encodeToByteArray().map { it.toUByte() })
        val err = StringRecord.fromByteRecord(rec).unwrapErr()
        check(err.utf8Error().field() == 0)
        check(err.utf8Error().validUpTo() == 1)
    }

    // This tests that we can always clear a `ByteRecord` and get a guaranteed
    // successful conversion to UTF-8. This permits reusing the allocation.
    @kotlin.test.Test
    public fun utf8ClearOk() {
        val rec = ByteRecord.new()
        rec.pushField("ÿ".encodeToByteArray().map { it.toUByte() })
        check(StringRecord.fromByteRecord(rec).isErr())
        val rec1 = ByteRecord.new()
        rec1.pushField("ÿ".encodeToByteArray().map { it.toUByte() })
        rec1.clear()
        check(StringRecord.fromByteRecord(rec1).isOk())
    }

    @kotlin.test.Test
    public fun iter() {
        val data = Vec.from(listOf("foo", "bar", "baz", "quux", "wat"))
        val rec = ByteRecord.from(data)
        val got: Vec<String, Global> = Vec.from(rec.iter().map({ x -> fromUtf8(x).unwrap() }).toList())
        check(data == got)
    }

    @kotlin.test.Test
    public fun iterReverse() {
        val data = Vec.from(listOf("foo", "bar", "baz", "quux", "wat"))
        val rec = ByteRecord.from(data)
        val got: Vec<String, Global> = Vec.from(rec.iter().rev().map({ x -> fromUtf8(x).unwrap() }).toList())
        data.reverse()
        check(data == got)
    }

    @kotlin.test.Test
    public fun iterForwardAndReverse() {
        val data = Vec.from(listOf("foo", "bar", "baz", "quux", "wat"))
        val rec = ByteRecord.from(data)
        val it = rec.iter()
        check(it.nextBack() == b("wat"))
        check(it.next() == b("foo"))
        check(it.next() == b("bar"))
        check(it.nextBack() == b("quux"))
        check(it.next() == b("baz"))
        check(it.nextBack() == null)
        check(it.next() == null)
    }

    // Check that record equality respects field boundaries.
    //
    // Regression test for #138.
    @kotlin.test.Test
    public fun eqFieldBoundaries() {
        val test1 = ByteRecord.from(Vec.from(listOf("12", "34")))
        val test2 = ByteRecord.from(Vec.from(listOf("123", "4")))
        check(test1 != test2)
    }

    // Check that record equality respects number of fields.
    //
    // Regression test for #138.
    @kotlin.test.Test
    public fun eqRecordLen() {
        val test1 = ByteRecord.from(Vec.from(listOf("12", "34", "56")))
        val test2 = ByteRecord.from(Vec.from(listOf("12", "34")))
        check(test1 != test2)
    }
}
