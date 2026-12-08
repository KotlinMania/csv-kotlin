// port-lint: tests string_record.rs
package io.github.kotlinmania.csv.stringrecord

import io.github.kotlinmania.rustlang.alloc.vec.Vec

public class StringRecordInlineTests {
    @kotlin.test.Test
    public fun trimFront() {
        val rec = StringRecord.from(Vec.from(listOf(" abc")))
        rec.trim()
        check(rec.get(0) == "abc")
        val rec1 = StringRecord.from(Vec.from(listOf(" abc", "  xyz")))
        rec1.trim()
        check(rec1.get(0) == "abc")
        check(rec1.get(1) == "xyz")
    }

    @kotlin.test.Test
    public fun trimBack() {
        val rec = StringRecord.from(Vec.from(listOf("abc ")))
        rec.trim()
        check(rec.get(0) == "abc")
        val rec1 = StringRecord.from(Vec.from(listOf("abc ", "xyz  ")))
        rec1.trim()
        check(rec1.get(0) == "abc")
        check(rec1.get(1) == "xyz")
    }

    @kotlin.test.Test
    public fun trimBoth() {
        val rec = StringRecord.from(Vec.from(listOf(" abc ")))
        rec.trim()
        check(rec.get(0) == "abc")
        val rec1 = StringRecord.from(Vec.from(listOf(" abc ", "  xyz  ")))
        rec1.trim()
        check(rec1.get(0) == "abc")
        check(rec1.get(1) == "xyz")
    }

    @kotlin.test.Test
    public fun trimDoesNotPanicOnEmptyRecords1() {
        val rec = StringRecord.from(Vec.from(listOf("")))
        rec.trim()
        check(rec.get(0) == "")
    }

    @kotlin.test.Test
    public fun trimDoesNotPanicOnEmptyRecords2() {
        val rec = StringRecord.from(Vec.from(listOf("", "")))
        rec.trim()
        check(rec.get(0) == "")
        check(rec.get(1) == "")
    }

    @kotlin.test.Test
    public fun trimDoesNotPanicOnEmptyRecords3() {
        val rec = StringRecord.new()
        rec.trim()
        check(rec.asSlice().length == 0)
    }

    @kotlin.test.Test
    public fun trimWhitespaceOnly() {
        val rec = StringRecord.from(Vec.from(listOf("\t\n\u000b\u000c\r                  　")))
        rec.trim()
        check(rec.get(0) == "")
    }

    // Check that record equality respects field boundaries.
    //
    // Regression test for #138.
    @kotlin.test.Test
    public fun eqFieldBoundaries() {
        val test1 = StringRecord.from(Vec.from(listOf("12", "34")))
        val test2 = StringRecord.from(Vec.from(listOf("123", "4")))
        check(test1 != test2)
    }

    // Check that record equality respects number of fields.
    //
    // Regression test for #138.
    @kotlin.test.Test
    public fun eqRecordLen() {
        val test1 = StringRecord.from(Vec.from(listOf("12", "34", "56")))
        val test2 = StringRecord.from(Vec.from(listOf("12", "34")))
        check(test1 != test2)
    }
}
