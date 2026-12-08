package io.github.kotlinmania.csv

import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * A custom Serde deserializer for possibly invalid `Option<T>` fields.
 *
 * When deserializing CSV data, it is sometimes desirable to simply ignore
 * fields with invalid data. For example, there might be a field that is
 * usually a number, but will occasionally contain garbage data that causes
 * number parsing to fail.
 *
 * You might be inclined to use, say, `Option<Int>` for fields such at this.
 * By default, however, `Option<Int>` will either capture *empty* fields with
 * `None` or valid numeric fields with `Some(theNumber)`. If the field is
 * non-empty and not a valid number, then deserialization will return an error
 * instead of using `None`.
 *
 * This function allows you to override this default behavior. Namely, if
 * `Option<T>` is deserialized with non-empty but invalid data, then the value
 * will be `None` and the error will be ignored.
 *
 * # Example
 *
 * This example shows how to parse CSV records with numerical data, even if
 * some numerical data is absent or invalid. Without the
 * `serde(deserializeWith = "...")` annotations, this example would return
 * an error.
 *
 * ```kotlin
 * import error.Result
 * import reader.Reader
 * import std.result
 *
 * open class Row(
 *     @serde(deserializeWith = "csv.invalidOption")
 *     public var a: Int?,
 *     @serde(deserializeWith = "csv.invalidOption")
 *     public var b: Int?,
 *     @serde(deserializeWith = "csv.invalidOption")
 *     public var c: Int?,
 * )
 * fun example(): Result<Unit> {
 *     val data = "a,b,c\n5,\"\",xyz\n"
 *     var rdr = Reader.fromReader(data.encodeToByteArray().map { it.toUByte() })
 *     return when (val matchVal = rdr.deserialize().next()) {
 *         null -> {
 *             Result.failure(From.from("expected at least one record but got none"))
 *         }
 *         else -> {
 *             val result = matchVal
 *             val record: Row = result.getOrElse { return Result.failure(it) }
 *             check(record == Row(a = 5, b = null, c = null))
 *             Result.success(Unit)
 *         }
 *     }
 * }
 * ```
 */
public fun <D, T> invalidOption(de: D): RustResult<T?, Error> where D : Deserializer = Option.deserialize(de).orElse({ RustResult.Ok<T?, Error>(null) })
