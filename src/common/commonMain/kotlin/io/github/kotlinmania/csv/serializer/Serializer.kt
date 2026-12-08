// port-lint: source serializer.rs
package io.github.kotlinmania.csv.serializer

import io.github.kotlinmania.csv.error.Error
import io.github.kotlinmania.csv.error.ErrorKind
import io.github.kotlinmania.csv.writer.Writer
import io.github.kotlinmania.itoa.Buffer
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.ser.Serialize
import io.github.kotlinmania.serdecore.ser.SerializeMap
import io.github.kotlinmania.serdecore.ser.SerializeSeq
import io.github.kotlinmania.serdecore.ser.SerializeStruct
import io.github.kotlinmania.serdecore.ser.SerializeStructVariant
import io.github.kotlinmania.serdecore.ser.SerializeTuple
import io.github.kotlinmania.serdecore.ser.SerializeTupleStruct
import io.github.kotlinmania.serdecore.ser.SerializeTupleVariant
import io.github.kotlinmania.serdecore.ser.Serializer
import io.github.kotlinmania.serdecore.ser.Error as SerdeError

/**
 * Serialize the given value to the given writer, and return an error if
 * anything went wrong.
 */
public fun <S : Serialize, W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> serialize(wtr: Writer<W>, value: S): Result<Unit, Error> = value.serialize(SeRecord(wtr = wtr))

public open class SeRecord<W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> internal constructor(
    wtrCtorArg: Writer<W>,
) : Serializer, SerializeSeq, SerializeTuple, SerializeTupleStruct, SerializeTupleVariant, SerializeMap, SerializeStruct, SerializeStructVariant {
    public var wtr: Writer<W> = wtrCtorArg
        internal set

    public open fun serializeBool(v: Boolean): Result<Unit, Error> =
        if (v) {
            this.wtr.writeField("true")
        } else {
            this.wtr.writeField("false")
        }

    public open fun serializeI8(v: Byte): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeI16(v: Short): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeI32(v: Int): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeI64(v: Long): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeI128(v: I128): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeU8(v: UByte): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeU16(v: UShort): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeU32(v: UInt): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeU64(v: ULong): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeU128(v: U128): Result<Unit, Error> {
        val buffer = Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeF32(v: Float): Result<Unit, Error> {
        val buffer = io.github.kotlinmania.ryu.Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeF64(v: Double): Result<Unit, Error> {
        val buffer = io.github.kotlinmania.ryu.Buffer.new()
        return this.wtr.writeField(buffer.format(v))
    }

    public open fun serializeChar(v: Char): Result<Unit, Error> = this.wtr.writeField(v.encodeUtf8(MutableList(4) { 0 }))

    public open fun serializeStr(value: String): Result<Unit, Error> = this.wtr.writeField(value)

    public open fun serializeBytes(value: List<UByte>): Result<Unit, Error> = this.wtr.writeField(value)

    public open fun serializeNone(): Result<Unit, Error> = this.wtr.writeField(listOf())

    public open fun <T : Serialize> serializeSome(value: T): Result<Unit, Error> = value.serialize(this)

    public open fun serializeUnit(): Result<Unit, Error> = null.serialize(this)

    public open fun serializeUnitStruct(name: String): Result<Unit, Error> = this.wtr.writeField(name)

    public open fun serializeUnitVariant(name: String, variantIndex: UInt, variant: String): Result<Unit, Error> = this.wtr.writeField(variant)

    public open fun <T : Serialize> serializeNewtypeStruct(name: String, value: T): Result<Unit, Error> = value.serialize(this)

    public open fun <T : Serialize> serializeNewtypeVariant(name: String, variantIndex: UInt, variant: String, value: T): Result<Unit, Error> = value.serialize(this)

    public open fun serializeSeq(len: Int?): Result<SeRecord<W>, Error> = Result.Ok<SeRecord<W>, Error>(this)

    public open fun serializeTuple(len: Int): Result<SeRecord<W>, Error> = Result.Ok<SeRecord<W>, Error>(this)

    public open fun serializeTupleStruct(name: String, len: Int): Result<SeRecord<W>, Error> = Result.Ok<SeRecord<W>, Error>(this)

    public open fun serializeTupleVariant(name: String, variantIndex: UInt, variant: String, len: Int): Result<SeRecord<W>, Error> = Result.Err<SeRecord<W>, Error>(Error.custom("serializing enum tuple variants is not supported"))

    public open fun serializeMap(len: Int?): Result<SeRecord<W>, Error> {
        // The right behavior for serializing maps isn't clear.
        return Result.Err<SeRecord<W>, Error>(Error.custom("serializing maps is not supported, if you have a use case, please file an issue at https://github.com/BurntSushi/rust-csv"))
    }

    public open fun serializeStruct(name: String, len: Int): Result<SeRecord<W>, Error> = Result.Ok<SeRecord<W>, Error>(this)

    public open fun serializeStructVariant(name: String, variantIndex: UInt, variant: String, len: Int): Result<SeRecord<W>, Error> = Result.Err<SeRecord<W>, Error>(Error.custom("serializing enum struct variants is not supported"))

    public open fun <T : Serialize> serializeElement(value: T): Result<Unit, Error> = value.serialize(this)

    public open fun end(): Result<Unit, Error> = Result.Ok<Unit, Error>(Unit)

    public open fun <T : Serialize> serializeField(value: T): Result<Unit, Error> = value.serialize(this)

    public open fun <T : Serialize> serializeKey(key: T): Result<Unit, Error> {
        error("unreachable")
    }

    public open fun <T : Serialize> serializeValue(value: T): Result<Unit, Error> {
        error("unreachable")
    }

    public open fun <T : Serialize> serializeField(key: String, value: T): Result<Unit, Error> = value.serialize(this)

    public companion object {
        public operator fun <W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> invoke(
            wtr: Writer<W>,
        ): SeRecord<W> = SeRecord<W>(
            wtrCtorArg = wtr,
        )
    }
}

public fun <T> serdeErrorCustomError(msg: T): Error = Error.new(ErrorKind.Serialize(msg.toString()))

internal fun <T> errorScalarOutsideStruct(name: T): Error = Error.custom(RustAllocString.from("cannot serialize $name scalar outside struct when writing headers from structs"))

internal fun <T> errorContainerInsideStruct(name: T): Error = Error.custom(RustAllocString.from("cannot serialize $name container inside struct when writing headers from structs"))

/**
 * Write header names corresponding to the field names of the value (if the
 * value has field names).
 *
 * If the type to be serialized has field names (e.g. it's a struct), then
 * header names are written, and the `Ok` return value is `true`.
 *
 * If the type to be serialized doesn't have field names, then nothing is
 * written, and the `Ok` return value is `false`.
 */
public fun <S : Serialize, W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> serializeHeader(wtr: Writer<W>, value: S): Result<Boolean, Error> {
    val ser = SeHeader.new(wtr)
    return value.serialize(ser).map({ ser.wroteHeader() })
}

/**
 * State machine for `SeHeader`.
 *
 * This is a diagram of the transitions in the state machine. Note that only
 * some serialization events cause a state transition, and only for certain
 * states. For example, encountering a scalar causes a transition if the state
 * is `Write` or `EncounteredStructField`, but not if the state is
 * `ErrorIfWrite(err)` or `InStructField`.
 *
 * ```text
 *                              +-----+
 *                              |Write|
 *                              +-----+
 *                                 |
 *              /------------------+------------------\
 *              |                  |                  |
 *          encounter            finish           encounter
 *            scalar               |             struct field
 *              |                  |                  |
 *              v                  v                  v
 *     +-----------------+       Ok(())        +-------------+
 *     |ErrorIfWrite(err)|                     |InStructField|<--------\
 *     +-----------------+                     +-------------+         |
 *              |                                     |                |
 *       /------+------\            /-----------------+                |
 *       |             |            |                 |                |
 *   encounter       finish     encounter          finish          encounter
 *  struct field       |        container           field         struct field
 *       |             |            |                 |                |
 *       v             v            v                 v                |
 *   Err(err)       Ok(())        Err(_)   +----------------------+    |
 *                                         |EncounteredStructField|    |
 *                                         +----------------------+    |
 *                                                    |                |
 *                                         /----------+----------------/
 *                                         |          |
 *                                     encounter    finish
 *                                       scalar       |
 *                                         |          |
 *                                         v          v
 *                                       Err(_)    Ok(())
 * ```
 */
public sealed class HeaderState {
    /**
     * Start here. Headers need to be written if the type has field names.
     */
    public data object Write : HeaderState()
    /**
     * The serializer still has not encountered a struct field. If one is
     * encountered (headers need to be written), return the enclosed error.
     */
    public data class ErrorIfWrite(public var value: Error) : HeaderState()
    /**
     * The serializer encountered one or more struct fields (and wrote their
     * names).
     */
    public data object EncounteredStructField : HeaderState()
    /**
     * The serializer is currently in a struct field value.
     */
    public data object InStructField : HeaderState()
}

public open class SeHeader<W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> internal constructor(
    wtrCtorArg: Writer<W>,
    public var state: HeaderState,
) : Serializer, SerializeSeq, SerializeTuple, SerializeTupleStruct, SerializeTupleVariant, SerializeMap, SerializeStruct, SerializeStructVariant {
    public var wtr: Writer<W> = wtrCtorArg
        internal set

    public open fun wroteHeader(): Boolean =
        when (this.state) {
            HeaderState.Write -> false
            is HeaderState.ErrorIfWrite -> false
            HeaderState.EncounteredStructField, HeaderState.InStructField -> true
        }

    public open fun <T> handleScalar(name: T): Result<Unit, Error> =
        when (this.state) {
            HeaderState.Write -> {
                this.state = HeaderState.ErrorIfWrite(errorScalarOutsideStruct(name))
                Result.Ok<Unit, Error>(Unit)
            }
            is HeaderState.ErrorIfWrite -> Result.Ok<Unit, Error>(Unit)
            HeaderState.InStructField -> Result.Ok<Unit, Error>(Unit)
            HeaderState.EncounteredStructField -> Result.Err<Unit, Error>(errorScalarOutsideStruct(name))
        }

    public open fun <T> handleContainer(name: T): Result<SeHeader<W>, Error> =
        if (this.state == HeaderState.InStructField) {
            Result.Err<SeHeader<W>, Error>(errorContainerInsideStruct(name))
        } else {
            Result.Ok<SeHeader<W>, Error>(this)
        }

    public open fun serializeBool(v: Boolean): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeI8(v: Byte): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeI16(v: Short): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeI32(v: Int): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeI64(v: Long): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeI128(v: I128): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeU8(v: UByte): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeU16(v: UShort): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeU32(v: UInt): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeU64(v: ULong): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeU128(v: U128): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeF32(v: Float): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeF64(v: Double): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeChar(v: Char): Result<Unit, Error> = this.handleScalar(v)

    public open fun serializeStr(value: String): Result<Unit, Error> = this.handleScalar(value)

    public open fun serializeBytes(value: List<UByte>): Result<Unit, Error> = this.handleScalar("&[u8]")

    public open fun serializeNone(): Result<Unit, Error> = this.handleScalar("None")

    public open fun <T : Serialize> serializeSome(value: T): Result<Unit, Error> = this.handleScalar("Some(_)")

    public open fun serializeUnit(): Result<Unit, Error> = this.handleScalar("()")

    public open fun serializeUnitStruct(name: String): Result<Unit, Error> = this.handleScalar(name)

    public open fun serializeUnitVariant(name: String, variantIndex: UInt, variant: String): Result<Unit, Error> = this.handleScalar(RustAllocString.from("$name::$variant"))

    public open fun <T : Serialize> serializeNewtypeStruct(name: String, value: T): Result<Unit, Error> = this.handleScalar(RustAllocString.from("$name(_)"))

    public open fun <T : Serialize> serializeNewtypeVariant(name: String, variantIndex: UInt, variant: String, value: T): Result<Unit, Error> = this.handleScalar(RustAllocString.from("$name::$variant(_)"))

    public open fun serializeSeq(len: Int?): Result<SeHeader<W>, Error> = this.handleContainer("sequence")

    public open fun serializeTuple(len: Int): Result<SeHeader<W>, Error> = this.handleContainer("tuple")

    public open fun serializeTupleStruct(name: String, len: Int): Result<SeHeader<W>, Error> = this.handleContainer(name)

    public open fun serializeTupleVariant(name: String, variantIndex: UInt, variant: String, len: Int): Result<SeHeader<W>, Error> = Result.Err<SeHeader<W>, Error>(Error.custom("serializing enum tuple variants is not supported"))

    public open fun serializeMap(len: Int?): Result<SeHeader<W>, Error> {
        // The right behavior for serializing maps isn't clear.
        return Result.Err<SeHeader<W>, Error>(Error.custom("serializing maps is not supported, if you have a use case, please file an issue at https://github.com/BurntSushi/rust-csv"))
    }

    public open fun serializeStruct(name: String, len: Int): Result<SeHeader<W>, Error> = this.handleContainer(name)

    public open fun serializeStructVariant(name: String, variantIndex: UInt, variant: String, len: Int): Result<SeHeader<W>, Error> = Result.Err<SeHeader<W>, Error>(Error.custom("serializing enum struct variants is not supported"))

    public open fun <T : Serialize> serializeElement(value: T): Result<Unit, Error> = value.serialize(this)

    public open fun end(): Result<Unit, Error> = Result.Ok<Unit, Error>(Unit)

    public open fun <T : Serialize> serializeField(value: T): Result<Unit, Error> = value.serialize(this)

    public open fun <T : Serialize> serializeKey(key: T): Result<Unit, Error> {
        error("unreachable")
    }

    public open fun <T : Serialize> serializeValue(value: T): Result<Unit, Error> {
        error("unreachable")
    }

    public open fun <T : Serialize> serializeField(key: String, value: T): Result<Unit, Error> {
        // Grab old state and update state to `EncounteredStructField`.
        val oldState = (this.state).also { this.state = HeaderState.EncounteredStructField }
        if (oldState is HeaderState.ErrorIfWrite) {
            val (err) = oldState
            return Result.Err<Unit, Error>(err)
        }
        when (val tryResult = this.wtr.writeField(key)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        // Check that there aren't any containers in the value.
        this.state = HeaderState.InStructField
        when (val tryResult = value.serialize(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.state = HeaderState.EncounteredStructField
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object {
        public operator fun <W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> invoke(
            wtr: Writer<W>,
            state: HeaderState,
        ): SeHeader<W> = SeHeader<W>(
            wtrCtorArg = wtr,
            state = state,
        )

        public fun <W : io.github.kotlinmania.rustlang.core.io.write.Write<W>> new(wtr: Writer<W>): SeHeader<W> = SeHeader(wtr = wtr, state = HeaderState.Write)
    }
}
