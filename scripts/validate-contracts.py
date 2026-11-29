#!/usr/bin/env python3
"""Zero-dependency contract validator for EV_PnC_Consent_contracts (Python 3 stdlib only).

Validates:
  - OpenAPI 3.1.0 specification (`openapi/consent-v1.yaml`)
  - AsyncAPI 3.0.0 specification (`asyncapi/roaming-consent-events-v1.yaml`)
  - JSON Schema Draft 2020-12 files (`schemas/*.schema.json`)
  - Cross-contract consistency across OpenAPI, AsyncAPI, and JSON Schemas
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import re
import sys
import urllib.parse
import uuid
from pathlib import Path
from typing import Any


DRAFT_2020_12 = "https://json-schema.org/draft/2020-12/schema"
GENESIS_PREV_HASH = "0" * 64
PII_KEY_TOKENS = {
    "vin",
    "plate",
    "tckn",
    "vkn",
    "national",
    "phone",
    "msisdn",
    "mobile",
    "gsm",
    "email",
    "name",
    "address",
    "pan",
    "iban",
}


class YamlParseError(ValueError):
    """Raised when a YAML contract fails structural or syntax parsing."""


class _Line:
    __slots__ = ("lineno", "indent", "raw", "text")

    def __init__(self, lineno: int, indent: int, raw: str, text: str) -> None:
        self.lineno = lineno
        self.indent = indent
        self.raw = raw
        self.text = text


def _strip_inline_comment(line: str, lineno: int) -> str:
    """Strip YAML comments outside single/double quotes (only `#` at start or after whitespace)."""
    in_single = False
    in_double = False
    escaped = False
    for idx, ch in enumerate(line):
        if in_double:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_double = False
        elif in_single:
            if ch == "'":
                # YAML single-quote escape is ''
                if idx + 1 < len(line) and line[idx + 1] == "'":
                    continue
                if idx > 0 and line[idx - 1] == "'" and (idx < 2 or line[idx - 2] != "'"):
                    continue
                in_single = False
        else:
            if ch == "'":
                in_single = True
            elif ch == '"':
                in_double = True
            elif ch == "#" and (idx == 0 or line[idx - 1] in (" ", "\t")):
                return line[:idx].rstrip()
    if in_single or in_double:
        # Allow multiline flow or unclosed check handled later if needed
        return line.rstrip()
    return line.rstrip()


def _parse_single_quoted(text: str, lineno: int) -> str:
    if len(text) < 2 or not (text.startswith("'") and text.endswith("'")):
        raise YamlParseError(f"Line {lineno}: unterminated single-quoted scalar")
    return text[1:-1].replace("''", "'")


def _parse_double_quoted(text: str, lineno: int) -> str:
    if len(text) < 2 or not (text.startswith('"') and text.endswith('"')):
        raise YamlParseError(f"Line {lineno}: unterminated double-quoted scalar")
    try:
        return json.loads(text)
    except json.JSONDecodeError as exc:
        raise YamlParseError(f"Line {lineno}: invalid double-quoted string: {exc}") from exc


def _parse_plain_scalar(text: str) -> Any:
    if text in ("null", "Null", "NULL", "~", ""):
        return None
    if text in ("true", "True", "TRUE"):
        return True
    if text in ("false", "False", "FALSE"):
        return False
    if re.fullmatch(r"-?(?:0|[1-9][0-9]*)", text):
        return int(text)
    if re.fullmatch(r"-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?", text) and (
        "." in text or "e" in text or "E" in text
    ):
        return float(text)
    return text


def _split_flow_items(inner: str, lineno: int) -> list[str]:
    items: list[str] = []
    buf: list[str] = []
    depth_sq = 0
    depth_cur = 0
    in_single = False
    in_double = False
    escaped = False
    i = 0
    while i < len(inner):
        ch = inner[i]
        if in_double:
            buf.append(ch)
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_double = False
        elif in_single:
            buf.append(ch)
            if ch == "'":
                if i + 1 < len(inner) and inner[i + 1] == "'":
                    buf.append("'")
                    i += 1
                else:
                    in_single = False
        else:
            if ch == "'":
                in_single = True
                buf.append(ch)
            elif ch == '"':
                in_double = True
                buf.append(ch)
            elif ch == "[":
                depth_sq += 1
                buf.append(ch)
            elif ch == "]":
                depth_sq -= 1
                buf.append(ch)
            elif ch == "{":
                depth_cur += 1
                buf.append(ch)
            elif ch == "}":
                depth_cur -= 1
                buf.append(ch)
            elif ch == "," and depth_sq == 0 and depth_cur == 0:
                part = "".join(buf).strip()
                if part:
                    items.append(part)
                buf = []
                i += 1
                continue
            else:
                buf.append(ch)
        i += 1
    if in_single or in_double or depth_sq != 0 or depth_cur != 0:
        raise YamlParseError(f"Line {lineno}: malformed flow collection: {inner}")
    tail = "".join(buf).strip()
    if tail:
        items.append(tail)
    return items


def _find_mapping_colon(text: str) -> int:
    """Find index of `:` separating mapping key and value outside quotes/flow collections."""
    in_single = False
    in_double = False
    escaped = False
    depth_sq = 0
    depth_cur = 0
    i = 0
    while i < len(text):
        ch = text[i]
        if in_double:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_double = False
        elif in_single:
            if ch == "'":
                if i + 1 < len(text) and text[i + 1] == "'":
                    i += 2
                    continue
                in_single = False
        else:
            if ch == "'":
                in_single = True
            elif ch == '"':
                in_double = True
            elif ch == "[":
                depth_sq += 1
            elif ch == "]":
                depth_sq -= 1
            elif ch == "{":
                depth_cur += 1
            elif ch == "}":
                depth_cur -= 1
            elif ch == ":" and depth_sq == 0 and depth_cur == 0:
                if i + 1 == len(text) or text[i + 1] in (" ", "\t"):
                    return i
        i += 1
    return -1


def _parse_scalar_or_flow(text: str, lineno: int) -> Any:
    s = text.strip()
    if not s:
        return None
    if s.startswith("'") and s.endswith("'") and len(s) >= 2:
        return _parse_single_quoted(s, lineno)
    if s.startswith('"') and s.endswith('"') and len(s) >= 2:
        return _parse_double_quoted(s, lineno)
    if s.startswith("[") and s.endswith("]"):
        inner = s[1:-1].strip()
        if not inner:
            return []
        return [_parse_scalar_or_flow(part, lineno) for part in _split_flow_items(inner, lineno)]
    if s.startswith("{") and s.endswith("}"):
        inner = s[1:-1].strip()
        if not inner:
            return {}
        out: dict[str, Any] = {}
        for part in _split_flow_items(inner, lineno):
            colon_idx = _find_mapping_colon(part)
            if colon_idx < 0:
                raise YamlParseError(f"Line {lineno}: invalid flow mapping entry '{part}'")
            k_raw = part[:colon_idx].strip()
            v_raw = part[colon_idx + 1 :].strip()
            key = str(_parse_scalar_or_flow(k_raw, lineno))
            if key in out:
                raise YamlParseError(f"Line {lineno}: duplicate mapping key '{key}'")
            out[key] = _parse_scalar_or_flow(v_raw, lineno)
        return out
    return _parse_plain_scalar(s)


def _preprocess_yaml_lines(text: str) -> list[_Line]:
    raw_lines = text.splitlines()
    out: list[_Line] = []
    i = 0
    while i < len(raw_lines):
        raw = raw_lines[i]
        lineno = i + 1
        if not raw.strip() or raw.lstrip().startswith("#"):
            i += 1
            continue
        leading = len(raw) - len(raw.lstrip(" \t"))
        if "\t" in raw[:leading]:
            raise YamlParseError(f"Line {lineno}: tab indentation is forbidden in YAML")
        if raw.strip() in ("---", "..."):
            i += 1
            continue
        cleaned = _strip_inline_comment(raw, lineno)
        if not cleaned.strip():
            i += 1
            continue
        # Join multiline flow collections if brackets/braces are unbalanced
        text_part = cleaned[leading:]
        out.append(_Line(lineno=lineno, indent=leading, raw=raw, text=text_part))
        i += 1
    return out


def _consume_block_scalar(
    raw_lines: list[str], start_raw_idx: int, parent_indent: int, header: str, lineno: int
) -> tuple[str, int]:
    """Read a literal (`|`) or folded (`>`) YAML block scalar directly from raw lines."""
    style = header[0]
    rest = header[1:]
    chomp = "clip"
    explicit_indent: int | None = None
    for ch in rest:
        if ch == "-":
            chomp = "strip"
        elif ch == "+":
            chomp = "keep"
        elif ch.isdigit():
            explicit_indent = int(ch)
        else:
            raise YamlParseError(f"Line {lineno}: unsupported block scalar header '{header}'")

    content_lines: list[str] = []
    block_indent: int | None = (
        parent_indent + explicit_indent if explicit_indent is not None else None
    )
    idx = start_raw_idx
    while idx < len(raw_lines):
        line = raw_lines[idx]
        if not line.strip():
            content_lines.append("")
            idx += 1
            continue
        indent = len(line) - len(line.lstrip(" "))
        if "\t" in line[:indent]:
            raise YamlParseError(f"Line {idx + 1}: tab indentation in block scalar")
        if block_indent is None:
            if indent <= parent_indent:
                break
            block_indent = indent
        elif indent < block_indent:
            break
        content_lines.append(line[block_indent:])
        idx += 1

    # Strip trailing empty lines per chomping rule
    trailing_blanks = 0
    while content_lines and content_lines[-1] == "":
        content_lines.pop()
        trailing_blanks += 1

    if style == "|":
        joined = "\n".join(content_lines)
    else:
        # Folded scalar: single newlines between non-empty lines fold to spaces;
        # blank lines become paragraph breaks.
        paragraphs: list[str] = []
        buf: list[str] = []
        for cline in content_lines:
            if cline == "":
                if buf:
                    paragraphs.append(" ".join(buf))
                    buf = []
                paragraphs.append("")
            else:
                buf.append(cline)
        if buf:
            paragraphs.append(" ".join(buf))
        joined = "\n".join(paragraphs)

    if chomp == "strip":
        return joined, idx
    if chomp == "clip":
        return (joined + "\n") if joined or content_lines else "", idx
    # keep
    return joined + ("\n" * (trailing_blanks + (1 if joined else 0))), idx


def parse_yaml(text: str) -> Any:
    """Parse YAML 1.2 contracts cleanly using Python stdlib only."""
    raw_lines = text.splitlines()
    # Map line index (0-based) to raw text so block scalars read exact whitespace.
    preprocessed = _preprocess_yaml_lines(text)
    if not preprocessed:
        return None

    # Build quick lookup from lineno -> raw_lines index
    def next_line_after_raw(raw_end_idx: int, pos: int) -> int:
        target_lineno = raw_end_idx + 1
        while pos < len(preprocessed) and preprocessed[pos].lineno <= target_lineno:
            pos += 1
        return pos

    def parse_node(pos: int, min_indent: int) -> tuple[Any, int]:
        if pos >= len(preprocessed):
            return None, pos
        line = preprocessed[pos]
        if line.indent < min_indent:
            return None, pos
        if line.text == "-" or line.text.startswith("- "):
            return parse_sequence(pos, line.indent)
        if _find_mapping_colon(line.text) >= 0:
            return parse_mapping(pos, line.indent)
        val = _parse_scalar_or_flow(line.text, line.lineno)
        return val, pos + 1

    def parse_sequence(pos: int, seq_indent: int) -> tuple[list[Any], int]:
        result: list[Any] = []
        while pos < len(preprocessed):
            line = preprocessed[pos]
            if line.indent < seq_indent:
                break
            if line.indent > seq_indent:
                raise YamlParseError(
                    f"Line {line.lineno}: unexpected indentation {line.indent} in sequence (expected {seq_indent})"
                )
            if not (line.text == "-" or line.text.startswith("- ")):
                break

            rest = "" if line.text == "-" else line.text[2:].lstrip()
            if not rest:
                # Nested block node on subsequent lines
                if pos + 1 < len(preprocessed) and preprocessed[pos + 1].indent > seq_indent:
                    item, pos = parse_node(pos + 1, seq_indent + 1)
                    result.append(item)
                else:
                    result.append(None)
                    pos += 1
                continue

            if rest in ("|", "|-", "|+", ">", ">-", ">+"):
                block_text, raw_end = _consume_block_scalar(
                    raw_lines, line.lineno, seq_indent, rest, line.lineno
                )
                result.append(block_text)
                pos = next_line_after_raw(raw_end - 1, pos + 1)
                continue

            # Compact mapping inside sequence item: `- key: val`
            colon_idx = _find_mapping_colon(rest)
            if colon_idx >= 0 and not (rest.startswith("{") or rest.startswith("[")):
                item_indent = seq_indent + (len(line.text) - len(rest))
                # Build synthetic mapping starting with rest and continuing lines with indent >= item_indent
                synthetic_line = _Line(line.lineno, item_indent, line.raw, rest)
                orig_pos = pos
                preprocessed[orig_pos] = synthetic_line
                try:
                    mapping_val, pos = parse_mapping(pos, item_indent)
                finally:
                    preprocessed[orig_pos] = line
                result.append(mapping_val)
                continue

            result.append(_parse_scalar_or_flow(rest, line.lineno))
            pos += 1
        return result, pos

    def parse_mapping(pos: int, map_indent: int) -> tuple[dict[str, Any], int]:
        result: dict[str, Any] = {}
        while pos < len(preprocessed):
            line = preprocessed[pos]
            if line.indent < map_indent:
                break
            if line.indent > map_indent:
                raise YamlParseError(
                    f"Line {line.lineno}: unexpected indentation {line.indent} in mapping (expected {map_indent})"
                )
            if line.text == "-" or line.text.startswith("- "):
                break
            colon_idx = _find_mapping_colon(line.text)
            if colon_idx < 0:
                raise YamlParseError(f"Line {line.lineno}: expected mapping entry, got '{line.text}'")
            k_raw = line.text[:colon_idx].strip()
            v_raw = line.text[colon_idx + 1 :].strip()
            key_parsed = _parse_scalar_or_flow(k_raw, line.lineno)
            key = str(key_parsed)
            if key in result:
                raise YamlParseError(f"Line {line.lineno}: duplicate mapping key '{key}'")

            if v_raw in ("|", "|-", "|+", ">", ">-", ">+"):
                block_text, raw_end = _consume_block_scalar(
                    raw_lines, line.lineno, map_indent, v_raw, line.lineno
                )
                result[key] = block_text
                pos = next_line_after_raw(raw_end - 1, pos + 1)
                continue

            if not v_raw:
                if pos + 1 < len(preprocessed):
                    nxt = preprocessed[pos + 1]
                    # Sequence values in YAML may share the mapping key indent or be indented further
                    if nxt.indent > map_indent or (
                        nxt.indent == map_indent and (nxt.text == "-" or nxt.text.startswith("- "))
                    ):
                        val, pos = parse_node(pos + 1, nxt.indent)
                        result[key] = val
                        continue
                result[key] = None
                pos += 1
                continue

            result[key] = _parse_scalar_or_flow(v_raw, line.lineno)
            pos += 1
        return result, pos

    parsed, final_pos = parse_node(0, 0)
    if final_pos < len(preprocessed):
        extra = preprocessed[final_pos]
        raise YamlParseError(f"Line {extra.lineno}: trailing unparsed content '{extra.text}'")
    return parsed


def load_yaml_file(path: Path) -> Any:
    try:
        return parse_yaml(path.read_text(encoding="utf-8"))
    except YamlParseError:
        raise
    except OSError as exc:
        raise YamlParseError(f"Unable to read {path}: {exc}") from exc


def resolve_json_pointer(doc: Any, ref: str) -> Any:
    if not ref.startswith("#"):
        raise KeyError(f"External or non-fragment $ref is unsupported in local check: {ref}")
    if ref in ("#", "#/"):
        return doc
    parts = ref[2:].split("/") if ref.startswith("#/") else ref[1:].split("/")
    cur = doc
    for raw_part in parts:
        token = raw_part.replace("~1", "/").replace("~0", "~")
        if isinstance(cur, dict):
            if token not in cur:
                raise KeyError(f"Dangling $ref '{ref}': missing key '{token}'")
            cur = cur[token]
        elif isinstance(cur, list):
            try:
                idx = int(token)
            except ValueError as exc:
                raise KeyError(f"Dangling $ref '{ref}': invalid list index '{token}'") from exc
            if idx < 0 or idx >= len(cur):
                raise KeyError(f"Dangling $ref '{ref}': index out of range {idx}")
            cur = cur[idx]
        else:
            raise KeyError(f"Dangling $ref '{ref}': cannot traverse scalar at '{token}'")
    return cur


def collect_refs(obj: Any, path: str = "$") -> list[tuple[str, str]]:
    refs: list[tuple[str, str]] = []
    if isinstance(obj, dict):
        if "$ref" in obj and isinstance(obj["$ref"], str):
            refs.append((path, obj["$ref"]))
        for k, v in obj.items():
            refs.extend(collect_refs(v, f"{path}.{k}"))
    elif isinstance(obj, list):
        for idx, item in enumerate(obj):
            refs.extend(collect_refs(item, f"{path}[{idx}]"))
    return refs


def collect_patterns(obj: Any, path: str = "$") -> list[tuple[str, str]]:
    patterns: list[tuple[str, str]] = []
    if isinstance(obj, dict):
        if "pattern" in obj and isinstance(obj["pattern"], str):
            patterns.append((path, obj["pattern"]))
        for k, v in obj.items():
            patterns.extend(collect_patterns(v, f"{path}.{k}"))
    elif isinstance(obj, list):
        for idx, item in enumerate(obj):
            patterns.extend(collect_patterns(item, f"{path}[{idx}]"))
    return patterns


def _matches_json_type(value: Any, json_type: str) -> bool:
    if json_type == "null":
        return value is None
    if json_type == "boolean":
        return isinstance(value, bool)
    if json_type == "integer":
        return isinstance(value, int) and not isinstance(value, bool)
    if json_type == "number":
        return isinstance(value, (int, float)) and not isinstance(value, bool)
    if json_type == "string":
        return isinstance(value, str)
    if json_type == "array":
        return isinstance(value, list)
    if json_type == "object":
        return isinstance(value, dict)
    return False


def _validate_format(value: str, fmt: str) -> bool:
    if fmt == "uuid":
        try:
            parsed = uuid.UUID(value)
            return str(parsed) == value.lower()
        except ValueError:
            return False
    if fmt == "date-time":
        if "T" not in value and "t" not in value:
            return False
        candidate = value[:-1] + "+00:00" if value.endswith("Z") else value
        try:
            parsed = dt.datetime.fromisoformat(candidate)
            return parsed.tzinfo is not None
        except ValueError:
            return False
    if fmt == "date":
        if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", value):
            return False
        try:
            dt.date.fromisoformat(value)
            return True
        except ValueError:
            return False
    if fmt == "uri":
        parts = urllib.parse.urlsplit(value)
        if not parts.scheme:
            return False
        if parts.scheme == "urn":
            return bool(parts.path)
        return bool(parts.netloc)
    if fmt == "email":
        return bool(re.fullmatch(r"[^@\s]+@[^@\s]+\.[^@\s]+", value))
    return True


def validate_instance(
    instance: Any,
    schema: Any,
    root_schema: dict[str, Any] | None = None,
    path: str = "$",
    _active_refs: tuple[str, ...] = (),
) -> list[str]:
    """Validate a JSON instance against a JSON Schema Draft 2020-12 schema."""
    if root_schema is None and isinstance(schema, dict):
        root_schema = schema
    if isinstance(schema, bool):
        return [] if schema else [f"{path}: rejected by boolean schema false"]
    if not isinstance(schema, dict):
        return [f"{path}: invalid schema node {type(schema).__name__}"]

    errors: list[str] = []

    if "$ref" in schema:
        ref = schema["$ref"]
        if ref in _active_refs:
            return [f"{path}: cyclic $ref {ref}"]
        try:
            target = resolve_json_pointer(root_schema, ref)
        except KeyError as exc:
            return [f"{path}: {exc}"]
        errors.extend(
            validate_instance(instance, target, root_schema, path, _active_refs + (ref,))
        )

    if "type" in schema:
        expected_types = schema["type"] if isinstance(schema["type"], list) else [schema["type"]]
        if not any(_matches_json_type(instance, t) for t in expected_types):
            errors.append(
                f"{path}: expected type {expected_types}, got {type(instance).__name__}"
            )
            return errors

    if "const" in schema:
        if instance != schema["const"] or (
            isinstance(instance, bool) != isinstance(schema["const"], bool)
        ):
            errors.append(f"{path}: expected const {schema['const']!r}, got {instance!r}")

    if "enum" in schema:
        matched = any(
            instance == cand and (isinstance(instance, bool) == isinstance(cand, bool))
            for cand in schema["enum"]
        )
        if not matched:
            errors.append(f"{path}: value {instance!r} not in enum {schema['enum']!r}")

    if "allOf" in schema:
        for idx, sub in enumerate(schema["allOf"]):
            errors.extend(
                validate_instance(instance, sub, root_schema, f"{path}<allOf[{idx}]>", _active_refs)
            )

    if "anyOf" in schema:
        sub_errors = [
            validate_instance(instance, sub, root_schema, path, _active_refs)
            for sub in schema["anyOf"]
        ]
        if all(sub_errors):
            errors.append(f"{path}: failed all anyOf branches")

    if "oneOf" in schema:
        passing = sum(
            1
            for sub in schema["oneOf"]
            if not validate_instance(instance, sub, root_schema, path, _active_refs)
        )
        if passing != 1:
            errors.append(f"{path}: expected exactly 1 oneOf match, got {passing}")

    if "not" in schema:
        if not validate_instance(instance, schema["not"], root_schema, path, _active_refs):
            errors.append(f"{path}: matched forbidden 'not' schema")

    if "if" in schema:
        if_errs = validate_instance(instance, schema["if"], root_schema, path, _active_refs)
        if not if_errs:
            if "then" in schema:
                errors.extend(
                    validate_instance(instance, schema["then"], root_schema, path, _active_refs)
                )
        elif "else" in schema:
            errors.extend(
                validate_instance(instance, schema["else"], root_schema, path, _active_refs)
            )

    if isinstance(instance, str):
        if "minLength" in schema and len(instance) < schema["minLength"]:
            errors.append(f"{path}: length {len(instance)} < minLength {schema['minLength']}")
        if "maxLength" in schema and len(instance) > schema["maxLength"]:
            errors.append(f"{path}: length {len(instance)} > maxLength {schema['maxLength']}")
        if "pattern" in schema and not re.search(schema["pattern"], instance):
            errors.append(f"{path}: '{instance}' does not match pattern '{schema['pattern']}'")
        if "format" in schema and not _validate_format(instance, schema["format"]):
            errors.append(f"{path}: '{instance}' is not valid format '{schema['format']}'")

    if isinstance(instance, (int, float)) and not isinstance(instance, bool):
        if "minimum" in schema and instance < schema["minimum"]:
            errors.append(f"{path}: {instance} < minimum {schema['minimum']}")
        if "maximum" in schema and instance > schema["maximum"]:
            errors.append(f"{path}: {instance} > maximum {schema['maximum']}")
        if "exclusiveMinimum" in schema and instance <= schema["exclusiveMinimum"]:
            errors.append(f"{path}: {instance} <= exclusiveMinimum {schema['exclusiveMinimum']}")
        if "exclusiveMaximum" in schema and instance >= schema["exclusiveMaximum"]:
            errors.append(f"{path}: {instance} >= exclusiveMaximum {schema['exclusiveMaximum']}")
        if "multipleOf" in schema and instance % schema["multipleOf"] != 0:
            errors.append(f"{path}: {instance} not multipleOf {schema['multipleOf']}")

    if isinstance(instance, list):
        if "minItems" in schema and len(instance) < schema["minItems"]:
            errors.append(f"{path}: array length {len(instance)} < minItems {schema['minItems']}")
        if "maxItems" in schema and len(instance) > schema["maxItems"]:
            errors.append(f"{path}: array length {len(instance)} > maxItems {schema['maxItems']}")
        if schema.get("uniqueItems"):
            seen_items = {json.dumps(item, sort_keys=True) for item in instance}
            if len(seen_items) != len(instance):
                errors.append(f"{path}: array items are not unique")
        prefix_items = schema.get("prefixItems", [])
        for idx, item in enumerate(instance):
            if idx < len(prefix_items):
                errors.extend(
                    validate_instance(
                        item, prefix_items[idx], root_schema, f"{path}[{idx}]", _active_refs
                    )
                )
            elif "items" in schema:
                errors.extend(
                    validate_instance(
                        item, schema["items"], root_schema, f"{path}[{idx}]", _active_refs
                    )
                )

    if isinstance(instance, dict):
        for req_key in schema.get("required", []):
            if req_key not in instance:
                errors.append(f"{path}: missing required property '{req_key}'")
        if "minProperties" in schema and len(instance) < schema["minProperties"]:
            errors.append(
                f"{path}: property count {len(instance)} < minProperties {schema['minProperties']}"
            )
        if "maxProperties" in schema and len(instance) > schema["maxProperties"]:
            errors.append(
                f"{path}: property count {len(instance)} > maxProperties {schema['maxProperties']}"
            )
        props = schema.get("properties", {})
        add_props = schema.get("additionalProperties", True)
        for k, v in instance.items():
            if k in props:
                errors.extend(
                    validate_instance(v, props[k], root_schema, f"{path}.{k}", _active_refs)
                )
            elif add_props is False:
                errors.append(f"{path}: unexpected additional property '{k}'")
            elif isinstance(add_props, dict):
                errors.extend(
                    validate_instance(v, add_props, root_schema, f"{path}.{k}", _active_refs)
                )

    return errors


def _split_identifier_words(identifier: str) -> set[str]:
    return {w.lower() for w in re.findall(r"[A-Z]?[a-z0-9]+|[A-Z]+(?![a-z])", identifier)}


def validate_json_schemas(schemas_dir: Path) -> tuple[dict[str, dict[str, Any]], list[str]]:
    expected_files = (
        "consent-receipt.schema.json",
        "decision.schema.json",
        "audit-record.schema.json",
    )
    loaded: dict[str, dict[str, Any]] = {}
    errors: list[str] = []

    for filename in expected_files:
        path = schemas_dir / filename
        if not path.is_file():
            errors.append(f"Missing JSON Schema file: {path}")
            continue
        try:
            doc = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            errors.append(f"{filename}: invalid JSON: {exc}")
            continue
        if not isinstance(doc, dict):
            errors.append(f"{filename}: root must be JSON object")
            continue

        loaded[filename] = doc
        if doc.get("$schema") != DRAFT_2020_12:
            errors.append(f"{filename}: $schema must be '{DRAFT_2020_12}'")
        if not isinstance(doc.get("$id"), str) or not doc["$id"]:
            errors.append(f"{filename}: missing non-empty $id")
        if not isinstance(doc.get("title"), str) or not doc["title"]:
            errors.append(f"{filename}: missing non-empty title")
        if doc.get("type") != "object":
            errors.append(f"{filename}: root type must be 'object'")
        if doc.get("additionalProperties") is not False:
            errors.append(f"{filename}: root schema must enforce additionalProperties: false")

        for ref_path, ref in collect_refs(doc):
            try:
                resolve_json_pointer(doc, ref)
            except KeyError as exc:
                errors.append(f"{filename} ({ref_path}): {exc}")

        for pat_path, pattern in collect_patterns(doc):
            try:
                re.compile(pattern)
            except re.error as exc:
                errors.append(f"{filename} ({pat_path}): invalid regex '{pattern}': {exc}")

    # Domain-specific schema assertions
    receipt = loaded.get("consent-receipt.schema.json")
    if receipt:
        req = set(receipt.get("required", []))
        for field in ("schemaVersion", "receiptId", "grantId", "piiPrincipal", "piiControllers", "services", "jws"):
            if field not in req:
                errors.append(f"consent-receipt.schema.json: missing required ISO 27560/JWS field '{field}'")

    decision = loaded.get("decision.schema.json")
    if decision:
        outcome_enum = decision.get("properties", {}).get("outcome", {}).get("enum", [])
        if set(outcome_enum) != {"PERMIT", "DENY"}:
            errors.append("decision.schema.json: outcome enum must be ['PERMIT', 'DENY']")
        if "ttlSeconds" not in decision.get("required", []):
            errors.append("decision.schema.json: ttlSeconds must be required")
        if not decision.get("allOf"):
            errors.append("decision.schema.json: missing conditional PERMIT/DENY invariant under allOf")

    audit = loaded.get("audit-record.schema.json")
    if audit:
        req = set(audit.get("required", []))
        for field in ("sequenceNumber", "payloadDigestSha256", "hashAlgorithm", "prevHash", "recordHash", "wormAnchor"):
            if field not in req:
                errors.append(f"audit-record.schema.json: missing hash-chain required field '{field}'")

    return loaded, errors


def validate_openapi_contract(spec: Any) -> list[str]:
    errors: list[str] = []
    if not isinstance(spec, dict):
        return ["openapi/consent-v1.yaml: root must be a YAML mapping"]

    if spec.get("openapi") != "3.1.0":
        errors.append(f"openapi/consent-v1.yaml: expected openapi '3.1.0', got {spec.get('openapi')!r}")
    if spec.get("jsonSchemaDialect") != DRAFT_2020_12:
        errors.append(
            f"openapi/consent-v1.yaml: jsonSchemaDialect must be '{DRAFT_2020_12}'"
        )

    info = spec.get("info", {})
    if not isinstance(info, dict) or not info.get("title") or not info.get("version"):
        errors.append("openapi/consent-v1.yaml: info.title and info.version are required")
    desc = str(info.get("description", ""))
    for req_id in ("RC-GATE-001", "RC-GATE-003", "RC-REV-001", "RC-REC-001"):
        if req_id not in desc:
            errors.append(f"openapi/consent-v1.yaml: info.description missing requirement '{req_id}'")

    if not spec.get("servers"):
        errors.append("openapi/consent-v1.yaml: servers must be non-empty")

    # Verify all $refs resolve cleanly
    for ref_path, ref in collect_refs(spec):
        try:
            resolve_json_pointer(spec, ref)
        except KeyError as exc:
            errors.append(f"openapi/consent-v1.yaml ({ref_path}): {exc}")

    # Verify all regex patterns compile
    for pat_path, pattern in collect_patterns(spec):
        try:
            re.compile(pattern)
        except re.error as exc:
            errors.append(f"openapi/consent-v1.yaml ({pat_path}): invalid regex '{pattern}': {exc}")

    components = spec.get("components", {})
    sec_schemes = components.get("securitySchemes", {})
    for required_scheme in ("oauth2Client", "bearerJwt", "mutualTls"):
        if required_scheme not in sec_schemes:
            errors.append(f"openapi/consent-v1.yaml: missing securityScheme '{required_scheme}'")

    oauth_scopes: set[str] = set()
    oauth_flows = sec_schemes.get("oauth2Client", {}).get("flows", {})
    for flow in oauth_flows.values():
        if isinstance(flow, dict) and isinstance(flow.get("scopes"), dict):
            oauth_scopes.update(flow["scopes"].keys())

    # Strict ProblemDetails check
    schemas = components.get("schemas", {})
    pd = schemas.get("ProblemDetails")
    if not isinstance(pd, dict):
        errors.append("openapi/consent-v1.yaml: missing ProblemDetails schema")
    else:
        if pd.get("additionalProperties") is not False:
            errors.append("openapi/consent-v1.yaml: ProblemDetails must enforce additionalProperties: false")
        for f in ("type", "title", "status", "code", "detail", "instance"):
            if f not in pd.get("required", []):
                errors.append(f"openapi/consent-v1.yaml: ProblemDetails missing required field '{f}'")

    expected_ops = {
        "/v1/grants": {"get", "post"},
        "/v1/grants/{grantId}": {"get"},
        "/v1/grants/{grantId}/revoke": {"post"},
        "/v1/grants/{grantId}/receipt": {"get"},
        "/v1/decisions/evaluate": {"post"},
        "/v1/safeguards": {"get", "post"},
        "/v1/safeguards/{safeguardId}": {"get", "patch"},
        "/v1/notices": {"get", "post"},
        "/v1/notices/{noticeId}": {"get"},
        "/v1/rights-requests": {"get", "post"},
        "/v1/rights-requests/{requestId}": {"get", "patch"},
        "/v1/rights-requests/{requestId}/resolve": {"post"},
        "/v1/propagation/tasks": {"get"},
        "/v1/propagation/dispatch": {"post"},
        "/v1/propagation/tasks/{taskId}/ack": {"post"},
    }
    idempotency_required_ops = {
        ("/v1/grants", "post"),
        ("/v1/grants/{grantId}/revoke", "post"),
        ("/v1/safeguards", "post"),
        ("/v1/safeguards/{safeguardId}", "patch"),
        ("/v1/notices", "post"),
        ("/v1/rights-requests", "post"),
        ("/v1/rights-requests/{requestId}", "patch"),
        ("/v1/rights-requests/{requestId}/resolve", "post"),
        ("/v1/propagation/dispatch", "post"),
        ("/v1/propagation/tasks/{taskId}/ack", "post"),
    }

    for enum_name, expected_vals in (
        ("NoticeStatus", {"ACTIVE", "SUPERSEDED", "WITHDRAWN"}),
        ("PropagationStatus", {"PENDING", "DELIVERED", "FAILED_RETRYABLE", "DEAD_LETTER"}),
    ):
        actual_vals = set(schemas.get(enum_name, {}).get("enum", []))
        if actual_vals != expected_vals:
            errors.append(
                f"openapi/consent-v1.yaml: {enum_name} enum mismatch: expected {sorted(expected_vals)}, got {sorted(actual_vals)}"
            )
    rights_types = set(schemas.get("RightsRequestType", {}).get("enum", []))
    for required_rt in ("ACCESS", "RECTIFICATION", "ERASURE", "WITHDRAWAL", "OBJECTION"):
        if required_rt not in rights_types:
            errors.append(
                f"openapi/consent-v1.yaml: RightsRequestType missing '{required_rt}'"
            )

    paths = spec.get("paths", {})
    seen_op_ids: set[str] = set()
    for path_key, required_methods in expected_ops.items():
        if path_key not in paths:
            errors.append(f"openapi/consent-v1.yaml: missing required path '{path_key}'")
            continue
        path_item = paths[path_key]
        for method in required_methods:
            if method not in path_item:
                errors.append(f"openapi/consent-v1.yaml: missing {method.upper()} on '{path_key}'")

    for path_key, path_item in paths.items():
        if not isinstance(path_item, dict):
            continue
        for method in ("get", "post", "put", "patch", "delete"):
            if method not in path_item:
                continue
            op = path_item[method]
            op_id = op.get("operationId")
            if not op_id:
                errors.append(f"openapi/consent-v1.yaml: {method.upper()} {path_key} missing operationId")
            elif op_id in seen_op_ids:
                errors.append(f"openapi/consent-v1.yaml: duplicate operationId '{op_id}'")
            else:
                seen_op_ids.add(op_id)

            # Security + scope check
            op_sec = op.get("security") or spec.get("security") or []
            if not op_sec:
                errors.append(f"openapi/consent-v1.yaml: {op_id} missing security declaration")
            for req_map in op_sec:
                for scheme_name, scopes in req_map.items():
                    if scheme_name not in sec_schemes:
                        errors.append(
                            f"openapi/consent-v1.yaml: {op_id} references unknown securityScheme '{scheme_name}'"
                        )
                    if scheme_name == "oauth2Client":
                        if not scopes:
                            errors.append(
                                f"openapi/consent-v1.yaml: {op_id} oauth2Client must declare explicit scope"
                            )
                        for scope in scopes:
                            if scope not in oauth_scopes:
                                errors.append(
                                    f"openapi/consent-v1.yaml: {op_id} uses undeclared scope '{scope}'"
                                )

            # Resolve operation parameters
            resolved_headers: dict[str, dict[str, Any]] = {}
            for param in op.get("parameters", []):
                p_obj = (
                    resolve_json_pointer(spec, param["$ref"])
                    if isinstance(param, dict) and "$ref" in param
                    else param
                )
                if isinstance(p_obj, dict) and p_obj.get("in") == "header":
                    resolved_headers[p_obj["name"]] = p_obj

            tenant_hdr = resolved_headers.get("X-Tenant-Id")
            if not tenant_hdr or tenant_hdr.get("required") is not True:
                errors.append(
                    f"openapi/consent-v1.yaml: {op_id} must require 'X-Tenant-Id' header"
                )

            if (path_key, method) in idempotency_required_ops:
                idem_hdr = resolved_headers.get("Idempotency-Key")
                if not idem_hdr or idem_hdr.get("required") is not True:
                    errors.append(
                        f"openapi/consent-v1.yaml: {op_id} must require 'Idempotency-Key' header"
                    )

            # Error responses must use application/problem+json -> ProblemDetails
            responses = op.get("responses", {})
            required_error_codes = ["400", "401", "403", "429", "500"]
            if path_key == "/v1/decisions/evaluate":
                required_error_codes.append("503")
            for code in required_error_codes:
                if code not in responses:
                    errors.append(
                        f"openapi/consent-v1.yaml: {op_id} missing problem response '{code}'"
                    )
                    continue
                resp_obj = responses[code]
                if "$ref" in resp_obj:
                    resp_obj = resolve_json_pointer(spec, resp_obj["$ref"])
                prob_content = resp_obj.get("content", {}).get("application/problem+json")
                if not prob_content:
                    errors.append(
                        f"openapi/consent-v1.yaml: {op_id} status {code} must use application/problem+json"
                    )
                    continue
                schema_ref = prob_content.get("schema", {}).get("$ref")
                if schema_ref != "#/components/schemas/ProblemDetails":
                    errors.append(
                        f"openapi/consent-v1.yaml: {op_id} status {code} must reference ProblemDetails"
                    )

    return errors


def validate_asyncapi_contract(spec: Any) -> list[str]:
    errors: list[str] = []
    if not isinstance(spec, dict):
        return ["asyncapi/roaming-consent-events-v1.yaml: root must be a YAML mapping"]

    if spec.get("asyncapi") != "3.0.0":
        errors.append(
            f"asyncapi/roaming-consent-events-v1.yaml: expected asyncapi '3.0.0', got {spec.get('asyncapi')!r}"
        )

    info = spec.get("info", {})
    if not isinstance(info, dict) or not info.get("title") or not info.get("version"):
        errors.append("asyncapi/roaming-consent-events-v1.yaml: info.title and info.version required")

    servers = spec.get("servers", {})
    if not servers:
        errors.append("asyncapi/roaming-consent-events-v1.yaml: servers must be non-empty")
    for s_name, s_obj in servers.items():
        if s_obj.get("protocol") not in ("kafka", "kafka-secure"):
            errors.append(f"asyncapi server '{s_name}': protocol must be kafka or kafka-secure")

    # Verify all $refs resolve cleanly
    for ref_path, ref in collect_refs(spec):
        try:
            resolve_json_pointer(spec, ref)
        except KeyError as exc:
            errors.append(f"asyncapi/roaming-consent-events-v1.yaml ({ref_path}): {exc}")

    # Verify all regex patterns compile
    for pat_path, pattern in collect_patterns(spec):
        try:
            re.compile(pattern)
        except re.error as exc:
            errors.append(
                f"asyncapi/roaming-consent-events-v1.yaml ({pat_path}): invalid regex '{pattern}': {exc}"
            )

    channels = spec.get("channels", {})
    for ch_name, ch_obj in channels.items():
        addr = ch_obj.get("address", "")
        if not re.fullmatch(r"ev\.[a-z0-9-]+\.[a-z0-9-]+\.v[0-9]+", addr):
            errors.append(f"asyncapi channel '{ch_name}': address '{addr}' violates ev.<context>.<fact>.v<N>")
        kbind = ch_obj.get("bindings", {}).get("kafka", {})
        if kbind.get("topic") != addr:
            errors.append(f"asyncapi channel '{ch_name}': kafka binding topic != address")
        if kbind.get("partitions") not in (6, 12, 24):
            errors.append(f"asyncapi channel '{ch_name}': partitions must be 6, 12, or 24")
        if int(kbind.get("replicas", 0)) < 3:
            errors.append(f"asyncapi channel '{ch_name}': replicas must be >= 3")
        tcfg = kbind.get("topicConfiguration", {})
        if int(tcfg.get("min.insync.replicas", 0)) < 2:
            errors.append(f"asyncapi channel '{ch_name}': min.insync.replicas must be >= 2")
        if "compact" in tcfg.get("cleanup.policy", []):
            for cfg_key in ("segment.ms", "max.compaction.lag.ms", "delete.retention.ms"):
                if cfg_key not in tcfg:
                    errors.append(
                        f"asyncapi channel '{ch_name}': compacted topic missing '{cfg_key}'"
                    )
        if "delete" in tcfg.get("cleanup.policy", []):
            if int(tcfg.get("retention.ms", 0)) < 2592000000:
                errors.append(
                    f"asyncapi channel '{ch_name}': delete topic retention.ms must be >= 2592000000 (30d)"
                )

    channel_addresses = {ch_obj.get("address") for ch_obj in channels.values() if isinstance(ch_obj, dict)}
    for required_topic in (
        "ev.consent.grant-changed.v1",
        "ev.consent.grant-event-logged.v1",
        "ev.consent.decision-logged.v1",
    ):
        if required_topic not in channel_addresses:
            errors.append(f"asyncapi: missing required channel topic '{required_topic}'")

    components = spec.get("components", {})
    hdr_props = components.get("schemas", {}).get("KafkaEventHeaders", {}).get("properties", {})
    ce_types = set(hdr_props.get("ce_type", {}).get("enum", []))
    for required_ce_type in ("ev.consent.grant-event-logged.v1", "ev.consent.decision-logged.v1"):
        if required_ce_type not in ce_types:
            errors.append(f"asyncapi: KafkaEventHeaders.ce_type missing '{required_ce_type}'")
    ce_source_prop = hdr_props.get("ce_source", {})
    ce_sources = (
        {ce_source_prop["const"]}
        if "const" in ce_source_prop
        else set(ce_source_prop.get("enum", []))
    )
    for required_src in ("urn:evpnc:service:consent-registry", "urn:evpnc:service:consent-decision"):
        if required_src not in ce_sources:
            errors.append(f"asyncapi: KafkaEventHeaders.ce_source missing '{required_src}'")

    messages = components.get("messages", {})
    required_messages = (
        "RoamingGrantActive",
        "RoamingGrantRevoked",
        "SafeguardChanged",
        "NoticePublished",
        "RightsRequestChanged",
        "RevocationPropagationStatusChanged",
        "GrantEventLogged",
        "DecisionLogged",
    )
    for required_msg in required_messages:
        if required_msg not in messages:
            errors.append(f"asyncapi: missing required message '{required_msg}'")
            continue
        msg = messages[required_msg]
        if "headers" not in msg or "payload" not in msg:
            errors.append(f"asyncapi message '{required_msg}': must define headers and payload")
            continue
        hdr_schema = (
            resolve_json_pointer(spec, msg["headers"]["$ref"])
            if "$ref" in msg["headers"]
            else msg["headers"]
        )
        for hdr_field in ("ce_id", "ce_type", "ce_source", "ce_time", "ce_subject", "traceparent", "correlationid", "dataclass", "tenant_id"):
            if hdr_field not in hdr_schema.get("required", []):
                errors.append(
                    f"asyncapi message '{required_msg}': headers missing required '{hdr_field}'"
                )

        env_schema = (
            resolve_json_pointer(spec, msg["payload"]["$ref"])
            if "$ref" in msg["payload"]
            else msg["payload"]
        )
        if env_schema.get("additionalProperties") is not False:
            errors.append(
                f"asyncapi message '{required_msg}': envelope schema must set additionalProperties: false"
            )
        for env_field in ("eventId", "eventType", "eventVersion", "specVersion", "occurredAt", "source", "subject", "tenantId", "correlationId", "dataClassification", "payload"):
            if env_field not in env_schema.get("required", []):
                errors.append(
                    f"asyncapi message '{required_msg}': envelope missing required '{env_field}'"
                )

        dc_prop = env_schema.get("properties", {}).get("dataClassification", {})
        dc_vals = [dc_prop["const"]] if "const" in dc_prop else dc_prop.get("enum", [])
        if not dc_vals or not set(dc_vals).issubset({"public", "pseudonymous"}):
            errors.append(
                f"asyncapi message '{required_msg}': dataClassification must be public or pseudonymous"
            )

        msg_kafka = msg.get("bindings", {}).get("kafka", {})
        key_ref = msg_kafka.get("key", {}).get("$ref", "")
        if not key_ref:
            errors.append(f"asyncapi message '{required_msg}': missing kafka key binding schema")
        else:
            key_name = key_ref.rsplit("/", 1)[-1]
            if _split_identifier_words(key_name) & PII_KEY_TOKENS:
                errors.append(
                    f"asyncapi message '{required_msg}': PII token detected in Kafka key '{key_name}'"
                )

    operations = spec.get("operations", {})
    if not operations:
        errors.append("asyncapi: operations must be non-empty")
    published_messages: set[str] = set()
    consumed_messages: set[str] = set()
    for op_name, op_obj in operations.items():
        action = op_obj.get("action")
        if action not in ("send", "receive"):
            errors.append(f"asyncapi operation '{op_name}': action must be 'send' or 'receive'")
        ch_ref = op_obj.get("channel", {}).get("$ref", "")
        if not ch_ref:
            errors.append(f"asyncapi operation '{op_name}': missing channel $ref")
        for m_ref_obj in op_obj.get("messages", []):
            m_ref = m_ref_obj.get("$ref", "")
            msg_name = m_ref.rsplit("/", 1)[-1]
            if action == "send":
                published_messages.add(msg_name)
            elif action == "receive":
                consumed_messages.add(msg_name)

    for required_msg in required_messages:
        if required_msg not in published_messages:
            errors.append(f"asyncapi: '{required_msg}' has no 'send' operation")
        if required_msg not in consumed_messages:
            errors.append(f"asyncapi: '{required_msg}' has no 'receive' operation")

    return errors


def validate_cross_contract_alignment(
    openapi_spec: dict[str, Any],
    asyncapi_spec: dict[str, Any],
    schemas: dict[str, dict[str, Any]],
) -> list[str]:
    errors: list[str] = []
    oa_schemas = openapi_spec.get("components", {}).get("schemas", {})
    aa_schemas = asyncapi_spec.get("components", {}).get("schemas", {})

    # Align shared enums between OpenAPI and AsyncAPI
    for enum_name in (
        "PurposeCode",
        "DataCategory",
        "ConsentSource",
        "NoticeStatus",
        "RightsRequestType",
        "RightsRequestStatus",
        "PropagationStatus",
        "RevocationReasonCode",
    ):
        oa_enum = oa_schemas.get(enum_name, {}).get("enum")
        aa_enum = aa_schemas.get(enum_name, {}).get("enum")
        if oa_enum != aa_enum:
            errors.append(
                f"Cross-contract enum mismatch for '{enum_name}': OpenAPI={oa_enum!r} vs AsyncAPI={aa_enum!r}"
            )

    # Align OpenAPI ConsentReceipt with schemas/consent-receipt.schema.json
    receipt_json = schemas.get("consent-receipt.schema.json")
    receipt_oa = oa_schemas.get("ConsentReceipt")
    if receipt_json and receipt_oa:
        if set(receipt_json.get("required", [])) != set(receipt_oa.get("required", [])):
            errors.append("Cross-contract mismatch: OpenAPI ConsentReceipt required fields differ from JSON Schema")
        if set(receipt_json.get("properties", {}).keys()) != set(receipt_oa.get("properties", {}).keys()):
            errors.append("Cross-contract mismatch: OpenAPI ConsentReceipt properties differ from JSON Schema")

    # Align OpenAPI DecisionResponse with schemas/decision.schema.json
    decision_json = schemas.get("decision.schema.json")
    decision_oa = oa_schemas.get("DecisionResponse")
    if decision_json and decision_oa:
        if set(decision_json.get("required", [])) != set(decision_oa.get("required", [])):
            errors.append("Cross-contract mismatch: OpenAPI DecisionResponse required fields differ from JSON Schema")
        if set(decision_json.get("properties", {}).keys()) != set(decision_oa.get("properties", {}).keys()):
            errors.append("Cross-contract mismatch: OpenAPI DecisionResponse properties differ from JSON Schema")
        oa_outcomes = oa_schemas.get("DecisionOutcome", {}).get("enum")
        js_outcomes = decision_json.get("properties", {}).get("outcome", {}).get("enum")
        if oa_outcomes != js_outcomes:
            errors.append("Cross-contract mismatch: Decision outcome enum differs")
        oa_reasons = oa_schemas.get("DecisionReasonCode", {}).get("enum")
        js_reasons = decision_json.get("properties", {}).get("reasonCode", {}).get("enum")
        if oa_reasons != js_reasons:
            errors.append("Cross-contract mismatch: Decision reasonCode enum differs")

    return errors


def compute_audit_record_hash(record: dict[str, Any]) -> str:
    """Compute canonical SHA-256 chain hash for an audit record."""
    canonical = "|".join(
        [
            str(record["tenantId"]),
            str(record["sequenceNumber"]),
            str(record["eventId"]),
            str(record["eventType"]),
            str(record["aggregateId"]),
            str(record["occurredAt"]),
            str(record["payloadDigestSha256"]),
            str(record["prevHash"]),
        ]
    )
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


def verify_audit_chain(records: list[dict[str, Any]], schema: dict[str, Any]) -> list[str]:
    """Verify schema conformance, monotonic sequence, prevHash linkage, and recordHash digests."""
    errors: list[str] = []
    expected_prev = GENESIS_PREV_HASH
    for idx, rec in enumerate(records):
        schema_errs = validate_instance(rec, schema, schema, path=f"$[{idx}]")
        errors.extend(schema_errs)
        expected_seq = idx + 1
        if rec.get("sequenceNumber") != expected_seq:
            errors.append(
                f"$[{idx}]: expected sequenceNumber {expected_seq}, got {rec.get('sequenceNumber')!r}"
            )
        if rec.get("prevHash") != expected_prev:
            errors.append(
                f"$[{idx}]: broken prevHash link (expected {expected_prev}, got {rec.get('prevHash')!r})"
            )
        expected_hash = compute_audit_record_hash(rec)
        if rec.get("recordHash") != expected_hash:
            errors.append(
                f"$[{idx}]: tampered recordHash (expected {expected_hash}, got {rec.get('recordHash')!r})"
            )
        expected_prev = rec.get("recordHash", "")
    return errors


def validate_all(repo_root: Path) -> tuple[bool, list[str]]:
    all_errors: list[str] = []
    openapi_path = repo_root / "openapi" / "consent-v1.yaml"
    asyncapi_path = repo_root / "asyncapi" / "roaming-consent-events-v1.yaml"
    schemas_dir = repo_root / "schemas"

    schemas, schema_errors = validate_json_schemas(schemas_dir)
    all_errors.extend(schema_errors)

    openapi_spec = None
    if not openapi_path.is_file():
        all_errors.append(f"Missing OpenAPI file: {openapi_path}")
    else:
        try:
            openapi_spec = load_yaml_file(openapi_path)
            all_errors.extend(validate_openapi_contract(openapi_spec))
        except YamlParseError as exc:
            all_errors.append(f"openapi/consent-v1.yaml YAML parse error: {exc}")

    asyncapi_spec = None
    if not asyncapi_path.is_file():
        all_errors.append(f"Missing AsyncAPI file: {asyncapi_path}")
    else:
        try:
            asyncapi_spec = load_yaml_file(asyncapi_path)
            all_errors.extend(validate_asyncapi_contract(asyncapi_spec))
        except YamlParseError as exc:
            all_errors.append(f"asyncapi/roaming-consent-events-v1.yaml YAML parse error: {exc}")

    if isinstance(openapi_spec, dict) and isinstance(asyncapi_spec, dict) and schemas:
        all_errors.extend(validate_cross_contract_alignment(openapi_spec, asyncapi_spec, schemas))

    return len(all_errors) == 0, all_errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Validate EV_PnC_Consent_contracts OpenAPI, AsyncAPI, and JSON Schema contracts."
    )
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parent.parent,
        help="Repository root directory (defaults to parent of scripts/)",
    )
    args = parser.parse_args(argv)
    ok, errors = validate_all(args.root.resolve())
    if ok:
        print("OK: OpenAPI 3.1.0, AsyncAPI 3.0.0, JSON Schemas (Draft 2020-12), and cross-contract checks passed.")
        return 0
    for err in errors:
        print(f"ERROR: {err}", file=sys.stderr)
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
