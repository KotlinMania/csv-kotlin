# Immediate Actions - High-Value Files

Based on AST analysis, here are the concrete next steps.

## Summary

- **Files Present:** 8/11 (72.7%)
- **Function parity:** 367/555 matched (target 432) — 66.1%
- **Class/type parity:** 39/71 matched (target 63) — 54.9%
- **Combined symbol parity:** 406/626 matched (target 495) — 64.9%
- **Average inline-code cosine:** 0.15 (function body across 8 matched files)
- **Average documentation cosine:** 0.83 (doc text across 8 matched files)
- **Cheat-zeroed Files:** 2
- **Critical Issues:** 8 files with <0.60 function similarity
- **Needs Review:** 0 files with 0.60-0.84 function similarity
- **Excellent:** 0 files with >=0.85 function similarity

## Priority 1: Fix Incomplete High-Dependency Files

No incomplete high-dependency files detected.

## Priority 2: Port Missing High-Value Files

Critical missing files (>10 dependencies):

No missing high-value files detected.

## Detailed Work Items

Every matched file is listed below with function and type symbol parity.

### 1. string_record

- **Target:** `stringrecord.StringRecord`
- **Similarity:** 0.21
- **Dependents:** 1
- **Priority Score:** 1175207.9
- **Functions:** 33/47 matched (target 42)
- **Missing functions:** `eq`, `eq`, `from`, `from`, `from_iter`, `trim_front`, `trim_back`, `trim_both`, `trim_does_not_panic_on_empty_records_1`, `trim_does_not_panic_on_empty_records_2`, `trim_does_not_panic_on_empty_records_3`, `trim_whitespace_only`, `eq_field_boundaries`, `eq_record_len`
- **Types:** 2/5 matched (target 2)
- **Missing types:** `Output`, `IntoIter`, `Item`
- **Tests:** 0/9 matched

### 2. serializer

- **Target:** `serializer.Serializer`
- **Similarity:** 0.22
- **Dependents:** 0
- **Priority Score:** 685007.9
- **Functions:** 80/133 matched (target 83)
- **Missing functions:** `end`, `end`, `end`, `end`, `end`, `custom`, `serialize_element`, `end`, `serialize_element`, `end`, `serialize_field`, `end`, `serialize_field`, `end`, `end`, `serialize_field`, `end`, `serialize_field`, `end`, `serialize`, `serialize_header`, `serialize_err`, `serialize_header_err`, `bool`, `integer`, `integer_u128`, `integer_i128`, `float`, `float_nan`, `char`, `str`, `bytes`, `option`, `unit`, `struct_unit`, `struct_newtype`, `enum_units`, `enum_newtypes`, `seq`, `tuple`, `tuple_struct`, `tuple_variant`, `enum_struct_variant`, `struct_no_headers`, `struct_no_headers_128`, `struct_headers`, `struct_headers_nested`, `struct_headers_nested_seq`, `struct_headers_inside_tuple`, `struct_headers_inside_tuple_scalar_before`, `struct_headers_inside_tuple_scalar_after`, `struct_headers_inside_seq`, `struct_headers_inside_nested_tuple_seq`
- **Types:** 3/17 matched (target 7)
- **Missing types:** `Ok`, `Error`, `SerializeSeq`, `SerializeTuple`, `SerializeTupleStruct`, `SerializeTupleVariant`, `SerializeMap`, `SerializeStruct`, `SerializeStructVariant`, `Foo`, `Wat`, `Nested`, `Bar`, `Baz`
- **Tests:** 0/34 matched
- **Lint issues:** 4

### 3. deserializer

- **Target:** `deserializer.Deserializer`
- **Similarity:** 0.18
- **Dependents:** 0
- **Priority Score:** 492608.2
- **Functions:** 72/111 matched (target 86)
- **Missing functions:** `de`, `de_headers`, `b`, `with_header`, `with_header_unknown`, `with_header_missing`, `with_header_missing_ok`, `with_header_no_fields`, `with_header_empty`, `with_header_empty_ok`, `without_header`, `no_fields`, `one_field`, `one_field_128`, `two_fields`, `two_fields_too_many`, `two_fields_too_few`, `one_char`, `no_chars`, `too_many_chars`, `simple_seq`, `simple_hex_seq`, `mixed_hex_seq`, `bad_hex_seq`, `seq_in_struct`, `seq_in_struct_tail`, `map_headers`, `map_no_headers`, `bytes`, `adjacent_fixed_arrays`, `enum_label_simple_tagged`, `enum_untagged`, `option_empty_field`, `option_invalid_field`, `borrowed`, `borrowed_map`, `borrowed_map_bytes`, `flatten`, `partially_invalid_utf8`
- **Types:** 6/15 matched (target 13)
- **Missing types:** `Error`, `Variant`, `Foo`, `Bar`, `Row`, `Label`, `Boolish`, `Input`, `Properties`
- **Tests:** 0/39 matched

### 4. byte_record

- **Target:** `byterecord.ByteRecord`
- **Similarity:** 0.21
- **Dependents:** 0
- **Priority Score:** 359307.9
- **Functions:** 53/85 matched (target 66)
- **Missing functions:** `eq`, `eq`, `from`, `from`, `from_iter`, `b`, `record_1`, `record_2`, `empty_record`, `trim_whitespace_only`, `trim_front`, `trim_back`, `trim_both`, `trim_does_not_panic_on_empty_records_1`, `trim_does_not_panic_on_empty_records_2`, `trim_does_not_panic_on_empty_records_3`, `empty_field_1`, `empty_field_2`, `empty_surround_1`, `empty_surround_2`, `utf8_error_1`, `utf8_error_2`, `utf8_error_3`, `utf8_error_4`, `utf8_error_5`, `utf8_error_6`, `utf8_clear_ok`, `iter`, `iter_reverse`, `iter_forward_and_reverse`, `eq_field_boundaries`, `eq_record_len`
- **Types:** 5/8 matched (target 5)
- **Missing types:** `Output`, `IntoIter`, `Item`
- **Tests:** 0/27 matched

### 5. reader

- **Target:** `reader.Reader [ZERO]`
- **Similarity:** 0.00
- **Dependents:** 0
- **Priority Score:** 270710.0
- **Functions:** 70/95 matched (target 81)
- **Missing functions:** `b`, `s`, `newpos`, `read_byte_record`, `read_trimmed_records_and_headers`, `read_trimmed_header`, `read_trimed_header_invalid_utf8`, `read_trimmed_records`, `read_trimmed_records_without_headers`, `read_record_unequal_fails`, `read_record_unequal_ok`, `read_record_unequal_continue`, `read_record_headers`, `read_record_headers_invalid_utf8`, `read_record_no_headers_before`, `read_record_no_headers_after`, `seek`, `seek_headers_after`, `seek_headers_before_after`, `seek_headers_no_actual_seek`, `positions_no_headers`, `positions_headers`, `headers_on_empty_data`, `no_headers_on_empty_data`, `no_headers_on_empty_data_after_headers`
- **Types:** 11/12 matched (target 14)
- **Missing types:** `Item`
- **Tests:** 0/25 matched

### 6. writer

- **Target:** `writer.Writer [ZERO]`
- **Similarity:** 0.00
- **Dependents:** 0
- **Priority Score:** 256410.0
- **Functions:** 34/57 matched (target 45)
- **Missing functions:** `write_field`, `wtr_as_string`, `one_record`, `one_string_record`, `one_byte_record`, `raw_one_byte_record`, `one_empty_record`, `raw_one_empty_record`, `two_empty_records`, `raw_two_empty_records`, `unequal_records_bad`, `raw_unequal_records_bad`, `unequal_records_ok`, `raw_unequal_records_ok`, `full_buffer_should_not_flush_underlying`, `into_string`, `write`, `flush`, `serialize_with_headers`, `serialize_no_headers`, `serialize_no_headers_128`, `serialize_tuple`, `comment_char_is_automatically_quoted`
- **Types:** 5/7 matched (target 9)
- **Missing types:** `MarkWriteAndFlush`, `Row`
- **Tests:** 0/22 matched

### 7. error

- **Target:** `error.Error`
- **Similarity:** 0.18
- **Dependents:** 0
- **Priority Score:** 23008.2
- **Functions:** 22/24 matched (target 26)
- **Missing functions:** `from`, `fmt`
- **Types:** 6/6 matched (target 12)
- **Missing types:** _none_

### 8. debug

- **Target:** `debug.Debug`
- **Similarity:** 0.21
- **Dependents:** 0
- **Priority Score:** 407.9
- **Functions:** 3/3 matched
- **Missing functions:** _none_
- **Types:** 1/1 matched
- **Missing types:** _none_

## Success Criteria

For each file to be considered "complete":
- **Similarity ≥ 0.85** (Excellent threshold)
- All public APIs ported
- All tests ported
- Documentation ported
- port-lint header present

## Reexport / Wiring Modules

These files match `reexport_modules` patterns in `.ast_distance_config.json`. They are filtered out of
normal priority and missing-file ladders because they are wiring
modules, not direct logic ports. Consult them for call-site routing;
do not treat them as the next implementation target by default.

### Missing

| Source | Expected target | Deps | Source path | Expected path |
|--------|-----------------|------|-------------|---------------|
| `lib` | `Lib` | 0 | `lib.rs` | `Lib.kt` |

