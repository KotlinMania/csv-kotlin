// port-lint: source deserializer.rs
package io.github.kotlinmania.csv.deserializer

import io.github.kotlinmania.csv.byterecord.ByteRecord
import io.github.kotlinmania.csv.byterecord.ByteRecordIter
import io.github.kotlinmania.csv.deserializer.DeserializeErrorKind.*
import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.stringrecord.StringRecord
import io.github.kotlinmania.csv.stringrecord.StringRecordIter
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.num.error.ParseIntError
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixByte
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixI128
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixInt
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixLong
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixShort
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixU128
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixUByte
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixUInt
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixULong
import io.github.kotlinmania.rustlang.core.num.rustFromStrRadixUShort
import io.github.kotlinmania.rustlang.core.num.saturatingSub
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.error.Error as StdError

public typealias Variant = Any

public fun <D : Deserialize> deserializeStringRecord(record: StringRecord, headers: StringRecord?, deserializeDFn: (DeRecordWrap) -> Any?): Result<D, Error> {
    val deser = DeRecordWrap(DeStringRecord(it = record.iter().peekable(), headers = headers?.let({ r -> r.iter() }), field = 0uL))
    return deserializeDFn(deser).mapErr({ err ->
        Error.new(ErrorKind.Deserialize(pos = record.position(), err = err))
    })
}

public fun <D : Deserialize> deserializeByteRecord(record: ByteRecord, headers: ByteRecord?, deserializeDFn: (DeRecordWrap) -> Any?): Result<D, Error> {
    val deser = DeRecordWrap(DeByteRecord(it = record.iter().peekable(), headers = headers?.let({ r -> r.iter() }), field = 0uL))
    return deserializeDFn(deser).mapErr({ err ->
        Error.new(ErrorKind.Deserialize(pos = record.position(), err = err))
    })
}

/**
 * An over-engineered internal trait that permits writing a single Serde
 * deserializer that works on both ByteRecord and StringRecord.
 *
 * We *could* implement a single deserializer on `ByteRecord` and simply
 * convert `StringRecord`s to `ByteRecord`s, but then the implementation
 * would be required to redo UTF-8 validation checks in certain places.
 *
 * How does this work? We create a new `DeRecordWrap` type that wraps
 * either a `StringRecord` or a `ByteRecord`. We then implement
 * `DeRecord` for `DeRecordWrap<ByteRecord>` and `DeRecordWrap<StringRecord>`.
 * Finally, we impl `serde.Deserialize` for `DeRecordWrap<T>` where
 * `T: DeRecord`. That is, the `DeRecord` type corresponds to the differences
 * between deserializing into a `ByteRecord` and deserializing into a
 * `StringRecord`.
 *
 * The scope `r` refers to the scope of the underlying record.
 */
public interface DeRecord {
    /**
     * Returns true if and only if this deserialize has access to headers.
     */
    public fun hasHeaders(): Boolean

    /**
     * Extracts the next string header value from the underlying record.
     */
    public fun nextHeader(): Result<String?, DeserializeError>

    /**
     * Extracts the next raw byte header value from the underlying record.
     */
    public fun nextHeaderBytes(): Result<List<UByte>?, DeserializeError>

    /**
     * Extracts the next string field from the underlying record.
     */
    public fun nextField(): Result<String, DeserializeError>

    /**
     * Extracts the next raw byte field from the underlying record.
     */
    public fun nextFieldBytes(): Result<List<UByte>, DeserializeError>

    /**
     * Peeks at the next field from the underlying record.
     */
    public fun peekField(): List<UByte>?

    /**
     * Returns an error corresponding to the most recently extracted field.
     */
    public fun error(kind: DeserializeErrorKind): DeserializeError

    /**
     * Infer the type of the next field and deserialize it.
     */
    public fun <V : Visitor> inferDeserialize(visitor: V): Result<Value, DeserializeError>
}

public open class DeRecordWrap<T>(
    public var value: T,
) {
    public var field0: T
        get() = value
        set(v) {
            value = v
        }

    public companion object
}

public fun <T : DeRecord> DeRecordWrap<T>.hasHeaders(): Boolean = this.value.hasHeaders()

public fun <T : DeRecord> DeRecordWrap<T>.nextHeader(): Result<String?, DeserializeError> = this.value.nextHeader()

public fun <T : DeRecord> DeRecordWrap<T>.nextHeaderBytes(): Result<List<UByte>?, DeserializeError> = this.value.nextHeaderBytes()

public fun <T : DeRecord> DeRecordWrap<T>.nextField(): Result<String, DeserializeError> = this.value.nextField()

public fun <T : DeRecord> DeRecordWrap<T>.nextFieldBytes(): Result<List<UByte>, DeserializeError> = this.value.nextFieldBytes()

public fun <T : DeRecord> DeRecordWrap<T>.peekField(): List<UByte>? = this.value.peekField()

public fun <T : DeRecord> DeRecordWrap<T>.error(kind: DeserializeErrorKind): DeserializeError = this.value.error(kind)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.inferDeserialize(visitor: V): Result<Value, DeserializeError> = this.value.inferDeserialize(visitor)

public open class DeStringRecord internal constructor(
    itCtorArg: Peekable<StringRecordIter>,
    public var headers: StringRecordIter?,
    public var field: ULong,
) : DeRecord {
    public var it: Peekable<StringRecordIter> = itCtorArg
        internal set

    public override fun hasHeaders(): Boolean = this.headers != null

    public override fun nextHeader(): Result<String?, DeserializeError> = Result.Ok<String?, DeserializeError>(this.headers?.let({ it -> it.next() }))

    public override fun nextHeaderBytes(): Result<List<UByte>?, DeserializeError> {
        return Result.Ok<List<UByte>?, DeserializeError>((when (val tryResult = this.nextHeader()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<List<UByte>?, DeserializeError>(tryResult.errValue()) })?.let({ s -> s.encodeToByteArray().map { it.toUByte() } }))
    }

    public override fun nextField(): Result<String, DeserializeError> =
        when (val matchVal = this.it.next()) {
            null -> Result.Err<String, DeserializeError>(DeserializeError(field = null, kind = Dek.UnexpectedEndOfRow))
            else -> {
                val field = matchVal
                this.field += 1uL
                Result.Ok<String, DeserializeError>(field)
            }
        }

    public override fun nextFieldBytes(): Result<List<UByte>, DeserializeError> = this.nextField().map({ s -> s.encodeToByteArray().map { it.toUByte() } })

    public override fun peekField(): List<UByte>? = this.it.peek().map({ s -> s.encodeToByteArray().map { it.toUByte() } })

    public override fun error(kind: DeserializeErrorKind): DeserializeError = DeserializeError(field = this.field.saturatingSub(1uL), kind = kind)

    public override fun <V : Visitor> inferDeserialize(visitor: V): Result<Value, DeserializeError> {
        val x = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
        return if (x == "true") {
            visitor.visitBool(true)
        } else if (x == "false") {
            visitor.visitBool(false)
        } else when (val matchVal4 = tryPositiveInteger64(x)) {
            null -> {
                when (val matchVal3 = tryNegativeInteger64(x)) {
                    null -> {
                        when (val matchVal2 = tryPositiveInteger128(x)) {
                            null -> {
                                when (val matchVal1 = tryNegativeInteger128(x)) {
                                    null -> {
                                        when (val matchVal = tryFloat(x)) {
                                            null -> {
                                                visitor.visitStr(x)
                                            }
                                            else -> {
                                                val n = matchVal
                                                visitor.visitF64(n)
                                            }
                                        }
                                    }
                                    else -> {
                                        val n1 = matchVal1
                                        visitor.visitI128(n1)
                                    }
                                }
                            }
                            else -> {
                                val n2 = matchVal2
                                visitor.visitU128(n2)
                            }
                        }
                    }
                    else -> {
                        val n3 = matchVal3
                        visitor.visitI64(n3)
                    }
                }
            }
            else -> {
                val n4 = matchVal4
                visitor.visitU64(n4)
            }
        }
    }

    public companion object {
        public operator fun invoke(
            it: Peekable<StringRecordIter>,
            headers: StringRecordIter?,
            field: ULong,
        ): DeStringRecord = DeStringRecord(
            itCtorArg = it,
            headers = headers,
            field = field,
        )
    }
}

public open class DeByteRecord internal constructor(
    itCtorArg: Peekable<ByteRecordIter>,
    public var headers: ByteRecordIter?,
    public var field: ULong,
) : DeRecord {
    public var it: Peekable<ByteRecordIter> = itCtorArg
        internal set

    public override fun hasHeaders(): Boolean = this.headers != null

    public override fun nextHeader(): Result<String?, DeserializeError> {
        return run {
            val matchVal = this.nextHeaderBytes()
            when {
                matchVal is Result.Ok<*, *> && matchVal.okValue() != null -> {
                    val okValueVal = matchVal.okValue()
                    val field = okValueVal
                    Result.Ok<String?, DeserializeError>(when (val tryResult = String.fromUtf8(field).mapErr({ err -> this.error(Dek.InvalidUtf8(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String?, DeserializeError>(tryResult.errValue()) })
                }
                matchVal is Result.Ok<*, *> && matchVal.okValue() == null -> {
                    val None = matchVal.okValue()
                    Result.Ok<String?, DeserializeError>(null)
                }
                else -> {
                    val err = matchVal.errValue()
                    Result.Err<String?, DeserializeError>(err)
                }
            }
        }
    }

    public override fun nextHeaderBytes(): Result<List<UByte>?, DeserializeError> = Result.Ok<List<UByte>?, DeserializeError>(this.headers?.let({ it -> it.next() }))

    public override fun nextField(): Result<String, DeserializeError> =
        this.nextFieldBytes().andThen({ field ->
            String.fromUtf8(field).mapErr({ err -> this.error(Dek.InvalidUtf8(err)) })
        })

    public override fun nextFieldBytes(): Result<List<UByte>, DeserializeError> =
        when (val matchVal = this.it.next()) {
            null -> Result.Err<List<UByte>, DeserializeError>(DeserializeError(field = null, kind = Dek.UnexpectedEndOfRow))
            else -> {
                val field = matchVal
                this.field += 1uL
                Result.Ok<List<UByte>, DeserializeError>(field)
            }
        }

    public override fun peekField(): List<UByte>? = this.it.peek().copied()

    public override fun error(kind: DeserializeErrorKind): DeserializeError = DeserializeError(field = this.field.saturatingSub(1uL), kind = kind)

    public override fun <V : Visitor> inferDeserialize(visitor: V): Result<Value, DeserializeError> {
        val x = when (val tryResult = this.nextFieldBytes()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
        return if (x == "true".encodeToByteArray()) {
            visitor.visitBool(true)
        } else if (x == "false".encodeToByteArray()) {
            visitor.visitBool(false)
        } else when (val matchVal5 = tryPositiveInteger64Bytes(x)) {
            null -> {
                when (val matchVal4 = tryNegativeInteger64Bytes(x)) {
                    null -> {
                        when (val matchVal3 = tryPositiveInteger128Bytes(x)) {
                            null -> {
                                when (val matchVal2 = tryNegativeInteger128Bytes(x)) {
                                    null -> {
                                        when (val matchVal1 = tryFloatBytes(x)) {
                                            null -> {
                                                when (val matchVal = String.fromUtf8(x)) {
                                                    is Result.Ok<*, *> -> {
                                                        val s = matchVal.okValue()
                                                        visitor.visitStr(s)
                                                    }
                                                    else -> {
                                                        visitor.visitBytes(x)
                                                    }
                                                }
                                            }
                                            else -> {
                                                val n = matchVal1
                                                visitor.visitF64(n)
                                            }
                                        }
                                    }
                                    else -> {
                                        val n1 = matchVal2
                                        visitor.visitI128(n1)
                                    }
                                }
                            }
                            else -> {
                                val n2 = matchVal3
                                visitor.visitU128(n2)
                            }
                        }
                    }
                    else -> {
                        val n3 = matchVal4
                        visitor.visitI64(n3)
                    }
                }
            }
            else -> {
                val n4 = matchVal5
                visitor.visitU64(n4)
            }
        }
    }

    public companion object {
        public operator fun invoke(
            it: Peekable<ByteRecordIter>,
            headers: ByteRecordIter?,
            field: ULong,
        ): DeByteRecord = DeByteRecord(
            itCtorArg = it,
            headers = headers,
            field = field,
        )
    }
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeAny(visitor: V): Result<Value, DeserializeError> = this.inferDeserialize(visitor)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeBool(visitor: V): Result<Value, DeserializeError> {
    return visitor.visitBool(when (val tryResult = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }.parse().mapErr({ err -> this.error(Dek.ParseBool(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeU8(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixUByte(digits, 16u)
            }
        }
    return visitor.visitU8(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeU16(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixUShort(digits, 16u)
            }
        }
    return visitor.visitU16(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeU32(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixUInt(digits, 16u)
            }
        }
    return visitor.visitU32(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeU64(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixULong(digits, 16u)
            }
        }
    return visitor.visitU64(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeU128(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixU128(digits, 16u)
            }
        }
    return visitor.visitU128(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeI8(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixByte(digits, 16u)
            }
        }
    return visitor.visitI8(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeI16(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixShort(digits, 16u)
            }
        }
    return visitor.visitI16(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeI32(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixInt(digits, 16u)
            }
        }
    return visitor.visitI32(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeI64(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixLong(digits, 16u)
            }
        }
    return visitor.visitI64(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeI128(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val num =
        when (val matchVal = field.takeIf { it.startsWith("0x") }?.removePrefix("0x")) {
            null -> {
                field.parse()
            }
            else -> {
                val digits = matchVal
                rustFromStrRadixI128(digits, 16u)
            }
        }
    return visitor.visitI128(when (val tryResult = num.mapErr({ err -> this.error(Dek.ParseInt(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeF32(visitor: V): Result<Value, DeserializeError> {
    return visitor.visitF32(when (val tryResult = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }.parse().mapErr({ err -> this.error(Dek.ParseFloat(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeF64(visitor: V): Result<Value, DeserializeError> {
    return visitor.visitF64(when (val tryResult = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }.parse().mapErr({ err -> this.error(Dek.ParseFloat(err)) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) })
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeChar(visitor: V): Result<Value, DeserializeError> {
    val field = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    val len = field.chars().count()
    if (len != 1) {
        return Result.Err<Value, DeserializeError>(this.error(Dek.Message("expected single character but got $len characters in '$field'")))
    }
    return visitor.visitChar(field.chars().next()!!)
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeStr(visitor: V): Result<Value, DeserializeError> = this.nextField().andThen({ f -> visitor.visitBorrowedStr(f) })

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeString(visitor: V): Result<Value, DeserializeError> = this.nextField().andThen({ f -> visitor.visitStr(f) })

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeBytes(visitor: V): Result<Value, DeserializeError> = this.nextFieldBytes().andThen({ f -> visitor.visitBorrowedBytes(f) })

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeByteBuf(visitor: V): Result<Value, DeserializeError> = this.nextFieldBytes().andThen({ f -> visitor.visitByteBuf(f.toVec()) })

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeOption(visitor: V): Result<Value, DeserializeError> =
    run {
        val matchVal = this.peekField()
        when {
            matchVal == null -> visitor.visitNone()
            matchVal != null && matchVal.isEmpty() -> {
                this.nextField().expect("empty field")
                visitor.visitNone()
            }
            else -> visitor.visitSome(this)
        }
    }

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeUnit(visitor: V): Result<Value, DeserializeError> = visitor.visitUnit()

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeUnitStruct(name: String, visitor: V): Result<Value, DeserializeError> = visitor.visitUnit()

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeNewtypeStruct(name: String, visitor: V): Result<Value, DeserializeError> = visitor.visitNewtypeStruct(this)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeSeq(visitor: V): Result<Value, DeserializeError> = visitor.visitSeq(this)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeTuple(len: Int, visitor: V): Result<Value, DeserializeError> = visitor.visitSeq(this)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeTupleStruct(name: String, len: Int, visitor: V): Result<Value, DeserializeError> = visitor.visitSeq(this)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeMap(visitor: V): Result<Value, DeserializeError> =
    if (!this.hasHeaders()) {
        visitor.visitSeq(this)
    } else {
        visitor.visitMap(this)
    }

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeStruct(name: String, fields: List<String>, visitor: V): Result<Value, DeserializeError> =
    if (!this.hasHeaders()) {
        visitor.visitSeq(this)
    } else {
        visitor.visitMap(this)
    }

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeIdentifier(visitor: V): Result<Value, DeserializeError> = Result.Err<Value, DeserializeError>(this.error(Dek.Unsupported("deserialize_identifier".into())))

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeEnum(name: String, variants: List<String>, visitor: V): Result<Value, DeserializeError> = visitor.visitEnum(this)

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.deserializeIgnoredAny(visitor: V): Result<Value, DeserializeError> {
    // Read and drop the next field.
    // This code is reached, e.g., when trying to deserialize a header
    // that doesn't exist in the destination struct.
    when (val tryResult = this.nextFieldBytes()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value, DeserializeError>(tryResult.errValue()) }
    return visitor.visitUnit()
}

public fun <T : DeRecord, V : DeserializeSeed> DeRecordWrap<T>.variantSeed(seed: V): Result<Pair<Value, DeRecordWrap<T>>, DeserializeError> {
    val variantName = when (val tryResult = this.nextField()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<Value, DeRecordWrap<T>>, DeserializeError>(tryResult.errValue()) }
    return seed.deserialize(variantName.intoDeserializer()).map({ v -> Pair(v, this) })
}

public fun <T : DeRecord> DeRecordWrap<T>.unitVariant(): Result<Unit, DeserializeError> = Result.Ok<Unit, DeserializeError>(Unit)

public fun <T : DeRecord, U : DeserializeSeed> DeRecordWrap<T>.newtypeVariantSeed(seed: U): Result<Value, DeserializeError> {
    val unexp = Unexpected.UnitVariant
    return Result.Err<Value, DeserializeError>(DeserializeError.invalidType(unexp, "newtype variant"))
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.tupleVariant(len: Int, visitor: V): Result<Value, DeserializeError> {
    val unexp = Unexpected.UnitVariant
    return Result.Err<Value, DeserializeError>(DeserializeError.invalidType(unexp, "tuple variant"))
}

public fun <T : DeRecord, V : Visitor> DeRecordWrap<T>.structVariant(fields: List<String>, visitor: V): Result<Value, DeserializeError> {
    val unexp = Unexpected.UnitVariant
    return Result.Err<Value, DeserializeError>(DeserializeError.invalidType(unexp, "struct variant"))
}

public fun <T : DeRecord, U : DeserializeSeed> DeRecordWrap<T>.nextElementSeed(seed: U): Result<Value?, DeserializeError> =
    if (this.peekField() == null) {
        Result.Ok<Value?, DeserializeError>(null)
    } else {
        seed.deserialize(this).map({ it })
    }

public fun <T : DeRecord, K : DeserializeSeed> DeRecordWrap<T>.nextKeySeed(seed: K): Result<Value?, DeserializeError> {
    check(this.hasHeaders())
    val field1 =
        when (val matchVal = when (val tryResult = this.nextHeaderBytes()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Value?, DeserializeError>(tryResult.errValue()) }) {
            null -> { return Result.Ok<Value?, DeserializeError>(null) }
            else -> {
                val field = matchVal
                field
            }
        }
    return seed.deserialize(BorrowedBytesDeserializer.new(field1)).map({ it })
}

public fun <T : DeRecord, K : DeserializeSeed> DeRecordWrap<T>.nextValueSeed(seed: K): Result<Value, DeserializeError> = seed.deserialize(this)

/**
 * An Serde deserialization error.
 */
public open class DeserializeError(
    public var field: ULong?,
    public var kind: DeserializeErrorKind,
) : SerdeError, StdError {
    public open fun clone(): DeserializeError = DeserializeError(field, kind)

    public open fun description(): String = this.kind.description()

    public open fun fmt(f: StringBuilder) {
        when (val matchVal = this.field) {
            null -> {
                f.append("${this.kind}")
            }
            else -> {
                val field = matchVal
                f.append("field $field: ${this.kind}")
            }
        }
    }

    /**
     * Return the field index (starting at 0) of this error, if available.
     */
    public open fun field(): ULong? = this.field

    /**
     * Return the underlying error kind.
     */
    public open fun kind(): DeserializeErrorKind = this.kind

    public companion object {
        public fun <T> custom(msg: T): DeserializeError = DeserializeError(field = null, kind = Dek.Message(msg.toString()))
    }
}

/**
 * The type of a Serde deserialization error.
 */
public sealed class DeserializeErrorKind {
    /**
     * A generic Serde deserialization error.
     */
    public data class Message(public var value: String) : DeserializeErrorKind()
    /**
     * A generic Serde unsupported error.
     */
    public data class Unsupported(public var value: String) : DeserializeErrorKind()
    /**
     * This error occurs when a Rust type expects to decode another field
     * from a row, but no more fields exist.
     */
    public data object UnexpectedEndOfRow : DeserializeErrorKind()
    /**
     * This error occurs when UTF-8 validation on a field fails. UTF-8
     * validation is only performed when the Rust type requires it (e.g.,
     * a `String` or `String` type).
     */
    public data class InvalidUtf8(public var value: Utf8Error) : DeserializeErrorKind()
    /**
     * This error occurs when a boolean value fails to parse.
     */
    public data class ParseBool(public var value: ParseBoolError) : DeserializeErrorKind()
    /**
     * This error occurs when an integer value fails to parse.
     */
    public data class ParseInt(public var value: ParseIntError) : DeserializeErrorKind()
    /**
     * This error occurs when a float value fails to parse.
     */
    public data class ParseFloat(public var value: ParseFloatError) : DeserializeErrorKind()

    public fun rustEquals(other: DeserializeErrorKind): Boolean = this == other

    public open fun fmt(f: StringBuilder) {
        when (this) {
            is Message -> {
                val (msg) = this as Message
                f.append("$msg")
            }
            is Unsupported -> {
                val (which) = this as Unsupported
                f.append("unsupported deserializer method: $which")
            }
            UnexpectedEndOfRow -> f.append("${this.description()}")
            is InvalidUtf8 -> {
                val (err) = this as InvalidUtf8
                err.fmt(f)
            }
            is ParseBool -> {
                val (err1) = this as ParseBool
                err1.fmt(f)
            }
            is ParseInt -> {
                val (err2) = this as ParseInt
                err2.fmt(f)
            }
            is ParseFloat -> {
                val (err3) = this as ParseFloat
                err3.fmt(f)
            }
        }
    }

    public open fun description(): String =
        when (this) {
            is Message -> "deserialization error"
            is Unsupported -> "unsupported deserializer method"
            UnexpectedEndOfRow -> "expected field, but got end of row"
            is InvalidUtf8 -> {
                val (err) = this as InvalidUtf8
                err.description()
            }
            is ParseBool -> {
                val (err1) = this as ParseBool
                err1.description()
            }
            is ParseInt -> {
                val (err2) = this as ParseInt
                err2.description()
            }
            is ParseFloat -> {
                val (err3) = this as ParseFloat
                err3.description()
            }
        }
}

public fun tryPositiveInteger128(s: String): U128? = s.parse().ok()

public fun tryNegativeInteger128(s: String): I128? = s.parse().ok()

public fun tryPositiveInteger64(s: String): ULong? = (s.toULongOrNull()?.let { Result.Ok<ULong, String>(it) } ?: Result.Err<ULong, String>("failed to parse ULong")).ok()

public fun tryNegativeInteger64(s: String): Long? = (s.toLongOrNull()?.let { Result.Ok<Long, String>(it) } ?: Result.Err<Long, String>("failed to parse Long")).ok()

public fun tryFloat(s: String): Double? = (s.toDoubleOrNull()?.let { Result.Ok<Double, String>(it) } ?: Result.Err<Double, String>("failed to parse Double")).ok()

public fun tryPositiveInteger64Bytes(s: List<UByte>): ULong? = String.fromUtf8(s).ok()?.let({ s1 -> (s1.toULongOrNull()?.let { Result.Ok<ULong, String>(it) } ?: Result.Err<ULong, String>("failed to parse ULong")).ok() })

public fun tryNegativeInteger64Bytes(s: List<UByte>): Long? = String.fromUtf8(s).ok()?.let({ s1 -> (s1.toLongOrNull()?.let { Result.Ok<Long, String>(it) } ?: Result.Err<Long, String>("failed to parse Long")).ok() })

public fun tryPositiveInteger128Bytes(s: List<UByte>): U128? = String.fromUtf8(s).ok()?.let({ s1 -> s1.parse().ok() })

public fun tryNegativeInteger128Bytes(s: List<UByte>): I128? = String.fromUtf8(s).ok()?.let({ s1 -> s1.parse().ok() })

public fun tryFloatBytes(s: List<UByte>): Double? = String.fromUtf8(s).ok()?.let({ s1 -> (s1.toDoubleOrNull()?.let { Result.Ok<Double, String>(it) } ?: Result.Err<Double, String>("failed to parse Double")).ok() })
