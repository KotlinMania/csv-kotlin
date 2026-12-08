// port-lint: tests reader.rs
package io.github.kotlinmania.csv.reader

import io.github.kotlinmania.csv.Trim
import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.byterecord.Position
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.csvcore.readrecordresult.*
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

internal fun b(s: String): List<UByte> = s.encodeToByteArray().map { it.toUByte() }

internal fun s(b: List<UByte>): String = fromUtf8(b).unwrap()

internal fun newpos(byte: ULong, line: ULong, record: ULong): Position {
    val p = Position.new()
    p.setByte(byte).setLine(line).setRecord(record)
    return p
}

public class ReaderInlineTests {
    @kotlin.test.Test
    public fun readByteRecord() {
        val data = b("foo,\"b,ar\",baz\nabc,mno,xyz")
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check(3 == rec.len())
        check("foo" == s(rec[0]))
        check("b,ar" == s(rec[1]))
        check("baz" == s(rec[2]))
        check(rdr.readByteRecord(rec).unwrap())
        check(3 == rec.len())
        check("abc" == s(rec[0]))
        check("mno" == s(rec[1]))
        check("xyz" == s(rec[2]))
        check(!rdr.readByteRecord(rec).unwrap())
    }

    @kotlin.test.Test
    public fun readTrimmedRecordsAndHeaders() {
        val data = b("foo,  bar,\tbaz\n  1,  2,  3\n1\t,\t,3\t\t")
        val rdr = ReaderBuilder.new().hasHeaders(true).trim(Trim.All).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check("1" == s(rec[0]))
        check("2" == s(rec[1]))
        check("3" == s(rec[2]))
        val rec1 = StringRecord.new()
        check(rdr.readRecord(rec1).unwrap())
        check("1" == rec1[0])
        check("" == rec1[1])
        check("3" == rec1[2])
        run {
            val headers = rdr.headers().unwrap()
            check(3 == headers.len())
            check("foo" == headers[0])
            check("bar" == headers[1])
            check("baz" == headers[2])
        }
    }

    @kotlin.test.Test
    public fun readTrimmedHeader() {
        val data = b("foo,  bar,\tbaz\n  1,  2,  3\n1\t,\t,3\t\t")
        val rdr = ReaderBuilder.new().hasHeaders(true).trim(Trim.Headers).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check("  1" == s(rec[0]))
        check("  2" == s(rec[1]))
        check("  3" == s(rec[2]))
        run {
            val headers = rdr.headers().unwrap()
            check(3 == headers.len())
            check("foo" == headers[0])
            check("bar" == headers[1])
            check("baz" == headers[2])
        }
    }

    @kotlin.test.Test
    public fun readTrimedHeaderInvalidUtf8() {
        val data = "foo,  bÿar,\tbaz\na,b,c\nd,e,f".encodeToByteArray()
        val rdr = ReaderBuilder.new().hasHeaders(true).trim(Trim.Headers).fromReader(data)
        val rec = StringRecord.new()
        // force the headers to be read
        rdr.readRecord(rec)
        // Check the byte headers are trimmed
        run {
            val headers = rdr.byteHeaders().unwrap()
            check(3 == headers.len())
            check("foo".encodeToByteArray() == headers[0])
            check("bÿar".encodeToByteArray() == headers[1])
            check("baz".encodeToByteArray() == headers[2])
        }
        run {
            val matchVal = rdr.headers().unwrapErr().kind()
            when {
                matchVal is ErrorKind.Utf8 && matchVal.pos != null -> {
                    val pos = matchVal.pos!!
                    val err = matchVal.err
                    check(pos == newpos(0, 1, 0))
                    check(err.field() == 1)
                    check(err.validUpTo() == 3)
                }
                else -> {
                    val err1 = matchVal
                    error("match failed, got $err1")
                }
            }
        }
    }

    @kotlin.test.Test
    public fun readTrimmedRecords() {
        val data = b("foo,  bar,\tbaz\n  1,  2,  3\n1\t,\t,3\t\t")
        val rdr = ReaderBuilder.new().hasHeaders(true).trim(Trim.Fields).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check("1" == s(rec[0]))
        check("2" == s(rec[1]))
        check("3" == s(rec[2]))
        run {
            val headers = rdr.headers().unwrap()
            check(3 == headers.len())
            check("foo" == headers[0])
            check("  bar" == headers[1])
            check("\tbaz" == headers[2])
        }
    }

    @kotlin.test.Test
    public fun readTrimmedRecordsWithoutHeaders() {
        val data = b("a1, b1\t,\t c1\t\n")
        val rdr = ReaderBuilder.new().hasHeaders(false).trim(Trim.All).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check("a1" == s(rec[0]))
        check("b1" == s(rec[1]))
        check("c1" == s(rec[2]))
    }

    @kotlin.test.Test
    public fun readRecordUnequalFails() {
        val data = b("foo\nbar,baz")
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check(1 == rec.len())
        check("foo" == s(rec[0]))
        when (val matchVal = rdr.readByteRecord(rec)) {
            is RustResult.Err -> {
                val err = matchVal.errValue()
                run {
                    val matchVal1 = err.kind()
                    when {
                        matchVal1 is ErrorKind.UnequalLengths && matchVal1.expectedLen == 1 && matchVal1.len == 2 -> {
                            val pos = matchVal1.pos
                            check(pos == newpos(4, 2, 1))
                        }
                        else -> {
                            val wrong = matchVal1
                            error("match failed, got $wrong")
                        }
                    }
                }
            }
            else -> {
                val wrong1 = matchVal
                error("match failed, got $wrong1")
            }
        }
    }

    @kotlin.test.Test
    public fun readRecordUnequalOk() {
        val data = b("foo\nbar,baz")
        val rdr = ReaderBuilder.new().hasHeaders(false).flexible(true).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check(1 == rec.len())
        check("foo" == s(rec[0]))
        check(rdr.readByteRecord(rec).unwrap())
        check(2 == rec.len())
        check("bar" == s(rec[0]))
        check("baz" == s(rec[1]))
        check(!rdr.readByteRecord(rec).unwrap())
    }

    // This tests that even if we get a CSV error, we can continue reading
    // if we want.
    @kotlin.test.Test
    public fun readRecordUnequalContinue() {
        val data = b("foo\nbar,baz\nquux")
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data)
        val rec = ByteRecord.new()
        check(rdr.readByteRecord(rec).unwrap())
        check(1 == rec.len())
        check("foo" == s(rec[0]))
        when (val matchVal = rdr.readByteRecord(rec)) {
            is RustResult.Err -> {
                val err = matchVal.errValue()
                run {
                    val matchVal1 = err.kind()
                    when {
                        matchVal1 is ErrorKind.UnequalLengths && matchVal1.expectedLen == 1 && matchVal1.len == 2 -> {
                            val pos = matchVal1.pos
                            check(pos == newpos(4, 2, 1))
                        }
                        else -> {
                            val wrong = matchVal1
                            error("match failed, got $wrong")
                        }
                    }
                }
            }
            else -> {
                val wrong1 = matchVal
                error("match failed, got $wrong1")
            }
        }
        check(rdr.readByteRecord(rec).unwrap())
        check(1 == rec.len())
        check("quux" == s(rec[0]))
        check(!rdr.readByteRecord(rec).unwrap())
    }

    @kotlin.test.Test
    public fun readRecordHeaders() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f")
        val rdr = ReaderBuilder.new().hasHeaders(true).fromReader(data)
        val rec = StringRecord.new()
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("a" == rec[0])
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("d" == rec[0])
        check(!rdr.readRecord(rec).unwrap())
        run {
            val headers = rdr.byteHeaders().unwrap()
            check(3 == headers.len())
            check("foo".encodeToByteArray() == headers[0])
            check("bar".encodeToByteArray() == headers[1])
            check("baz".encodeToByteArray() == headers[2])
        }
        run {
            val headers1 = rdr.headers().unwrap()
            check(3 == headers1.len())
            check("foo" == headers1[0])
            check("bar" == headers1[1])
            check("baz" == headers1[2])
        }
    }

    @kotlin.test.Test
    public fun readRecordHeadersInvalidUtf8() {
        val data = "foo,bÿar,baz\na,b,c\nd,e,f".encodeToByteArray()
        val rdr = ReaderBuilder.new().hasHeaders(true).fromReader(data)
        val rec = StringRecord.new()
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("a" == rec[0])
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("d" == rec[0])
        check(!rdr.readRecord(rec).unwrap())
        // Check that we can read the headers as raw bytes, but that
        // if we read them as strings, we get an appropriate UTF-8 error.
        run {
            val headers = rdr.byteHeaders().unwrap()
            check(3 == headers.len())
            check("foo".encodeToByteArray() == headers[0])
            check("bÿar".encodeToByteArray() == headers[1])
            check("baz".encodeToByteArray() == headers[2])
        }
        run {
            val matchVal = rdr.headers().unwrapErr().kind()
            when {
                matchVal is ErrorKind.Utf8 && matchVal.pos != null -> {
                    val pos = matchVal.pos!!
                    val err = matchVal.err
                    check(pos == newpos(0, 1, 0))
                    check(err.field() == 1)
                    check(err.validUpTo() == 1)
                }
                else -> {
                    val err1 = matchVal
                    error("match failed, got $err1")
                }
            }
        }
    }

    @kotlin.test.Test
    public fun readRecordNoHeadersBefore() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f")
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data)
        val rec = StringRecord.new()
        run {
            val headers = rdr.headers().unwrap()
            check(3 == headers.len())
            check("foo" == headers[0])
            check("bar" == headers[1])
            check("baz" == headers[2])
        }
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("foo" == rec[0])
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("a" == rec[0])
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("d" == rec[0])
        check(!rdr.readRecord(rec).unwrap())
    }

    @kotlin.test.Test
    public fun readRecordNoHeadersAfter() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f")
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader(data)
        val rec = StringRecord.new()
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("foo" == rec[0])
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("a" == rec[0])
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("d" == rec[0])
        check(!rdr.readRecord(rec).unwrap())
        val headers = rdr.headers().unwrap()
        check(3 == headers.len())
        check("foo" == headers[0])
        check("bar" == headers[1])
        check("baz" == headers[2])
    }

    @kotlin.test.Test
    public fun seek() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f\ng,h,i")
        val rdr = ReaderBuilder.new().fromReader(Cursor.new(data))
        rdr.seek(newpos(18, 3, 2)).unwrap()
        val rec = StringRecord.new()
        check(18uL == rdr.position().byte())
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("d" == rec[0])
        check(24uL == rdr.position().byte())
        check(4uL == rdr.position().line())
        check(3uL == rdr.position().record())
        check(rdr.readRecord(rec).unwrap())
        check(3 == rec.len())
        check("g" == rec[0])
        check(!rdr.readRecord(rec).unwrap())
    }

    // Test that we can read headers after seeking even if the headers weren't
    // explicit read before seeking.
    @kotlin.test.Test
    public fun seekHeadersAfter() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f\ng,h,i")
        val rdr = ReaderBuilder.new().fromReader(Cursor.new(data))
        rdr.seek(newpos(18, 3, 2)).unwrap()
        check(rdr.headers().unwrap() == Vec.from(listOf("foo", "bar", "baz")))
    }

    // Test that we can read headers after seeking if the headers were read
    // before seeking.
    @kotlin.test.Test
    public fun seekHeadersBeforeAfter() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f\ng,h,i")
        val rdr = ReaderBuilder.new().fromReader(Cursor.new(data))
        val headers = rdr.headers().unwrap().clone()
        rdr.seek(newpos(18, 3, 2)).unwrap()
        check(headers == rdr.headers().unwrap())
    }

    // Test that even if we didn't read headers before seeking, if we seek to
    // the current byte offset, then no seeking is done and therefore we can
    // still read headers after seeking.
    @kotlin.test.Test
    public fun seekHeadersNoActualSeek() {
        val data = b("foo,bar,baz\na,b,c\nd,e,f\ng,h,i")
        val rdr = ReaderBuilder.new().fromReader(Cursor.new(data))
        rdr.seek(Position.new()).unwrap()
        check("foo" == rdr.headers().unwrap()[0])
    }

    // Test that position info is reported correctly in absence of headers.
    @kotlin.test.Test
    public fun positionsNoHeaders() {
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader(("a,b,c\nx,y,z").encodeToByteArray().map { it.toUByte() }).intoRecords()
        val pos = rdr.next()!!.unwrap().position()!!.clone()
        check(pos.byte() == 0uL)
        check(pos.line() == 1uL)
        check(pos.record() == 0uL)
        val pos1 = rdr.next()!!.unwrap().position()!!.clone()
        check(pos1.byte() == 6uL)
        check(pos1.line() == 2uL)
        check(pos1.record() == 1uL)
    }

    // Test that position info is reported correctly with headers.
    @kotlin.test.Test
    public fun positionsHeaders() {
        val rdr = ReaderBuilder.new().hasHeaders(true).fromReader(("a,b,c\nx,y,z").encodeToByteArray().map { it.toUByte() }).intoRecords()
        val pos = rdr.next()!!.unwrap().position()!!.clone()
        check(pos.byte() == 6uL)
        check(pos.line() == 2uL)
        check(pos.record() == 1uL)
    }

    // Test that reading headers on empty data yields an empty record.
    @kotlin.test.Test
    public fun headersOnEmptyData() {
        val rdr = ReaderBuilder.new().fromReader("".encodeToByteArray().map { it.toUByte() })
        val r = rdr.byteHeaders().unwrap()
        check(r.len() == 0)
    }

    // Test that reading the first record on empty data works.
    @kotlin.test.Test
    public fun noHeadersOnEmptyData() {
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader("".encodeToByteArray().map { it.toUByte() })
        check(rdr.records().count() == 0)
    }

    // Test that reading the first record on empty data works, even if
    // we've tried to read headers before hand.
    @kotlin.test.Test
    public fun noHeadersOnEmptyDataAfterHeaders() {
        val rdr = ReaderBuilder.new().hasHeaders(false).fromReader("".encodeToByteArray().map { it.toUByte() })
        check(rdr.headers().unwrap().len() == 0)
        check(rdr.records().count() == 0)
    }
}
