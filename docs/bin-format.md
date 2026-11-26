# The container format, byte by byte

How the SM-R390 watch-face container is laid out, derived from two files and then
checked against the whole catalogue. This is the reference `:core:format` is
written against; [architecture.md](architecture.md) covers how the app uses it,
and [editing contracts](#editing-contracts) define the permitted mutations.

The derivation below analyses two specific files:

```text
<corpusRoot>/SM-R390_00046/assets/SM-R390_00046_256x402.bin   1,611,265 bytes
<corpusRoot>/SM-R390_00106/assets/SM-R390_00106_256x402.bin   1,880,368 bytes
```

`<corpusRoot>` is the uncommitted corpus directory described in
[development.md](development.md#the-test-corpus).

```text
00046  sha256 b71f60a843048d78151799936d1f030fd5ff1691ef8d7db1a67fca01cd27f755
00106  sha256 af34ca4ded7e49311fbe522f9e07112ffd8e8ee2bcb50743eb5fc67113dedffc
```

This report accounts for every byte of these two files, extracts every embedded
asset, and separates what is proven from what is guessed.
[§11](#11-fields-this-analysis-established) collects the fields whose reading was
established or pinned down here, with the record counts each was verified against,
because those are the findings the implementation relies on. [§14](#14-related-work)
lists the other public work on this format.

## Contents

1. [Method and verification](#1-method-and-verification)
2. [What these two files are](#2-what-these-two-files-are)
3. [Byte budget](#3-byte-budget)
4. [Container layer](#4-container-layer)
5. [Metadata entries](#5-metadata-entries)
6. [Style entries](#6-style-entries)
7. [Widget records](#7-widget-records)
8. [Rasters](#8-rasters)
9. [Theme mechanics](#9-theme-mechanics)
10. [Editing contracts](#editing-contracts)
11. [Fields this analysis established](#11-fields-this-analysis-established)
12. [Fields this later analysis resolved, and what remains](#12-fields-this-later-analysis-resolved-and-what-remains)
13. [Reproducing this analysis](#13-reproducing-this-analysis)
14. [Related work](#14-related-work)

---

## 1 Method and verification

The parse was re-derived from the raw bytes by a standalone analyzer that shares
no code with the Android app, so agreement between the two is independent
corroboration rather than a tautology.

Three checks had to pass before any claim in this document was allowed to stand.

| Check | `00046` | `00106` |
| --- | --- | --- |
| Header CRC-16 recomputed and matched | `0x9626` ✓ | `0x8E5B` ✓ |
| Entry CRC-16 recomputed and matched | 17/17 ✓ | 19/19 ✓ |
| Declared payload size == `file_size − 32` | ✓ | ✓ |
| Bytes not covered by any parsed region | 0 | 0 |
| Gaps between payloads | 0 | 0 |
| Trailing bytes after the last payload | 0 | 0 |
| Semantic class census residual | 0 | 0 |
| File rebuilt from parsed pieces | byte-identical | byte-identical |

The class census is the strongest of these. Every byte is assigned to exactly one
of ten named classes (container header, directory, image headers, image pixels,
image trailers, style headers, widget records, setting, font bindings, glyph
tables), and the sum of those classes is required to equal the file size exactly.
Both files reconcile to zero. There is no slack anywhere in either container
where undocumented data could hide.

### Evidence

- **Proven**: an invariant tested against every matching record in the stated set,
  or a value confirmed against an embedded preview.
- **Supported**: consistent with available records, but too few distinct examples
  to exclude coincidence.
- **Unknown**: preserved verbatim without a proposed reading.
- **Device-proven**: the named operation was observed on an SM-R390; it does not
  imply all widget types, AOD or other firmware were tested.

Code relies on established fields or fails closed. Keep scopes separate: the two
hashed reference files, the 99 vendor containers (4,034 records / 7,716 rasters),
the 101-container schema ledger, and any renderer-specific subset are different sets.

Semantic readings of sequence IDs deserve particular caution. They are firmware
constants; nothing in the file names them. The initial two-file derivation used
widget geometry and the rendered `preview.bin`, and a later pass over the whole
catalogue confirmed which reading each ID supplies and which widget types accept
it. A user-facing name is left absent where no available evidence contains one.

## 2 What these two files are

Both are OPPO-format containers for a 256 × 402 panel, holding four selectable
visual styles plus a low-power always-on style.

| | `00046` | `00106` |
| --- | --- | --- |
| Name (`en_US`) | Minimalist | Fitness pro 3 |
| Category | Classic | Informative |
| Design | Analog, Roman numerals, three hands | Digital, four corner metrics |
| Directory entries | 17 | 19 |
| Widget records | 28 | 81 |
| Rasters | 24 | 147 |
| Widget types used | Static, Hand, Pair | Static, Sprite, Pair, Badge, Comp |

The four `preview.bin` rasters in each file are what makes semantic decoding
possible at all: they show the face fully rendered with live values, so a widget
at a known coordinate can be matched to the thing drawn there.

`00106`'s previews read `3457 steps`, `89 bpm`, `☀ 25°`, `a.m.`, `10:08`,
`2023-12-28`, `350 kcal`, `53 floors`. Every one of those is traceable to a
specific widget record and, for the static labels, to a specific glyph-table
group.

**A metadata caveat.** Both `bandface_info.json` files declare
`"_screen": "402x256"` and name a payload `SM-R390_<id>_402x256.bin`, while the
actual member is `256x402` and every raster is stored 256 wide by 402 tall.
`00106`'s description also reads "A simple and refined analog watch face", which
describes `00046`, not the digital face it ships with. The JSON is a loose label,
not a specification.

## 3 Byte budget

These containers are uncompressed framebuffers with a thin index bolted on.

| Class | `00046` | share | `00106` | share |
| --- | ---: | ---: | ---: | ---: |
| Image pixels | 1,606,640 | 99.713% | 1,869,368 | 99.415% |
| Widget records | 1,304 | 0.081% | 5,212 | 0.277% |
| Directory | 1,258 | 0.078% | 1,406 | 0.075% |
| Glyph tables | 1,087 | 0.067% | 1,254 | 0.067% |
| Image headers | 288 | 0.018% | 1,764 | 0.094% |
| `setting.bin` | 256 | 0.016% | 256 | 0.014% |
| Font bindings | 184 | 0.011% | 368 | 0.020% |
| Style headers | 120 | 0.007% | 120 | 0.006% |
| Image trailers | 96 | 0.006% | 588 | 0.031% |
| Container header | 32 | 0.002% | 32 | 0.002% |
| **Total** | **1,611,265** | **100%** | **1,880,368** | **100%** |

All structure in `00046` fits in 4,529 bytes; in `00106`, 10,412 bytes. Two
consequences follow directly and shape everything in §10:

- File size is a pure function of pixel count. There is no compression stage to
  tune and, as §8 shows, no unreferenced raster to delete.
- Structural edits are cheap to compute but every length change cascades,
  because the index is tiny relative to what it indexes.

Shannon entropy per 64 KiB block peaks at 2.53 bits/byte (`00046`) and 1.85
(`00106`), against ~7.9 for compressed or encrypted data. Combined with the
zero-residual class census, there is no hidden payload in either file.

## 4 Container layer

### Header — 32 bytes

| Offset | Size | Field | `00046` | `00106` |
| ---: | ---: | --- | --- | --- |
| `0x00` | 4 | magic | `6F 70 70 6F` (`oppo`) | same |
| `0x04` | 4 | version | 4 | 4 |
| `0x08` | 4 | payload size | 1,611,233 | 1,880,336 |
| `0x0C` | 4 | entry count | 17 | 19 |
| `0x10` | 2 | CRC-16 | `0x9626` | `0x8E5B` |
| `0x12` | 14 | reserved; no effect on install | all zero | all zero |

CRC-16/CCITT-FALSE: polynomial `0x1021`, init `0xFFFF`, no reflection, no final
XOR — equivalent to `binascii.crc_hqx(data, 0xFFFF)`.

**The header CRC covers bytes `0x20 … EOF`, which includes the directory.** A
canonical writer must therefore update it after changing an entry offset, size,
or per-entry CRC. The repository's validator enforces both CRC layers. The two
watch does not read either CRC field when it installs a face, but that
permissiveness is not a reason to emit a noncanonical package.

### Directory records — 74 bytes

| Offset | Size | Field |
| ---: | ---: | --- |
| `0x00` | 64 | path, NUL-padded UTF-8 |
| `0x40` | 4 | payload offset, absolute from file start |
| `0x44` | 4 | payload size |
| `0x48` | 2 | CRC-16 over the payload only |

Paths take the form `./SM-R390_<face>_256x402/<name>`. Every unused byte of the
64-byte field is zero in both files. The extractor's C-string use stops at the
first NUL: the UTF-8 bytes before it affect the destination, that terminator is
structural, and every later padding byte has no effect. Writers must still zero
the padding.

The offset is **absolute**, not relative to the body. Since the directory itself
sits between the header and the first payload, adding or removing an entry
changes the position of *every* payload including the first.

### Packing

Both files are perfectly tight-packed:

```text
first payload offset == 0x20 + 74 × entry_count
entry[i].offset      == entry[i-1].offset + entry[i-1].size
last payload end     == EOF
```

Entry order is AOD → font bindings → glyph tables → `preview.bin` →
`setting.bin` → `styleN.bin`. Tight packing is what makes the Tier-2 edits in
§10 tractable: later offsets can be recomputed arithmetically.

## 5 Metadata entries

### `setting.bin` — 256 bytes, 61 non-zero

| Offset | Size | Field | `00046` | `00106` |
| ---: | ---: | --- | --- | --- |
| `0x00` | 12 | marker | `"LQ_WF"` + NUL pad | same |
| `0x0C` | 4 | struct magic | `0x12345678` | `0x12345678` |
| `0x10` | 16 | face ID, ASCII | `"00046"` | `"00106"` |
| `0x20` | 16 | reserved | zero | zero |
| `0x30` | 4 | face version, little-endian `i32` formatted as signed decimal | 40000 | 40000 |
| `0x34` | 1 | selectable style count | 4 | 4 |
| `0x35` | 1 | default style index | 0 | 0 |
| `0x36` | 1 | copied manager property, unused by normal renderer | `0xFF` | `0xFF` |
| `0x37` | 1 | copied manager property, unused by normal renderer | `0xFF` | `0xFF` |
| `0x38` | 64 | name slot A | lead byte + `"SM-R390_00046_256x402"` | + `"SM-R390_00106_256x402"` |
| `0x78` | 64 | name slot B | byte-identical copy of A | byte-identical copy of A |
| `0xB8` | 72 | tail | zero | zero |

The two 64-byte name slots each begin with one `0x00` lead byte before the
NUL-terminated string, which is why the names appear at `0x39` and `0x79` in a
hex dump. `0x12345678` is not a file-type magic — the same sentinel opens style
entries and glyph tables. It marks a vendor struct.

The watch reads the numeric ASCII ID, the version, the style count and the
default style exactly as shown. If it already has a saved style for this face,
that choice wins over `+0x35`. It copies `+0x36/+0x37` into its own record and
never reads the copies. No other byte of the 256 is read; emit the catalogue's
markers, names, `0xFF,0xFF` properties and zero tail for compatibility anyway.

### Font bindings — 92 bytes

| Offset | Size | Field |
| ---: | ---: | --- |
| `0x00` | 72 | `family_for_language[72]` selector bytes |
| `0x48` | 16 | descriptive role name, NUL-padded ASCII; not read by the resolver |
| `0x58` | 4 | requested pixel size, u32 |

| Face | Entry | Role | Family | Size | Non-zero opaque bytes |
| --- | --- | --- | ---: | ---: | --- |
| `00046` | `font_0.bin` | `WF_DATE` | 2 | 20 | `+0x01`, `+0x03`, `+0x1C`, `+0x2E` all = 2 |
| `00046` | `font_1.bin` | `WF_WEEK` | 0 | 22 | none |
| `00106` | `font_0.bin` | `WF_COUNT` | 3 | 40 | `+0x01`, `+0x03`, `+0x1C`, `+0x2E` all = 3 |
| `00106` | `font_1.bin` | `WF_TEM` | 0 | 24 | none |
| `00106` | `font_2.bin` | `WF_TIME` | 0 | 20 | none |
| `00106` | `font_3.bin` | `WF_AM_PM` | 0 | 30 | none |

**These are not fonts.** No glyph outlines, no bitmaps, no font program of any
kind exists anywhere in either container. A record names a text role and requests
a size; the typeface is in watch ROM. Arbitrary font substitution is impossible
through this file.

The firmware uses selector byte `+0x01` first when it is nonzero; otherwise it
indexes this table by its current language ID. Selector 0 maps supported sizes
to MiSans. Selectors 1, 2 and 3 are the firmware's Roboto Regular, Bold and
Medium tables, and selector 15 at size 32 is LED Digital. Selectors 4, 5 and
7–12 pick fonts that carry no name anywhere in the evidence; selector 6 selects
nothing. Unsupported selector/size pairs fall back rather than failing the
widget. A scratch writer should use selector 0 with a supported even size such
as 20, unless it deliberately copies a corpus-proven selector/size combination.

The firmware's language table covers IDs 0–68; its key joins include 0=`cn0`,
1=`en`, 2/3=`cn2`, 22=`fr`, 28=`ko`, 46=`pt_rPT`, 47=`ja`, 65=`it`, 66=`hi`,
67=`in`, and 68=`vi`. Binding bytes 69–71 are beyond that range and are zero in
all 198 catalogue bindings; keep them zero.

The producer's numeric metadata is not the same enum: it writes 66 in
`font_it.bin` and populates binding slot 66, even though the firmware's table
maps Italian to 65. The firmware never reads a dictionary's header locale ID.
Moreover, all 198 corpus bindings with any language-specific byte populated
also have byte 1 populated, so the resolver's byte-1-first rule prevents every
other populated slot from being consulted. There are zero corpus bindings with
byte 1 zero and another slot nonzero. For a new face, set the intended family in
byte 1 and leave the remaining 71 bytes zero unless a language-specific device
test establishes a stronger rule.

The decoded selector/size branches are exact; “linked” is narrower than saying
every unnamed fixed pointer in that group has the named typeface:

| Selector | Family | Dedicated sizes | Other sizes |
| ---: | --- | --- | --- |
| 0 | MiSans static enum | 10, 12, 16, 18, 20, 22, 24, 26, 28, 32, 34, 36, 40, 44, 48 | MiSans-30/common fallback |
| 1 | Roboto Regular-linked | 12, 14, 16, 20, 22, 24, 26, 28, 30, 32, 34, 36, 40, 48, 50; runtime slot 86 | selector-1 fallback |
| 2 | Roboto Bold-linked | 20, 22, 24, 26, 28, 30, 32, 34, 36, 40, 42, 44, 48, 60 | selector-2 fallback |
| 3 | Roboto Medium-linked | 16, 20, 23, 24, 28, 30, 32, 36, 40, 44, 48; runtime slot 86 | selector-3 fallback |
| 4 | compiled family; name absent | 40 | selector-4 fallback |
| 5 | compiled family; name absent | 24, 38 | selector-5 fallback |
| 7 | compiled family; name absent | 40 | selector-7 fallback |
| 8 | compiled family; name absent | 44 | common fallback |
| 9 | compiled family; name absent | 20, 24 | selector-9 fallback |
| 10 | compiled family; name absent | 24 | selector-10 fallback |
| 11 | compiled family; name absent | 30 | common fallback |
| 12 | compiled family; name absent | 34 | selector-12 fallback |
| 15 | LED Digital | runtime slot 32 | selector-12 fallback |
| 6, 13, 14, other | not dispatched | none | common fallback |

**A family carries only some glyphs at some sizes.** On a watch (2026-10-14), two word
labels of `00106` (`steps`, `bpm`; MiSans 24) were each pointed at an appended binding:
Roboto Bold 40 (selector 2) and LED Digital 32 (selector 15). Both switched font, and both
drew missing-glyph boxes for most letters (`bpm` became three boxes).

A second run (2026-10-17) moved the four live numbers and the four labels of `00106` to
other bindings, one each. Every one drew cleanly, so glyph coverage depends on family **and**
size: Roboto Bold has these letters at 24 but not at 40.

| Family (selector) | Size | Digits | Lowercase letters |
| --- | ---: | --- | --- |
| MiSans (0) | 16 | not tried | drawn |
| MiSans (0) | 40 | drawn | drawn |
| Roboto Regular (1) | 24 | not tried | drawn |
| Roboto Regular (1) | 40 | drawn | not tried |
| Roboto Bold (2) | 24 | not tried | drawn |
| Roboto Bold (2) | 40 | drawn | **boxes** |
| LED Digital (15) | 32 | drawn | **boxes** |

The letters tried were those of `steps`, `bpm`, `kcal` and `active time`; uppercase and other
scripts were not. The catalogue never draws a letter outside selector 0: in its English
tables every Value or Comp string containing one uses selector 0, while selectors 1, 2, 3,
9, 10 and 15 draw only digits and `% - / °`. A binding change is therefore safe only for a
family, size and set of characters shown on a watch, as above or in a catalogue face.

### Glyph tables — the strings the watch draws

The two reference faces carry eight locale entries each. The firmware opens
`font_<language>.bin` for its current language and falls back to `font_en.bin` (local
firmware notes, `%s/font_%s.bin`). So a language the face does not carry reads English,
which is also what the preview assumes. Across the 99-container corpus:

| Keyed tables | Faces |
| --- | ---: |
| 8 | 62 |
| 7 | 1 |
| 5 | 6 |
| 2 | 2 |
| `font_en.bin` only | 8 |
| none | 20 |

Every table has this layout:

| Offset | Size | Field |
| ---: | ---: | --- |
| `0x00` | 4 | magic `0x12345678` |
| `0x04` | 4 | producer locale ID; the watch ignores it |
| `0x08` | 4 | group count N |
| `0x0C` | 12 | reserved, zero |
| `0x18` | 8×N | descriptors: u32 byte length, u32 entry-relative offset |
| after | rest | concatenated UTF-8 text, no separators |

Locale IDs, identical in both faces: `font_cn0` = 0, `font_en` = 1,
`font_cn2` = 3, `font_fr` = 22, `font_ko` = 28, `font_pt_rPT` = 46,
`font_ja` = 47, `font_it` = 66.

The descriptor length field counts **bytes, not characters** — CJK groups are
9 bytes for 3 characters. Every table parses with zero unaccounted bytes and
strictly ascending text offsets.

To fetch item *n* the watch reads the descriptor at `(n + 3) * 8`, takes the
`(length, absolute_offset)` pair, and reads the payload. It checks neither the
marker, the locale ID, the stored count nor the reserved words first, and it does
not bound the requested index against the stored count. Whatever reads the string
then requires it to be 1..64 UTF-8 bytes; the audited corpus contains 6,134 items
ranging from 1 to 27 bytes. Writers must keep the stronger table bounds, the
item-length rule and exact exhaustion even though the lookup itself is this
permissive.

`00046` carries 7 groups per locale: the weekday names. `00106` carries 10:

| Group | `en` | `ja` | `it` |
| ---: | --- | --- | --- |
| 0 | `0123456789` | `0123456789` | `0123456789` |
| 1 | `°` | `°` | `°` |
| 2 | `-` | `-` | `-` |
| 3 | `a.m.` | `午前` | `a.m.` |
| 4 | `p.m.` | `午後` | `p.m.` |
| 5 | `steps` | `歩` | `Passi` |
| 6 | `bpm` | `bpm` | `bpm` |
| 7 | `kcal` | `kcal` | `kcal` |
| 8 | `floors` | `活動時間` | `Tempo attiv.` |
| 9 | `1234` | `1234` | `3214` |

**This is the decisive join.** In `00106`, the four `Pair` widgets that carry no
sensor ID store `0x00010005`, `0x00010006`, `0x00010007`, `0x00010008` in their
third type-word. The low half-word is the glyph group index: 5 = *steps*,
6 = *bpm*, 7 = *kcal*, 8 = *floors* — exactly the four labels in the preview
raster, at exactly the four screen corners those widgets occupy. The am/pm widget
stores group 3 (*a.m.*) and the temperature composite stores group 1 (*°*).
`0xFFFF` in that field means "numeric, no static label".

Group 9 is not display text. It holds `"1234"` in seven locales and `"3214"` in
Italian — a field-order permutation for the date composite, encoded as a
pseudo-string.

Note `00046`'s `font_en.bin` group 0 is `"Monday "` — seven bytes including a
trailing space, which is in the asset, not a parse artifact.

## 6 Style entries

`aod.bin` and every `styleN.bin` share one structure.

| Offset | Size | Field | `00046` | `00106` |
| ---: | ---: | --- | --- | --- |
| `0x00` | 4 | magic | `0x12345678` | `0x12345678` |
| `0x04` | 4 | widget count | 4–6 | 5–19 |
| `0x08` | 4 | widget bytes | 168–284 | 300–1,228 |
| `0x0C` | 4 | image bytes | — | — |
| `0x10` | 4 | numbered-font count shifted left 8 | `0x200` | `0x400` |
| `0x14` | 4 | image section offset | — | — |

Two equations hold in all ten style entries examined:

```text
image_section_offset == 24 + widget_bytes
entry_size           == image_section_offset + image_bytes
```

The renderer reads byte `+0x11` and loads exactly that many consecutive 92-byte
bindings named `font_0.bin` through `font_(count-1).bin`; accepted counts are
1–10. Across all 509 selectable/AOD styles in the 99-face corpus, the whole word
equals `numbered_font_file_count << 8` with no exception. Bytes `+0x10` and
`+0x12/+0x13` have no effect.

The header validator itself only requires nonzero widget count and widget-byte
length (instruction-level reading). The editor still allows an emptied style or AOD;
see [identity, layout and structural edits](#identity-layout-and-structural-edits) for
how Install treats one. Image lookup computes `0x18 + widget_bytes + relative_offset`; it does
not use `+0x14`, and does not bound each image against `+0x0C`. Those stronger
equalities remain mandatory writer checks.

**Every raster in every style entry is referenced by at least one widget.** There
is no dead image data in either file and no hidden asset in the image sections.

## 7 Widget records

A 24-byte common prefix followed by type-specific bytes. Most producer records
are 4-byte aligned, but the loader advances by the low `u16` at `+0x0C` and the
50-byte LineBar proves alignment is not a parser rule.

| Offset | Size | Field | Status |
| ---: | ---: | --- | --- |
| `0x00` | 4 | widget type | proven |
| `0x04` | 4 | live-data source for live types; Static registers only its low `u16`; Animation and Comp do not consume it | proven |
| `0x08` | 4 | never read | zero in all 4,034 corpus records |
| `0x0C` | 4 | `global_index << 16 \| record_size` | proven |
| `0x10` | 8 | no rendered effect; type 9 copies low byte `+0x10` into child-object `user_data`, but its callback/updater never consumes it | zero in all 4,034 corpus records |
| `0x18` onward | variable | type-specific layout | see below |

All multi-byte values are little-endian. Signed coordinates, endpoints, angles
and spacing use two's-complement `i16`/`i8`. In the packed `+0x0C` word, bits
0–15 are the record byte size and bits 16–31 are the global index. Widget
colours written as `0xAARRGGBB` are consequently stored as bytes `BB GG RR AA`.
For Pair, vector Arc, Badge and Comp the watch consumes only the RGB components
(on disk `BB GG RR`) and ignores the stored alpha byte. Keep
the producer's canonical `AA` value for compatibility, but changing it alone
does not change the rendered colour.
Other per-byte selectors and booleans are described by their exact type schema;
there is no generic array of 32-bit “widget words.”

The two initial faces contain sizes 40, 44, 48, 52, 56, 60, 76, 100 and 132.
The full corpus adds 50, 64, 80 and 140. Every observed byte is accounted for
by its type schema. Type census:

> **Geometry is type-specific.** `0x1C`/`0x1E` are alignment fields on
> Static/Hand and endpoints on Rule, not universal extents. On Sprite they are not
> read at all. `00079`'s `(1, 0)` beside 52 px digit frames and `00022`'s `(0, 20)`
> beside 136 px ones are not stored extents. They are the producer's alignment-style
> values, codes {0, 1} and targets {0, 10, 20, 40, 50} across the corpus, written on
> a type that ignores them. For any widget that addresses a raster, the raster's
> own dimensions are authoritative. Pair, Comp, Badge, vector Arc, image Arc and LineBar constructors
> do consume explicit geometry; image Arc and LineBar additionally reference a
> raster.
>
> Two related corrections, same cause — both `00046` and `00106` happen to open
> every style with a full-panel background raster, which is not a rule. Faces
> `00022` (all styles) and `00108` (styles 0–3) carry **no** panel-sized raster and
> paint onto the watch's black panel, and almost every `aod.bin` opens with a digit
> sprite. So "raster 0 is the background" is false in general, and the panel
> geometry has to come from the container's declared name (`_256x402`) rather than
> from raster 0. Likewise a Static's image pointer is `+0x20` **only**: `words[0]`
> is `0x0` in every Static observed, and `0x0` is the background raster's own
> relative offset, so treating the type-word list as a pointer search aliases
> unrelated widgets onto the background.

| Type | Name | `00046` | `00106` |
| ---: | --- | ---: | ---: |
| 1 | Static | 6 | 9 |
| 2 | Hand | 14 | — |
| 3 | Sprite | — | 24 |
| 5 | Pair | 8 | 36 |
| 7 | Badge | — | 4 |
| 13 | Comp | — | 8 |

All 17 widget types are now accounted for:

| Type | Constructor role | Corpus samples |
| ---: | --- | ---: |
| 1 | Static raster | 681 |
| 2 | rotating Hand raster | 469 |
| 3 | live Sprite frame table | 1,518 |
| 4 | timed Animation frame table | 0; layout known |
| 5 | Pair/live text | 734 |
| 6 | vector Arc | 75 |
| 7 | progress line (historical `Badge`) | 84 |
| 8 | reserved/no-op | 0 |
| 9 | source-75 three-slot complication group | 0; layout known |
| 10–12 | reserved/no-op | 0 |
| 13 | four-part text Comp | 427 |
| 14–15 | reserved/no-op | 0 |
| 16 | image-backed Arc | 30 |
| 17 | image-backed LineBar | 16 |

Types 8, 10–12 and 14–15 are accepted and then do nothing at all — they build
no object and never update — rather than merely lacking samples. Type 4 consumes `position`, mode, frame count, repeat
count, timer period and a variable image-offset table; its mode word is read
but overwritten before playback. A temporary `0xFF`-to-`-1` repeat conversion
is overwritten too, so raw repeat `0xFF` survives as finite 255 rather than an
infinite mode. Type 9 requires source 75 and consumes only
global index, the low byte at `+0x10`, and signed `x/y`; the low byte becomes
child-object `user_data`, but neither its click callback nor updater consumes
it, and update validity masks come from global runtime state rather than the
record. The inert handlers read no raw-record byte; `0x0E` is their loader-
proven minimum, while `0x10` is the safer writer convention because it retains
the ordinary global-index halfword. No vendor producer sample exists for type
4, type 9, or an inert type.

**Type 4 on a watch** (one SM-R390, 2026-10-14; probes from `WatchProbesTest`, appended
to the custom-face template). An appended Animation plays. `+0x26` is milliseconds per
frame: period 1000 advanced once a second (10 cycles of 4 frames in about 40 s), and
twelve full-panel RGB565 frames at period 100 played smoothly with no reboot and the
face picker still working. Repeat 3 did **not** stop after three cycles, and the
animation restarts at frame 1 when the screen wakes, so treat every animation as looping.
Indexed8 frames honour palette alpha. In the always-on display the same animation ran
about three times slower (period 1000: 5 cycles in about 60 s). The exact byte schemas for every observed
type are implemented and JVM-tested in the format layer, and the per-type
behaviour below supersedes the original two-face guesses.

The live-data source at common offset `+0x04` selects a reading the watch owns; a
package cannot define a new one. The map is:

| ID | Value the watch supplies |
| ---: | --- |
| 0 | constant zero |
| 1; 2/3 | hour; hour tens/units |
| 5 | AM/PM |
| 9; 10/11 | minute; minute tens/units |
| 13; 14/15 | second; second tens/units |
| 17 | weekday, Monday first (0 = Monday … 6 = Sunday; `00013`'s seven weekday frames render MON…SUN) |
| 18/19/20 | day; day tens/units |
| 21; 22/23 | month; month tens/units (Sprite 21 is zero-based artwork) |
| 24; 25/26/27/28 | year; year thousands/hundreds/tens/units |
| 29 | steps |
| 37 | battery percentage |
| 41 | heart rate |
| 48 | calories |
| 55 | distance |
| 62 | weather temperature |
| 69 | weather icon/condition index |
| 70 | fourth daily-activity goal metric; numeric behaviour known, UI name absent |
| 71 | active time/minutes |
| 72 | floors |
| 102 | blood-oxygen/SpO2 percentage |
| 104 | sleep duration |
| 106/107; 109/110 | second-zone hour tens/units; minute tens/units |
| 115 | water intake |
| 116 | configured secondary city/time-zone name |
| 117/118/119 | current local hour plus 2/4/6, with AM/PM rollover |
| 120 | weather-description string |
| 122/123/124 | second-zone month/weekday/day |
| 125 | configured secondary-zone AM/PM |

Each constructor accepts only a subset of this table. Hand accepts 1, 9, 13,
17, 21, 29, 37, 41, 48, 70 and 71. Vector/image Arc accept 29, 37, 41, 48,
70, 71, 104 and 115. Badge and LineBar accept the same set without 104. Pair,
Sprite and Comp have their own broader source switches and formatting rules.
Sprite's complete non-default switch is 1, 2, 3, 5, 9, 10, 11, 13, 14, 15,
17, 19–23, 25–29, 37, 41, 48, 69–71, 106, 107, 109, 110, 115, 117–119 and
125; 9 and 13 only log that 60-picture minute/second artwork is unsupported,
while the other listed IDs reach selector logic.

Three readings of `+0x20` were derived from one record each, then tested against
every matching record in both files.

### Hand: `+0x20` is a rotation pivot — **proven, 14/14**

Reading `+0x20` as `(pivot_y << 16) | pivot_x` and adding it to the record's
`x,y` lands on `(128, 201)` — the exact centre of the 256 × 402 panel — for every
Hand record in the two-file reference set (14/14).

| Entry | Seq | x, y | `+0x20` | pivot | sum |
| --- | ---: | --- | --- | --- | --- |
| `style0` | 1 | 120, 125 | `0x004C0008` | 8, 76 | **128, 201** |
| `style0` | 9 | 120, 85 | `0x00740008` | 8, 116 | **128, 201** |
| `style0` | 13 | 120, 81 | `0x00780008` | 8, 120 | **128, 201** |

The first type-word is `0x01680000` in all 14 records: `0x168` = 360, the sweep
in degrees. The second is the hand sprite's image-section offset.

Hand lengths above the pivot are 76, 116 and 120 px, and the 120 px sprite is the
thin red one. With the preview showing an hour hand pointing left of 10 and a
long minute hand upper-right, that orders as hour = seq 1, minute = seq 9,
second = seq 13.

### Sprite: `+0x20` is a frame count — **proven, 24/24**

`+0x20` exactly equals the number of trailing type-words, and each of those words
is a valid image-section offset. The counts are self-evidently right:

| Seq | Frames | Unique rasters | Reading |
| ---: | ---: | ---: | --- |
| 2 | 3 | 3 | hour tens — 0, 1, 2 |
| 3 | 10 | 10 | hour ones — 0–9 |
| 10 | 6 | 6 | minute tens — 0–5 |
| 11 | 10 | 10 | minute ones — 0–9 |
| 69 | 24 | 21 | weather icon set (3 frames reuse a raster) |

A digit sprite is a frame table, not an atlas: each frame is a separate 50 × 90
image record.

### Pair: `+0x20` is an alignment code — **proven, 9/9 in `00106`**

Mode 1 always accompanies a non-negative `x`; mode 3 always accompanies a
negative `x`. Read as: 1 = anchor left, `x` is an inset from the left edge;
3 = anchor right, `x` is a negative inset from the right edge.

That reading is right for these nine records and is the special case of a
general rule — see [the alignment fields](#alignment-a-widget-can-be-positioned-against-another-widget)
below. The halfword is an alignment *code*, the one beside it names the widget
the offsets are measured from, and every face in these two containers happens to
align everything to a full-panel background sitting at the origin, which is
exactly when "inset from the panel edge" and "inset from the target's edge" are
the same arithmetic.

| Seq | x, y | Mode | Corner | Preview shows |
| ---: | --- | ---: | --- | --- |
| 29 | 16, 20 | 1 | top-left | `3457` |
| 41 | −17, 20 | 3 | top-right | `89` |
| 48 | 16, 328 | 1 | bottom-left | `350` |
| 72 | −14, 328 | 3 | bottom-right | `53` |

Combined with the label groups in §5, that fixes seq 29 = steps, 41 = bpm,
48 = kcal, 72 = floors, 5 = am/pm. Both `00046` Pair widgets use mode 0 with
positive coordinates, so mode 0 reads as plain absolute placement.

A later pass over the whole catalogue independently confirms those readings and
also settles 37 = battery and 71 = active time. Position plus label group had
already settled the four IDs present here.

### Alignment: a widget can be positioned against another widget

Four types carry two extra halfwords — an alignment code and the global index of
another widget — at `+0x1C`/`+0x1E` for Static and Hand, and at `+0x20`/`+0x22`
for Pair and Comp. `0xFFFF` in the code disables the pair and makes `x`/`y`
panel coordinates. Anything else makes them **offsets from the named widget's
rectangle**:

| Code | Where the offsets are measured from |
| ---: | --- |
| 0, 1 | the target's top-left corner |
| 2 | the middle of the target's top edge, so `x` shifts a centred widget |
| 3 | the target's top-right corner, so a negative `x` insets it |

Two things make this field easy to get wrong, and both have been got wrong here:

* **It is always in use.** Not one of the 2,311 Static, Hand, Pair and Comp
  records in the catalogue sets the disabling sentinel. Codes 0, 1, 2 and 3 are
  the only ones that occur, 1,537 / 651 / 37 / 86 respectively.
* **A reference either names widget 0 or names nothing.** 1,914 records name
  index 0, which in those styles is always a full-panel background raster at the
  origin. The other 397 store 5, 10, 20, 30 or 40, which match no record in the
  style at all — a producer convention, not damage. An unresolvable reference
  falls back to the whole face, so it renders the same as panel placement, and a
  writer must leave those values alone rather than "fixing" them into references.

The consequence for editing is in
[editing contracts](#editing-contracts): a structural edit that renumbers records has to
renumber these references with them, and a widget that others are positioned
against cannot simply be removed.

A reference resolves only against an earlier record, so "names nothing" depends on where
the record sits. An appended record — a duplicate — goes after every
index, and a value that named nothing where its source sat can name a real widget there:
`00016`'s date names 20, and once duplicating it grew the face past 20, each further copy
aligned to copy #20 and was drawn off the face, as the watch would draw it. So an appended
record whose target was at or after its former index, and would now resolve, takes
`WidgetImporter.ROOT_TARGET` (`0xFFFF`), as an import does; one that still names nothing
keeps its bytes. `AppendedAlignmentTest` covers copies.

### Badge: geometry is a line segment — **proven for the one record**

The single Badge stores `x=14, y=256, w=242, h=256`. As width/height that is
nonsense — 242 × 256 overflows the panel. As a second endpoint `(242, 256)` it is
a horizontal segment from `(14, 256)` to `(242, 256)`, symmetric in a 256-wide
panel, with a final type-word of 4 for thickness and three ARGB words for colour.
That is the divider rule under the clock.

**Drawn centred, from the first endpoint** (instruction-level, AZA3). The constructor
(`0x2C10588C`) makes an LVGL `lv_line` with the stored endpoints as its points, and the
update (`0x2C1056C0`) sets the second point to `start + (end − start) × percent / 100`,
truncated toward zero, so only the filled part is drawn. A piece whose points share a row is
drawn flat over rows `y − t/2 … y + (t−1)/2`; one sharing a column, upright over columns
`x − t/2 … x + (t−1)/2`; anything else slanted. So the stored `y` of a flat line is the middle
of its thickness, not its top. Where a line may reach past the face is in
[Lines past the face](#lines-past-the-face).

### Comp: four explicit text mini-programs — **proven**

Each 100-byte record contains four 12-byte programs at `+0x24`, `+0x30`,
`+0x3C`, and `+0x48`. For a program beginning at `B`:

| Offset | Field |
| ---: | --- |
| `B+0x00` | u16 live-data source; `0xFFFF` disables the dynamic fragment, not fixed text |
| `B+0x02` | u16 fixed prefix dictionary index A, or `0xFFFF` |
| `B+0x04` | u16 fixed suffix dictionary index B, or `0xFFFF` |
| `B+0x06` | u16 dynamic dictionary base; `0xFFFF` disables dynamic output in **both** modes |
| `B+0x08` | u8 dynamic mode: 0 dictionary lookup, nonzero numeric formatting |
| `B+0x09` | u8 numeric format selector |
| `B+0x0A` | u16 ignored padding |

Each part joins **fixed-A, dynamic, fixed-B** (prefix, value, suffix). The update
loads both fixed strings before checking the source and base sentinels at
`0x2C10795E..976`; those gate dynamic output, even numeric mode. The final
`snprintf` argument setup at `0x2C107CAE..CB6` passes buffer slots **0, 2, 1**.
Reading storage order as display order previously put the degree sign before its
temperature and dropped date separators carried by fixed-only parts. The same
order is used by the permutation path at `0x2C1077C4..7D0`.
Record `+0x54..+0x57` is not read,
`+0x58` is stored AARRGGBB text colour (RGB consumed, alpha ignored), `+0x5C` is rotation in tenths of a degree,
`+0x5E` selects `font_N.bin`, `+0x60` is signed letter spacing, and `+0x62`
is a dictionary index containing a digit permutation such as `"1234"` or
`"3214"`. `+0x5F/+0x61` have no effect. A nonzero rotation draws into a
transparent RGB565+A canvas; zero uses an ordinary label. Comp is therefore authorable, but every
dictionary index and source must be designed with the locale files rather than
copied independently.

Swapping the numeric day (18) and month (21) sources of every date Comp on `00003` turned
its month-first date into day-first on a watch (2026-10-14, showed `14/10`). That run
checked English only; the permutation item at `+0x62` was left as it was, and Italian
already stores `3214` there.

Numeric selectors are exact: 0/1 use `%d`, 2–6 use `%02d` through `%06d`, and
any value at least 7 falls back to `%d`. Pair has the analogous wider table
through selector 8 (`%08d`) and falls back to `%d` at 9 or above. Pair source
116 is exceptional: it picks its own font instead of using its stored
numbered-font byte and can create a hard-coded clickable 256×201 overlay whose
destination is not customisable by the record.

## 8 Rasters

A 12-byte header, raw row-major pixels, and a 4-byte trailer. There is no
compression or filtering; format `0x0088` is palette-indexed.

| Offset | Size | Field |
| ---: | ---: | --- |
| `0x00` | 2 | width |
| `0x02` | 2 | height |
| `0x04` | 1 | format code the watch reads |
| `0x05` | 1 | high byte of the producer's `u16`; not read |
| `0x06` | 2 | reserved, zero in all 171 records |
| `0x08` | 4 | data size == `w × h × bpp + 4` |
| `0x0C` | var | pixels |
| after | 4 | trailer; excluded from the pixels and never drawn |

Formats: `0x0082` = RGB565, 2 bytes/px, little-endian half-word with R in bits
15–11, G in 10–5, B in 4–0. `0x0080` = the same half-word plus one alpha byte,
3 bytes/px. `0x0088` = a 1,024-byte, 256-entry BGRA palette followed by one
8-bit palette index per pixel. These map to GUI image-format enums 4, 5 and 10
respectively; they are the only codes in the 7,306-image style/AOD corpus.
No other code gives a smaller layout: rasters with codes `0x83`, `0x86`, `0x87`, `0x89` and
`0x8A`, written as 1-, 2- and 4-bit palette images, drew on a watch as two bytes a pixel
(probe F1, one SM-R390, 2026-11-05). The parser refuses any code but these three.
A palette entry's alpha byte is honoured: Indexed8 animation frames whose background
entry has alpha 0 showed the style background through them on a watch (2026-10-14).
An appended Static with an RGB565+A raster also blends its partial alpha over both the
background and the widgets beneath it.

**All 171 records in both files have a trailer of exactly four bytes** after
their format-specific pixel plane, with no exceptions.

The watch reads the whole declared payload but hands the drawing code
`data_size - 4`, which is what establishes that the trailer is not pixels. It
does not check the pixel-size equation itself; the writer and the analyzer do.

Image references in widget records are byte offsets **relative to the style's
image-section start**, never absolute file offsets. That is why a style entry can
be relocated wholesale without touching a single widget word.

### Inventory

| Face | Rasters | RGB565 | RGB565+A | Distinct sizes |
| --- | ---: | ---: | ---: | ---: |
| `00046` | 24 | 8 | 16 | 7 |
| `00106` | 147 | 63 | 84 | 5 |

`00046`: 5 × 256×402 backgrounds, 4 × 178×280 previews, and the hand sprites —
16×81 (hour), 16×121 (minute), 16×138 (second), plus 16×124 and a 16×16 centre
cap in the AOD style.

`00106`: 4 × 256×402 backgrounds, 4 × 178×280 previews, 84 × 26×26 weather icons
(21 unique per style × 4 styles), 50 × 50×90 digits, 5 × 30×90 colon separators.
The AOD style has no background raster at all — only ten digits and a colon.

The visual report renders all 171 decoded rasters with per-image dimensions,
format, transparency percentage and section offset. The full-resolution PNGs are
also written to disk by the analyzer (see §13).

RGB565 quantisation is lossy and irreversible — 8-bit channels are discarded to
5/6/5. The extracted PNGs are exact reconstructions of what is *stored*, not of
what was authored.

## 9 Theme mechanics

The two faces solve variants in completely different ways, and this determines
what a safe edit looks like.

### `00046` — variants live in the pixels

| Entry | Size | Widget bytes differing vs `style0` | Background |
| --- | ---: | ---: | --- |
| `style0.bin` | 222,516 | — | 256×402 RGB565, white dial |
| `style1.bin` | 222,516 | **0** | 256×402 RGB565, pink dial |
| `style2.bin` | 222,516 | 6 | 256×402 RGB565, black dial |
| `style3.bin` | 325,428 | 12 | 256×402 **RGB565+A**, dark dial |

`style0` and `style1` have **byte-identical widget sections** — they differ only
in background pixel data.

`style2` changes 6 bytes: the ARGB word of the two `Pair` widgets, flipping text
from black to white for the dark dial.

`style3` changes 12: the same colour words plus all three Hand image offsets. That
last part is *forced*. Its background is RGB565+A rather than RGB565, so the
image section carries an extra alpha plane of exactly 256 × 402 = 102,912 bytes —
and `325,428 − 222,516 = 102,912`. Every raster after the background shifts by
that amount, so every widget word pointing past it had to be rewritten. This is
the format's pointer dependency demonstrated by the vendor's own asset.

### `00106` — variants are 21 bytes

All four styles are 345,592 bytes and differ in exactly 21 widget-section bytes,
concentrated in seven 32-bit words:

- `Comp` w5 `+0x58` — accent colour of the temperature composite
- `Comp` w12 `+0x58` — accent colour of the date composite
- `Badge` w13 `+0x20`, `+0x24`, `+0x28`, `+0x2C` — divider colours
- `Pair` w14 `+0x24` — am/pm colour

| Style | Accent | File offset of the `Comp` w5 accent word |
| --- | --- | --- |
| `style0.bin` | `#75D8D6` teal | `0x079AC8` |
| `style1.bin` | `#D1E953` lime | `0x0CE0C0` |
| `style2.bin` | `#F6CAB8` peach | `0x1226B8` |
| `style3.bin` | `#B8AEFF` lavender | `0x176CB0` |

Every `00106` background is 256×402 RGB565 with only **two** distinct colours:
black plus the theme accent used for the divider line. Those four offsets plus
the matching Badge and Pair words and the two-colour background are the entire
theme palette — a complete recolour that changes no length and breaks no pointer.

## Editing contracts

### Preservation and validation

Preserve unknown bytes, original paths/order/gaps/trailers, raw record tails and
unsupported fields. Parsed values are views over those bytes. Same-size edits patch
allowlisted ranges; structural edits require classified index/pointer dependencies.
Never rewrite arbitrary integers as guessed pointers.

Canonical write order:

```text
patch payload → entry CRC-16 at directory +0x48
if length changes: update later absolute offsets (+0x40), sizes and header +0x08
recompute header CRC-16 over 0x20..EOF → header +0x10
reparse, validate style equations, emit again byte-identically
```

The header CRC covers the directory even though the tested watch ignores CRCs on
install. Whole-style relocation leaves section-relative pointers unchanged; changes
inside the image section require the declared pointer map. Download identity, bounds,
mutation selectors and schemas are checked before commit. Final delivery checks
one-byte face/sampler IDs (face 1–255, sampler 0–9), canonical filename, copied payload
size and SHA-256.

`DeliveryChecks` then refuses a well-formed container that does not describe itself
consistently:

- container version not 4;
- `setting.bin`, `preview.bin`, `aod.bin` or `style0.bin` missing or duplicated;
- entry paths, `setting.bin +0x10` and the package naming different faces;
- `setting.bin` without `LQ_WF` and its struct magic;
- `+0x34` not the number of styles present, or `+0x35` naming no style;
- more than ten styles, or styles not numbered from zero without gaps.

All 99 vendor containers and every edit the app makes pass these checks. Three things are
reported on Install and still sent: empty styles, straight Rules past the face
([Lines past the face](#lines-past-the-face)) and styles holding more pictures than any vendor
style ([Picture memory](#picture-memory)). The
`setting.bin` name slots are deliberately not checked: the watch never reads them, and
`00018` stores `"00018_Overall image(Large)"` there.

Unusual bounded vendor joins remain warnings; edit errors block commit and delivery.

### The size ceiling

`WATCH_CONTAINER_BYTE_CEILING` is **4 MiB exactly**, confirmed on an SM-R390 and
enforced by `rebuild` and `Session.validatedBytes()`. This is a settled application
constraint based on firmware behaviour, not a limit of the `u32` format fields.

The firmware states it directly. The normal `AT^WF_ADD` extractor range-checks the file
size before reading the header: `(size - 0x18561) < 0x3E7AA0`, an inclusive range of
99,681 bytes through exactly 4,194,304 (instruction-level, local firmware notes). The
smallest catalogue container is about ten times that minimum.
Oversized files can validate, transfer and be accepted while the old face remains.

Recorded background-addition runs (205,880 bytes per style):

| Face | Styles added | Container bytes | Watch result |
| --- | ---: | ---: | --- |
| `00008` | 4 | 2,332,582 | new background renders |
| `00016` | 3 | 3,776,058 | new background renders |
| `00019` | 3 | 4,365,627 | ignored; previous face remains |
| `00021` | 3 | 4,573,874 | ignored; previous face remains |

All 99 vendor containers fit; largest `00072` is 4,149,034 bytes. The measured
accept/reject interval is `4,149,034..4,365,626`; the app treats 4 MiB as settled.
`00022` is 4,117,664 bytes, only 76,640 below the ceiling: this explains its old
oversized-resize rejection, not a separate prohibition on enlarging shipped artwork.
Imports and raster growth can also cross the ceiling.

### Picture memory

The watch holds every picture a style shows in memory while the face is on screen, and a
face can run out of it well inside the size ceiling. Instruction-level, AZA3 (local firmware
notes):

- The image loader (`0x2C1043F8`) caches one payload per widget — a Sprite or an Animation
  one frame at a time — allocated at its declared size plus 64 bytes from heap 3
  (`0x2C1020E4`).
- Heap 3 is 3 MiB of PSRAM (the region table at RAM `0x200F98B4`), shared with LVGL's
  `lv_mem_alloc` and the Photos face's PNG decoding. A failed picture allocation asserts
  ("wf cache %d failed"), and so does any other failed allocation in heap 3: its
  malloc-failed hook is enabled (`vApplicationMallocFailedHook_heap6`).
- The watch draws the current face again as it starts, so a face it cannot hold restarts it
  over and over until it is reset (issue #20, "heavy media").

`PictureMemory.residentBytes` adds up each widget's largest picture plus 64. The heaviest
vendor style is `00015` style 0 at 725,188 bytes (`WATCH_PICTURE_MEMORY_PROVEN_BYTES`, pinned
by `PictureMemoryTest`; median 265,572 over 410 styles), and the moving-background probes run
on a watch reached 326,420. A 2026-11 census of every face on hand, including edited and
exported projects, found nothing heavier than `00015`. How much more a watch holds is not
known: the rest of heap 3 is used by the system at run time. Install warns about each style,
and the always-on display, above 800 KB (`WATCH_PICTURE_MEMORY_WARN_BYTES`), a margin past the
vendor figure taken by choice rather than evidence, and still sends. Photos for the Photos face
are kept small for the same pool ([Direct install](direct-install.md#photos-for-the-photos-face)).

### Identity, layout and structural edits

| Contract | Evidence / implementation |
| --- | --- |
| Panel geometry comes from the declared entry path, not image 0 | `panelSize`; `00022` starts with a 37×28 icon; `00108` styles 0–3 with a 204×204 dial |
| Backgrounds are exactly widgets drawing panel-sized rasters | Multiple layers are legal (`00076`, `00089`); `backgroundImage` may be null. A raster widget is classed as a background layer by size only when its artwork is **exactly** the panel: all 388 such layers in the catalogue are exactly 256 × 402, and artwork larger than the panel is a widget turned or added past the edges (a 200 × 400 picture turned to 45° is 424 × 424) that must stay selectable |
| Position is `origin + stored` | `WidgetLayout`, `drawLeft/drawTop`; write-back subtracts origin, never guesses from the sign |
| A widget may hang past the panel edge, except a straight Rule ([Lines past the face](#lines-past-the-face)) | Vendor faces ship it: a 2026-10 census of the 99 containers found 44 rasters on five faces (`00002`, `00016`, `00023`, `00024`, `00096`) drawn up to 11 px past an edge, plus 159 text boxes; none is wholly off. The editor's one clamp, `constrainDragCoordinate` with `offFaceKeepVisible`, keeps a tenth of the drawn outline per axis (at least 10 px, at most all of it) on the panel for drag, nudge, set nudge and typed positions, and admits a starting position already further out. Write-back and the signed 16-bit range are unchanged. On a watch (2026-10-14), a Static, a Sprite, a Value and a turned Composite each placed half off a different edge were clipped cleanly at the panel, with nothing wrapped or moved |
| Hand selection differs from rendering | `WidgetPlacement.HIDDEN` suppresses a false axis-aligned outline; hands still render and can be selected from the list |
| Exact type schemas, not a generic minimum size | All 4,034 producer records have their type's exact size; a 40-byte Composite is not a valid 100-byte record |
| Four alignment-reference fields only | Static/Hand `+0x1E`, Value/Composite `+0x22`, enabled by the adjacent code; see §7 |
| Renumber real targets, preserve unresolved producer values | `remapAlignmentTarget`; refuse removal of a widget others reference; survivor checks compare referents, not integer values |
| Original identity survives index changes | Schema-3 checkpoints persist `SessionLineage` native sources and duplicate status; operations remap current indices explicitly. Legacy migration uses `originalWidgetSources` once. Unknown originals cannot be resized. Never use raw offsets or `originalRecords[globalIndex]` as identity. |
| Source IDs are not identities | Static source is zero in 678/681 records; Sprite `(type, source)` happens to be unique in 1,486/1,518, not universally |
| Every declared raster pointer is relocated | Static `+0x20`, Sprite's exact frame-count words, Hand `words[1]`, Arc `words[4]` (30/30), LineBar `words[2]` (16/16) |
| Empty widget tables are legal while editing | Deleting the last widget keeps one raster (the smallest) so the image section survives; snapshot, import, picture and preview accept zero widgets. The firmware's style-header validator requires a nonzero count (§6), so Install sends an emptied style or AOD with a warning naming it. On a watch (2026-10-14) an emptied style installed and drew black while the always-on display kept its clock; swiping to a tile and back flashed "no watch face" for a moment |

Sign-based anchoring misplaced 62 records on ten faces (`00015`, `00016`, `00018`,
`00023`, `00027`, `00030`, `00051`, `00066`, `00089`, `00096`): 43 off-panel
primitives, 14 Values and 5 centred Composites. `WidgetCensusTest` checks zero
layout disagreements. Scanning arbitrary words as indices blocked 68% of removals
and left 18/99 faces without a removable widget; named-field checks replace it.

Identity regression cases: on `00022`, a remove/restore (when the editor offered Restore) moved the seq-10 hour sprite
to an index originally occupied by seq-37 battery; direct indexing erased the wrong
rectangle and lost the sprite. Raw-pointer comparison lost the nine identical
Statics on `00003` after image relocation. Leaving Static `+0x20` stale lost artwork
on `00010`/`00061`. Extend `CanvasIntegrityTest` for such visual failures: structural
validation alone cannot detect them.

`AodHandGeometryTest` checks rotation about `drawLeft/drawTop + pivot`, including
fixed point, direction and pixel gaps. Rotating around top-left displaced `00046`'s
hour by 8×76px and second hand by 8×120px. Use the stored `+0x24/+0x26` sweep.
`ResizedWidgetLeavesNoGhostTest` covers stale pixels; `EmptyStyleTest` covers zero records.

Removal deletes; see [Deleting widgets](#deleting-widgets). Duplication appends rather
than inserting mid-table. Unsupported operations
include arbitrary construction, middle insertion, font replacement, unknown-pointer
rewriting and universal cross-firmware conversion. Manual schema-level opportunities
are not necessarily editor features: a hand pivot, existing glyph-group reference
(valid in every locale), or declared raster pointer can be patched with schema checks,
but their arbitrary retargeting has not been device-tested. `setting.bin +0x30`
holds the face version; lowering it was observed to make the companion offer an update.
A file cannot supply a new live data source or arbitrary font program, recover lost
RGB565 precision, or safely change the panel identity/geometry. The two reference
files contain no unreferenced raster or compression stage; shrinking artwork and
bounded imported-resource deletion are separate editing mechanisms.

### Lines past the face

| Rule | Left or right edge | Top or bottom edge | Evidence |
| --- | --- | --- | --- |
| Flat | may cross | kept on the face | A flat 4 px line at `y = 0`, rows −2..1, boot-looped an SM-R390 (issue #20); at `y = 3` it drew. Flat lines past the left or right edge drew (reported 2026-11-20) |
| Upright | kept on the face | kept on the face | No vendor face has one and none has been sent |
| Slanted | may cross | may cross | Vendor lines cross every edge: `00066` from `y = 0` and to `y = 404`, `00089` from `y = 419` at 59 px |

`RuleEdges` checks every reading from 0 to 100% the way the watch computes it, so a slanted
line is reported when a low reading draws a flat piece of it past the top or bottom; none of the
22 distinct vendor Rules does. Upright pieces of slanted lines stay allowed: `00066`'s water
line draws one below the face at exactly 1%. Round caps are not counted. Why the flat line
crashes is not established: the AZA3 drawing code, run under fit3-toolkit's emulator, draws
it as rows 0–1 and writes nothing outside the screen buffer, so the fault is in something that
emulator does not run.

A straight Rule's box is centred across its line (`drawnExtents`), so a 4 px flat line goes no
higher than `y = 2`. Drag, nudge, set nudge and typed positions keep the whole box on the face
across the refused edges (`WidgetGuide.mustStayOnFaceX`/`Y`, `keepOnFace`), widened to admit a
line already further out so it can be walked back. `DeliveryChecks` reports the rest
(`linesPastEdge`): resizes, turns, imports and projects saved before the rule. Install warns
about each line by name, pointing back to Canvas, and still sends. `RuleEdgesTest` pins the
cases.

### Renumbering a face

`FaceIdentity.renumber` moves a container to another five-digit face ID at the same length.
It rewrites the two places the watch reads the ID: each entry path's `SM-R390_<id>_256x402/`
directory and `setting.bin +0x10`. The rebuild recomputes the entry and header CRCs. The name
slots (`+0x39`, `+0x79` after their lead bytes) keep the old name. The watch never reads them,
and those are exactly the bytes the T3 probes installed: `00201` and `00202`, both selectable
beside Info_4, with slots still reading `SM-R390_00006_256x402`
([recorded](direct-install.md#recorded-on-a-watch)).

Only custom faces are renumbered, once, when they are made
([architecture](architecture.md#a-custom-face)). `FaceIdentityTest` checks that:

- the renumbered template changes only the header CRC, each directory record's path and CRC,
  and `setting.bin`'s five ID bytes;
- every catalogue container renumbers to `00201`, passes `DeliveryChecks` there, and
  renumbers back byte for byte.

### Deleting numbered styles

`StructuralEditor.deleteStyles` removes any chosen numbered styles, retaining at
least one in the same relative order. It refuses unknown names and AOD. Survivors
are renamed consecutively from `style0.bin` in their original directory; their
payloads, including widgets and image pointers, remain byte-identical. Shared
fonts, dictionaries and AOD remain unchanged. Update `setting.bin +0x34` to the
survivor count and map `+0x35` to the surviving default, or zero if it was removed.
Select the corresponding complete `PreviewStream.RECORD_STRIDE` frames from
`preview.bin`; refuse noncanonical picker streams. Each deletion reclaims exactly
the style payload, one 74-byte directory record and one 99,696-byte picker frame.

Session metadata composes current-to-pristine variant identities through repeated
deletions. Remap native/donor origins; discard origins owned only by deleted styles. Pristine resizing, original-angle resets, shipped
image counts and packaged PNG lookup all resolve through that mapping. The active
style follows its survivor; deleting it selects the next survivor, otherwise the
previous one. AOD selection stays AOD. Reset restores the project's full pristine
package, including the stripped original of a custom template.

Capacity failures carry current/proposed/limit byte counts. Only the BIN ceiling
offers capacity recovery; font-slot and provenance limits do not. Confirm deletion
as an independent edit, keep the pending edit's target style, then rebuild its
review against the new container. Never reuse a previous import ticket or retry
widgets already committed in a partial batch. Partial background additions also
offer style management. Persistence and archive contracts are in
[Architecture](architecture.md#the-project-archive).

`StyleDeletionTest` sweeps corpus deletion candidates and survivor shapes, alongside
synthetic default, path and invalid-selection cases. `CanvasIntegrityTest` compares
survivor renders; repository tests cover resize/deletion, shared imported resources,
rollback, reopening, archives, copies, previews and Reset. These software checks do
not establish arbitrary style deletion on hardware. Verify middle/active removal,
remaining picker frames, AOD, wake/reboot and subsequent installs on a watch; the
existing custom-template hardware result has narrower scope.

### Arranging widget layers

Later records draw above earlier records; there is no independent z-index field.
`StructuralEditor.reorderWidget` permutes one variant's variable-length records,
renumbers globals and only the schema-named alignment references, and leaves the
image section and all other entries byte-identical. Full-panel raster widgets are
pinned: other widgets may move within the interval between them, never across them.

Before accepting, compare every resolved placement's origin, basis and mapped
referent. Refuse loss of an existing anchor or activation of a forward reference,
even if its current coordinates happen to agree with panel placement. Self references
remain self references; nonexistent producer targets remain unchanged. Unsupported
alignment codes refuse arrangement.

The repository commits the permutation with native and donor identities atomically.
Selection follows the moved widget, pending moves are cancelled, and review/thumbnail
state becomes stale. Subsequent all-style edits match pristine counterparts and map
those identities into each current table; current indices must never select siblings
after reorder. Ambiguous duplicate counterparts are skipped. Arrangement itself is
selected-variant-only, including isolated AOD.

`WidgetReorderTest` checks synthetic dependencies, mixed record sizes and corpus round
trips. `CanvasIntegrityTest` checks actual opaque overlap and unchanged
per-widget artwork. Emulator checks do not establish watch-side acceptance of changed
record order; deliberate hardware verification remains outstanding.

### Resizing a widget

`WidgetSchema.ResizeModel` drives both capability and execution:

| Mechanism | Types | 99-container records | Rule |
| --- | --- | ---: | --- |
| Raster resampling | Static, Sprite, Hand, image Arc, LineBar | 2,714 | Rewrite the shared pool in place |
| Stored geometry | Vector Arc, Rule | 159 | Same-length field patch |
| Font size | Value, Composite | 1,161 | Not offered |

The recorded census accepts 2,478/4,034 records across all 99 faces; excluded are
1,161 text records, 388 backgrounds and 7 nonuniform Sprite pools. The earlier
Sprite-only gate accepted 859 and left 36 faces without a resize. The original
RGB565+A-only resampler also excluded 620 Sprites (41%) unnecessarily.
`WidgetResizeCensusTest`, `WidgetPlacementTest` and `ResizeLadderWalkTest` cover
capability/commit agreement and multiple rungs in both directions.

- **Keep image count for a resize.** Private appended copies of a resized Sprite's
  frames produced valid files the watch ignored. The mechanism remains unresolved;
  background addition and imports prove this is not a blanket ban on adding images.
- **Resize the whole raster pool.** `rasterPool` closes over all referring widgets;
  require a uniform supported signature, no background and no mixed widget types.
  740/859 formerly resizable Sprites share frames, commonly four ways (`00022`
  hour tens references frames 2–4; units 2–11). No observed pool mixes types.
- **Scale each shared user's fields from its own pristine record.** 12/16 LineBars
  share a raster three ways and 18/469 Hands share theirs. `00028` has 84×84 and
  88×88 boxes on one pool; do not set neighbours to the selected widget's extent.
- **Read pristine entry bytes at pristine offsets.** Structural edits can change
  record offsets. `pristineFrameOrigins` resolves through widget identity; matching by image index or `(type, source)` loses origins after
  background addition or on styles with duplicate Statics, chaining resampling loss.
- **Always resample pristine pixels.** Imports use persisted donor origins; native
  records use `originalWidgetSources`. Without pristine input, current extent is
  the only available fallback, not evidence of shipped dimensions.
- **Use the original-based ladder.** `widgetResizeLadder` uses 5% steps from 20–200%,
  dropping out-of-bound rungs rather than independently clamping axes. Old off-ladder
  sizes snap in the requested direction. Never multiply the current size: 60→52→58
  drifts, and independent clamping turned 57×68 into 128×128.
- **Bounds are maxima, not additions.** Per axis, `widgetResizeLimit` is
  `max(128, shippedExtent)` for rasters and `max(512, shippedExtent)` for geometry.
  The original rung remains reachable, subject to total size after other edits.
  Returning to original dimensions restores original frame lengths and samples.
- **Shrinking averages; growth interpolates.** `RasterResampler` uses area-weighted
  colour on shrink and bilinear growth, weighted by alpha to avoid dark fringes.
  Transparent output stores black; unchanged dimensions return unchanged samples.
  Indexed8 retains nearest-neighbour indices because its palette is fixed.
  `RasterResamplerTest` pins the sample and alpha behaviour.

Type-specific geometry:

| Type | Fields that follow size |
| --- | --- |
| Static / Sprite | No authoritative stored extent; raster dimensions determine it |
| Hand | Scale pristine pivot, compensate `x/y` to keep the rotation centre fixed; 448/469 pivots lie at artwork's horizontal centre |
| Image Arc / LineBar | Scale raster by requested **box ratio**, not to box dimensions; native-size raster is centred in the box (`00108`: 204px ring in 256px box, matching a 256px raster inset 26px) |
| LineBar | `+0x30` thickness equals height in all 16 records and scales with it; firmware uses it for corner radius |
| Rule | Scale signed endpoint vector and thickness, preserving reversed/zero spans; use requested thickness-axis extent to avoid double rounding |
| Vector Arc | Resize box, preserve independent `+0x40` stroke width; `00108` has one box with three thicknesses |

52/84 Rules have reversed endpoints; 32 are horizontal. Leaving thickness unchanged
stranded 56/84 off the ladder (`00049` on its second tap). Field-only resizes add no
bytes or raster pointers. A 400×400 vendor arc also proves the panel is not their bound.

Text box size does not resize text: `00005` stores a Composite as 180×40 and 180×60
but renders identical 129×39 text at (63,360). Only 32/1,161 box heights equal font
size (median ratio 1.2). Font size lives at binding `+0x58`; 122/180 bindings serve
one widget per style, 58 serve 2–5, and 32 are shared between numbered styles and
AOD. Changing one needs a separate shared-resource model and supported-family sizes.
The preview approximates ROM fonts with Android fonts; it does not justify box-only scaling.

### Rotating widgets

`WidgetSchema.RotationModel` declares which records store a turnable angle; Static and
Sprite artwork is turned by redrawing it (below). Text, line and arc rotations are
same-size field patches: no raster, pointer, resource or image count changes, both CRC
layers are rebuilt and the result validates. Requests are absolute angles;
selected-style matching is strict and requested siblings are best effort, each keeping
its own length, range, text or artwork. AOD and imports remain variant-local.

| Type | Mechanism | What turns | Census (99 faces) |
| --- | --- | --- | ---: |
| Composite | `NativeAngle(+0x5C)` | Native tenths-degree angle; text, layout and resources unchanged | 427 records |
| Rule | `Endpoints` | Endpoint vector about its midpoint, whole degrees | 84 (52 diagonal: `00004`, `00066`, `00089`, `00105`) |
| Vector arc | `AngleRange(+0x28, +0x2A)` | Start and end together, whole degrees | 71 of 75 |
| Static, Sprite | Redrawn artwork | Pool resampled from its originals into the turned bounds, whole degrees | 293 Statics and 1,518 Sprites off the background, RGB565 or RGB565+A |

**Only Composite stores an angle.** Face `00105` looks fully rotated, but its tilted digits
and colon are Sprite and Static frames whose *artwork* is drawn tilted, laid out on a
staggered diagonal; its icons and dim track lines are painted into the background raster;
its bright progress lines are Rules; its text is Composite. `00023`'s italic digits are
likewise drawn italic. A Hand's `+0x24/+0x26` angles map the live reading onto the dial,
so changing them makes the hand show the wrong value. An image arc stores an orientation
beside a texture raster; whether that texture turns with it is unproven, so neither is
offered.

#### Composite text

Reads retain raw vendor values; requests normalize to `[0, 3600)`. The original
native/donor angle survives reopening and is offered as Reset rotation. Payload identity
excludes this mutable angle while retaining the neighbouring fields.

Nonzero angles draw the text into a **transparent canvas** the size of the stored
box, rotated about its integer centre. The constructor sets GUI image format 5
(RGB565+A, `w × h × 3` bytes) at `0x2C107F5C`, and every update clears it to opacity 0
(`0x2C107CF6`, colour 0 and opacity 0) before drawing the text, so only the glyphs cover
the face. Three bytes per pixel is RGB565 plus alpha, not an opaque RGB888 box. This is
instruction-level evidence; turned text has not been checked on a watch. The preview
mirrors it with an approximate Android font. Shared rotation geometry supplies rendered
bounds, selection outlines, hit tests and drag/nudge clamps without changing the
stored layout box or alignment origin. Off-panel starting positions can still be
moved gradually inward.

The editor limits each newly rotated box to 102,912 pixels (308,736 canvas bytes)
and at most 1,024 pixels per side. This is an editor allocation policy, **not a
measured total watch RAM budget**. Oversized boxes can still be set to zero.

#### Rules

A Rule has no angle field: its direction is that of `x,y → +0x1C/+0x1E`, reported in whole
degrees because integer endpoints cannot hold a finer angle on a panel-sized line. A turn
rewrites both endpoints about their midpoint (kept to half a pixel) and keeps the colour
and the `+0x31` flag byte.

Rotation and resize share `RuleGeometry` and one reference: **the pristine line turned to
the current direction**. Resize scales that span rather than the raw pristine one, so a
resize no longer undoes a turn; a turn lands on the resize rung the line is on now, so a
line at 85% stays at 85% of its shipped length. The guide reports that reference's extent
as `originalWidth/Height`, so `widgetResizeLadder` and the format layer agree on every rung.
A shrunk diagonal's integer direction wanders by degrees with nobody turning it, so a
direction within rounding of the pristine one counts as unturned. A resize keeps the start
point and a turn keeps the midpoint, so a turn–resize–turn sequence can shift a line by up
to half its change in length while its shape returns exactly.

#### Vector arcs

The new start is the requested angle in `[0, 360)` and the end keeps the stored distance,
so Reset writes back the vendor's exact pair — `(270, 630)` turned to 285° is `(285, 645)`.
45 catalogue arcs store that full ring; the largest end the editor writes is 719. The four
decreasing pairs, `(350, 110)`, are not offered: the preview reads them as a wrapped 120°,
which the firmware has not been shown to share.

#### Static and Sprite artwork

No image record holds an angle, so a turn redraws the pixels and the app records the
angle itself (`SessionLineage.artworkTurns`; persistence in
[Architecture](architecture.md#the-project-archive)). The redraw follows resize's contract:

- **Always from the originals.** Each frame is resampled with `RasterResampler` from its
  pristine origin to the turned content's size, then turned by `RasterResampler.turn` into
  the box `artworkBounds` gives. Quarter turns are exact permutations; other angles use
  premultiplied bilinear sampling, so edges fade into transparent corners. Turning the last
  result instead would compound blur and grow transparent margins on every tap.
- **Opaque artwork turns too.** A turn uncovers corners outside the artwork. Quarter
  turns of plain RGB565 (74 Statics, 640 Sprites) are exact permutations and stay RGB565 at
  the same size. Any other angle stores the pool as RGB565+A: the picture's own rectangle
  keeps alpha 255, so it turns exactly as it drew — black box and all — and only the
  uncovered corners are clear. The watch takes each image's format from its own header
  (GUI image-format enums 4/5/10), and `00046` ships one Static as RGB565 in three styles
  and RGB565+A in the fourth, so a widget does not depend on its raster's format. The
  frames grow by half again; `rebuild` still holds 4 MiB. Turning back to zero restores the
  original format and bytes. Indexed8 cannot blend; backgrounds, Hands and frames without
  originals are refused.
- **The whole pool, in place.** Every widget sharing the frames turns with them (`00105`'s
  four time digits share ten frames), image count and pointer mapping are asserted, and
  `rebuild` holds the 4 MiB ceiling. Each widget keeps its visual centre: stored positions
  are re-solved through `WidgetLayout`, because alignment codes 2 and 3 measure from the
  widget's own width and pool members can be aligned to one another. The half of the growth
  truncates toward zero, so turn-and-back returns the exact position.
- **Turn and resize compose.** The resize ladder of turned artwork is of the turned
  original's bounds; the guide reports them as `originalWidth/Height`. A resize redraws at
  the saved turn, and a turn lands on the rung the pool is on now. Turning back to zero at
  full size reproduces the shipped bytes.
- **Keyed by artwork.** The turn is saved under the original variant and lowest original
  image index, or the import origin, so widget deletion, duplication and reordering
  keep it. Saving one moves the project to checkpoint/archive schema 4.

A turned digit turns in place: the time does not swing as a group about a common centre.
A resize keeps the top-left and a turn keeps the centre, so mixing them moves a widget —
an 80 px picture turned 45°, halved, then turned back sits about 9 px from where it began —
while the artwork itself stays exact.

A turn keeps the resize rung: the same percentage of the original, now turned. A widget
enlarged near its limit may not fit that rung at the new angle, and then takes the largest
rung that does instead of being refused. With every style requested, each sibling is
resized to the selected rung's percentage of *its own* turned original, because turns are
style-local and the selected style's pixel size would squash a sibling turned differently.

`WidgetRotationTest` turns every catalogue Rule and arc and back, and walks each Rule a
rung down while turned. `ArtworkTurnTest` covers quarter and arbitrary turns, aligned and
shared widgets, opaque pictures, refusals and resize while turned, and turns 168 distinct
artwork pools in the first style of the 99 faces and back to their shipped bytes. `CanvasIntegrityTest`
checks a turned line, arc or picture changes only pixels inside rectangles that changed,
and that a widget pushed to the off-panel limit past each edge keeps its artwork and changes
only pixels inside rectangles that moved.
Rotation editing has software/corpus/emulator coverage; physical-watch checks of changed
live text, clipping, turned lines, arcs and artwork, and wake behaviour remain unperformed.
Resized artwork with new dimensions is accepted on hardware; turned artwork, including an
opaque pool stored with alpha, has not been sent.

### Recolouring widgets

`WidgetSchema.ColorModel` declares where a type's colour is. Every colour is one whole
AARRGGBB word; the firmware converts its RGB to RGB565 (`0x2C106428`) and never reads the
alpha byte, so any opaque RGB is a valid colour and the watch shows it at 16-bit depth.
Vendor styles use arbitrary values (`00106`: teal, lime, peach and lavender accents).

| Type | Colour read | Copies kept equal | Unread, left alone |
| --- | --- | --- | --- |
| Pair (live text) | `+0x24` | — | — |
| Composite text | `+0x58` | — | — |
| Rule | `+0x28` | `+0x2C` (all 84) | `+0x20`, `+0x24` |
| Vector arc | `+0x34` | `+0x38` (all 75) | track `+0x2C`, `+0x30` |

All 1,320 of these colour words in the 99-face catalogue are opaque. A recolour is a
same-size patch: the colour word, plus each copy that still equals it before the edit, so a
record that broke the convention keeps its own bytes. The requested colour must be opaque;
the selected record must carry an opaque colour word, and a sibling style that does not is
skipped. Image widgets have no colour field. A picture added as a widget takes a colour only
while it is placed, baked into its pixels ([Adding a picture](#adding-a-picture)).

Colour is not identity: `payloadKey` masks colour words as it masks angles. Reset returns
**each style in scope to its own original** — the import baseline, or the original (or
duplicate source) saved in `SessionLineage` — because styles often differ only in colour.
An older rule refused colour to any Pair sharing a sequence with another in its style (74
of 734); edits match by index, type, sequence and position, so those are colourable now.

`WidgetColorTest` patches each type on synthetic records, checks copies, refusals and
identity, and recolours every colourable widget in the first style of the 99 faces and back
to its shipped bytes. `CanvasIntegrityTest` checks a recolour changes only that widget's
pixels. Pair colour is hardware-proven; Composite, Rule and arc colour have not been sent.

### Adding or replacing backgrounds

Fourteen faces lack backgrounds in every style; `00011`/`00108` lack them in some.
Replacement/tint edits styles that have a background, failing only if none does. A
whole-face replacement also gives each bare style in it one by the addition below, as many
as fit, selected first, so All styles writes every style even after Remove background.

**Removal.** `StructuralEditor.deleteBackground` deletes a style's still background outright:
its Static and its raster, leaving the style as the faces that ship without one are. Widgets
positioned against it are positioned against a panel-sized rectangle at the origin — the
whole face — so their references become `WidgetImporter.ROOT_TARGET`, which names nothing and
falls back to the whole face. It applies only where one Static at the panel's origin draws
the raster and it is not the style's only raster (`deletableBackground`; see
[Deleting widgets](#deleting-widgets) for why a section is never emptied); anything else is
painted black through the same-size replacement, as Remove did before. `CanvasIntegrityTest`
deletes all 380 catalogue style and AOD backgrounds: each draws pixel for pixel what painting
it black draws, frees exactly its Static and raster (`deletedBackgroundBytes`), and leaves
every other entry byte-identical. Not yet sent to a watch; the result is the shape of the
fourteen faces without a background.

**Scope.** Replacement, addition and import write every style by default, as they always
did. **This style only** (`thisStyleOnly`) writes the selected style alone: a replacement
needs that style to carry a background, and a style painting onto black is *given* one, by
the addition below, even while its siblings carry theirs, which the whole-face edit cannot do
on `00011`/`00108`. AOD is always its own scope either way. `BackgroundScopeRepositoryTest`
checks every other entry stays byte-identical on `00112` and `00108`, for import too. `FaceEditor.tintBackgrounds` maps each current sample to the tint colour
scaled by its luminance, so tints compound and darken with every application; the app does
not offer it. Colour is offered only while a new image is placed (`ImagePlacement.tint`):
the picked picture's decoded pixels are recoloured once by the same rule (`tintedColor`)
before encoding, so nothing compounds; a picture added as a widget takes the same control.
`backgroundStyles` describes actual targets before image selection.
RGB565+A replacement changes colour only: preserve the rounded-corner mask (656 of
102,912 pixels on `00003`). Indexed replacement requantizes colour and opacity;
`00002` style0 is the sole indexed raster in the 99-container catalogue.
`BackgroundReplacementSweepTest` covers mask preservation and indexed replacement.

`addBackgrounds` appends a panel-sized RGB565 raster and inserts its 40-byte Static
at widget index 0, remapping named alignment references. Recorded producer evidence:

| Observation | Count |
| --- | ---: |
| Background drawn by ordinal 0, 40-byte Static, raster pointer at `+0x20` | 348/348 style entries |
| `x=y=w=h=0`, source 0 | 264/348 (remaining widths are 1) |
| Record begins `01 00 00 00`, otherwise zero | 347/348 |
| RGB565 background | 309/348 |
| Four zero raster trailer bytes | 6,315/6,315 in this style-background audit |

Append the raster, never insert at image 0: that preserves every existing relative
offset including zero. Inserting first caused `00019`'s day-of-week Value to disappear
on a watch while the date worked; both had zero `words[3..4]`. Static `words[0]`, Pair
colour words and zero Comp fields can coincide with image offset zero without being
pointers. `AddBackgroundTest` pins every original offset's referent.

`backgroundStylesThatFit` selects as many missing backgrounds as fit, selected style
first. Of 16 eligible faces, ten fit all styles; five fit some (`00007`, `00019`,
`00021`, `00024`, `00104`); `00022` fits none. See the hardware table above.

`BackgroundImporter` copies the donor variant's primary `backgroundImage` resource,
never its composed preview, widgets or extra full-panel artwork. A missing background
is unavailable; a differing panel size is refused. Source transparency is flattened
against black before the existing encoder runs, preserving the target RGB565+A mask;
Indexed8 keeps the existing opaque requantization policy. Replacement keeps container
size and image counts. On a completely bare scope, addition uses the same bounded,
selected-first targets above. AOD is its own scope. Review renders the encoded candidate
and lists changed/skipped variants; applying requires the same session, container,
selected variant and donor handle. Donor pixels are self-contained after commit.
Repository tests cover stale reviews, cancellation, rollback, reopen and imported
origins; `CanvasIntegrityTest` checks isolated source pixels and unchanged widget
layers. Emulator verification is separate from physical-watch acceptance of this flow.

### Adding a widget from another face

`WidgetImporter` appends a record plus its named resource closure, retaining donor
position and live source. Nine producer types are supported: Static, Sprite, Hand,
Value, Composite, vector Arc, Rule, image Arc and LineBar. Full-panel backgrounds
use the background path. Other constructors have no producer samples.

| Resource | Import contract |
| --- | --- |
| Rasters | Follow `WidgetSchema` pointers, including every frame. Preserve sharing within one import; separate imports get independent pools; duplicates share |
| Alignment | Resolve donor geometry, rebase against panel with target `0xFFFF`, retain code for justification. Widget-count bound keeps that target unreachable |
| Fonts | Reuse a binding that draws alike: the same 72 selectors and pixel size; the unread role name is ignored. Otherwise overwrite an appended binding nothing names any more (`FontSlots`), otherwise append; at most ten. Synchronize all variant font counts without changing their widgets/rasters |
| Dictionaries | Preserve target prefix, append donor tables; missing locale uses corresponding English table or refuses. Rebase actual references, never Composite numeric presence flags |

Refuse unknown alignment, unsupported dynamic indexing, incomplete resources,
invalid UTF-8, mismatched panels, exhausted font/index space or size/provenance budget.
Value source 116 is specifically refused: its constructor bypasses numbered fonts
and can create an undescribable fixed clickable overlay. `WidgetImporterTest`
covers supported types, locales, independent pools, pristine resize and refusals.

Imports and later edits to imports stay variant-local even if apply-all is requested.
Native sibling matching skips imported records. Origins and archive/checkpoint rules
live in [Architecture](architecture.md#the-project-archive).

A preview ticket binds session, donor, variant and target container **identity**.
Only one pending ticket exists; preview clears the previous ticket, and each commit
replaces the container. Batch import therefore previews then commits one widget at
a time in one `WidgetImportViewModel.addPicks` run, not one cancellable run per item.
Costs for a set are lower-bound estimates, not a fit guarantee. Stop on first failure;
prior successful commits remain saved and the UI reports partial results. A review
set composes donor layers in pick order; copied pixels and checked donor-position
invariance make its z-order/placement match the successive commits.

### Adding a picture

`PictureWidget.insert` adds a picked picture as an import in every way the rest of the
editor sees: one 40-byte Static appended to the
selected variant's table (alignment code 0, target `0xFFFF`, source and interaction flag
zero) and its raster appended after every existing image. The insert checks that every
earlier record and image is byte-identical afterwards, and that the new widget is a
canvas widget at the expected place and size.

| Rule | Contract |
| --- | --- |
| Raster | `IMAGE_RGB565` when every pixel is opaque, otherwise `IMAGE_RGB565_ALPHA`; a fully transparent pixel stores black; 4-byte zero trailer. Appended RGB565+A pictures with soft edges blend on the watch (probe T7, 2026-10-14) |
| Baseline | The picture fitted within the panel width and one pixel less than its height, never enlarged. It is saved as a one-record entry, like an import's, and every resize and turn is drawn from it. A colour chosen while placing it (`tintedColor`: by brightness, alpha and near-black kept) is baked into the baseline, so resizes and turns keep it |
| Size and place | A rung of the baseline's resize ladder, sampled with `RasterResampler` exactly as a resize to that rung would be (`PictureWidgetTest` compares the bytes), with its top-left where it was placed |
| Never a background | Covering the whole panel both ways is refused; the baseline rule makes it impossible. With the exact-size rule above, turning or enlarging past the panel keeps it a widget |
| Cost | `PictureWidget.addedBytes`: 40 + 12 + w × h × (2 or 3) + 4, equal to the container's growth (tested). Growth past the 4 MiB ceiling is refused by `rebuild` |
| Provenance | `WidgetImportOrigin.kind` `PICTURE` with an empty face ID, validated as exactly one Static placed on the panel. Donor origins omit `kind`, so their JSON is unchanged |

Deleting a picture uses the imported deletion below and gives back the face it was;
deleting the last one drops a table of nothing but pictures, so the project returns to
checkpoint schema 3 or 4. The checkpoint and archive schema rules are in
[Architecture](architecture.md#the-project-archive). An added picture on a watch is
covered by T7's mechanics, not yet by a session adding one through the app.

Text is added as a picture, so nothing above changes for it. `AndroidTextSource` draws it
on the phone, in a phone font by family name or a picked TTF/OTF (copied to private cache,
loaded and deleted). It is drawn white on clear, each line centred, and cropped to its ink;
the colour control tints it like any white picture. The watch is sent pixels, never a font,
so any font works and the words no longer follow the watch's language.

A **label** is a Value on reading 0 that names a dictionary word
(`WidgetTextResources.label`). A 2026-10 census found 105 on 13 of the 99 catalogue faces,
one on an always-on display, none an alignment target. Edit widget can replace one with
its word drawn as text: the picture is added, then the label is removed to Removed, under
one undo group.

### Drawing the clock in another font

A clock drawn as pictures — a Sprite whose frame *n* shows the digit *n*, or the *n*th
weekday counted from Monday — can be drawn again in any font and still tell the time
(`ClockDigits`). A 2026-10 census of the 99 catalogue faces, every style and always-on
display, found hours and minutes drawn this way (sources 2/3/10/11) on 66 faces, seconds
(14/15), a second time zone (106/107/109/110) and the weekday (17, seven frames) on one face
each, and no date, month or AM/PM: those are watch-written text everywhere, so they are not
offered. 1,375 of the 1,518 Sprites share frames, usually all four time digits one 0–9 set.
None is Indexed8; 47% are opaque RGB565, and every opaque frame's four corners agree on one
box colour (black on 393 sets) except one always-on display's.

| Rule | Contract |
| --- | --- |
| Which sets | Every widget reaching the raster pool is a Sprite on one of those sources; digits have at most 10 frames, a weekday exactly 7; each frame's position agrees across the widgets that name it; one size and format, RGB565 or RGB565+A, proven trailer; never the background |
| The colon | A Static is no reading, so the colon is recognised by place and shape: centred between the hour's units and the minute's tens and level with them, its one picture drawn only by Statics, inked as exactly two blobs one above the other. It goes with hours and minutes, drawn at their text size and centred where the old one was. All 26 colons in the catalogue's first styles pass, including a tilted one and one on a box stored with alpha; nothing else between the digits does |
| The originals are replaced | The font draws each *original* frame again at its own size and format: one colour at the glyph's coverage, clear around it, or, when the frame paints a box (its commonest corner colour is opaque, as every RGB565 frame's is), blended over that box. Same size and format, so it is a pure sample replacement, and no byte is added |
| The face | Drawn from those originals at the pool's present size and turn by the frame writer a turn uses (`StructuralEditor.redrawArtwork`). Lengths, image count, pointers and positions are asserted unchanged |
| Kept | `SessionLineage.artworkFonts`, keyed like a turn: the font's name, the colour and each original frame's 8-bit coverage, deflated and base64. `ClockDigits.overlay` lays it over the pristine entry wherever originals are read, so every later resize and turn draws the new digits. The font file is never kept |
| Reset | Dropping the drawing and redrawing from the vendor frames: at full size and no turn, the shipped bytes |
| Fit | The glyphs fill the box the face's own glyphs inked (every frame's coverage of at least a quarter, per style, part and frame size): as tall, centred on it, each glyph centred across it, smaller when the widest would not fit the frame |
| Colour | Each set keeps its own: its saved drawing's, or the mean of its own glyphs' most solid ink. Or one colour for all |

`ClockDigitsTest` redraws every set in each catalogue face's first style and always-on
display (227, 52 of them colons) and draws it back to the shipped bytes. It checks that a resize, a turn and a
reset after a drawing draw from the right originals. On a watch (one SM-R390, 2026-10-26) a
clock redrawn in another font installed and worked; which kinds of set that covered (boxed or
clear digits, a colon, a weekday) was not recorded.

### Adding a moving background

`MovingBackgroundEditor.insert` adds a GIF's frames as one type-4 Animation that plays under
every widget of the selected variant (a numbered style or the always-on display).
`GifDecoder` composites the frames as a viewer shows them. `AnimationTiming` turns the
delays into the record's period and frame table, and the repository places every frame
like a still background.

| Rule | Contract |
| --- | --- |
| Frames | One `IMAGE_INDEXED8` raster per stored frame at the panel rectangle the placed picture covers (`movingBackgroundBounds`: its `placedRect` rounded outward and cut to the panel), a 256-colour median-cut palette (`IndexedImage.quantize`), a byte a pixel, zero trailer. Translucent pixels are laid over black first. The rest of the panel is black, the still background deleted when one is added, so it is not stored. A kept frame with exactly the same source pixels as an earlier kept one is not stored again; its entries name the earlier raster (`AnimationSource.firstOf`, `AnimationPlan.kept` against `frames`), which the watch plays (P1). Appended after every existing image, so nothing moves |
| Record | Type 4, `+0x0C` index and size, mode 0, `+0x24` table length (≤ 255), `+0x25` repeat `0xFF`, `+0x26` period in ms, then one pointer an entry. A frame held for several periods is several entries naming one raster. Full-panel frames: position 0,0 and nothing else set, byte for byte as before. Smaller frames: the rectangle's corner at `+0x18/+0x1A` and `"BKGD"` in `+0x1C..+0x1F`, which the firmware never reads (`ANIMATION_BACKGROUND_TAG`), because the size no longer says it is a background. Confirmed on a watch below |
| Fit | CONTAIN, COVER and STRETCH as for a still background, and NATIVE, the picture's own pixels one to one at zoom 1 with its corner on a whole pixel. NATIVE is offered only here and never remembered as the preferred fit. The frame step is chosen again for the new rectangle whenever the fit changes |
| Timing | Delays under 20 ms count as 100 ms; a dropped frame's time goes to the frame kept before it; the period is the delays' GCD, falling back to the average with one entry a frame past 255 entries. The watch loops it whatever `+0x25` says (T1b), and plays it about 3× slower on the always-on display (T1e) |
| Layer | Directly above the variant's last full-panel layer, or index 0 on a bare one; every later record moves up one and named alignment targets are renumbered. The insert checks every earlier record draws identical artwork at an identical place, and that the new record names exactly its own frames in table order |
| Not "the" background | `FaceRecordParser.backgroundImage` skips rasters only an Animation draws, so Replace, tint and import edit the still background (or report none) and never one frame. Its guide is still `BACKGROUND` (by size, or by the tag for smaller frames), so Arrange pins it, it is never counted as a moving picture, and the widget overlay drawn over a background being placed leaves it out |
| Cost | `animationAddedBytes`: stored frames × (12 + 1024 + w × h + 4) + 40 + 4 × entries at the stored rectangle, equal to the growth (tested); 103,952 bytes a frame at 256 × 402, 8,540 at a 100 × 75 GIF's own size. One a variant: a new moving, still or imported background deletes it in the same commit, its room counted free (tested). Adding one deletes the variant's still background in the same commit, as Remove background does, its room counted free too (`EditorSnapshot.stillBackgroundBytes`), so deleting it later leaves none |
| Provenance | None new: an added widget with no original (`NativeWidgetOrigin()`), as an added still background is. Removing it deletes the record and every frame only it drew; Undo brings it back |

`MovingBackgroundEditorTest` adds one to the first style of every catalogue face that has
room and removes it again byte for byte.

A video becomes the same frames: `AndroidVideoSource` reads a clip of it (`VideoClip`: ten
frames a second) with the platform's `MediaMetadataRetriever`, upright and just large enough
to cover the panel, into a cache file at three bytes a pixel (`CachedVideoFrames`; how long
it is kept is in the [architecture](architecture.md)). Where the video gives its frame count it is read in one pass, runs of
consecutive frames with the one nearest each sample time kept (`VideoFramePlan`,
`getFramesAtIndex`); otherwise, or if that fails, one frame at a time (`OPTION_CLOSEST`),
which decodes from a keyframe for every frame. A frame that cannot be decoded repeats the one
before it, so a frame's position always says its time. Each frame then lasts 100 ms; nothing
else differs from a GIF.

Both are added a part at a time (`AnimationParts`), a `VideoClip` on the source's own
timeline. The editor opens at every frame of the longest part from the start that fits the
room at what a frame costs, and fits the longest part again whenever the frames kept, the fit
or the start change; Shorter and Longer then trim it, Longer no further than fits. A GIF's
part is cut from frames already decoded, a frame belonging to it when it starts inside it at
the frame nearest the half second asked for. A video is read once when it is picked, all one
read takes from its start (`VideoClip.window`, after `WatchFaceRepository.probeVideo`), and
every later change is cut from those frames; only a start past them, or a part from a later
start whose every frame read fits, is read again. Both count repeats exactly
(`AnimationParts.fittingFrames`). A GIF under a
second (`AnimationParts.MIN_GIF_MS`) or of two frames is kept whole, at the smallest step that
fits, as every source was before parts. A pinch, Size, Reset or a drag partly off the face
changes what a frame costs, and fits the part again too, cut from the frames read and never
reading, so the part and how far Longer goes always match the room.

Neither source has a frame or length cap of its own. `GifDecoder` stops at 64 MiB of decoded
ARGB frames, and the GIF file itself is read up to 32 MiB. One video read takes at most a
minute (`VideoClip.MAX_READ_MS`) and 256 MiB of cached frames (`MAX_CACHED_BYTES`): all of
the minute for a portrait video, about 31 s of a landscape 1080p one read at 715 × 402.
What is kept is then decided by the record and the container: the table holds at most 255
entries, so a part keeping every frame is at most 255 frames long, and every 2nd frame
doubles that.

**On a watch** (one SM-R390, 2026-10-22; probes from `MovingBackgroundProbesTest` and the
app's own flow), every case played as the Canvas showed it:

- on a custom face, one frame named by four table entries was held four times as long: ten
  loops took 27–28 s against 2.75 s a loop, and it restarted at its first frame on wake;
- above `00046`'s still background, with no widget missing or moved;
- on the always-on display, period 500 ran at the expected 1.5 s a frame. With T1e's
  1000 ms at about 3 s, that supports a 3× multiplier rather than a fixed floor;
- 25 full-panel frames at 100 ms played smoothly under a moving picture;
- a background added in the app from a GIF, and one from a video clip.

**Smaller frames on a watch** (one SM-R390, 2026-11-05; probes P1–P4 from
`FramePackingProbesTest`, after the same flow in the app on an emulator): a moving background
stored at a rectangle draws at its corner, under the time with black around it, on
a custom face and over `00046`'s still background under its hands, in a style and on the
always-on display; one raster named twice and out of order in the table plays. A 100 × 75 GIF
at NATIVE kept all 200 frames in 2.06 MB and played smoothly; at CONTAIN across the width it
kept every 3rd frame in 3.71 MB.

**Several Animations do not stay in step** (same watch and day, probes T1–T5). A full-panel
sweep cut into tiles, one Animation each with the same table and period, played straight
after a restart, but entering the face from the picker started a later group of
records about 75 ms behind an earlier one, for good: 24 tiles in row order broke across the
face at the record boundary, the same tiles in column order broke down it, and 6 full-width
strips broke too. 24 tiles advanced about every 150 ms against a stored 100, 48 crawled, and
one full-panel Animation was smooth. So a picture is never split across Animations: tiles
sharing rasters, which would have stored a flat GIF 2–4× smaller, are not used.

### Adding a moving picture

`MovingPicture.insert` adds a GIF or video clip as a widget: one type-4 Animation on top of
the selected variant, drawing frames of its own.

| Rule | Contract |
| --- | --- |
| Frames | One `IMAGE_INDEXED8` raster per kept frame at the chosen size. When any pixel is under half alpha, palette entry 0 is clear (all four bytes zero) and those pixels take it; the other 255 entries are median cut (`IndexedImage.quantizeWithClear`). T1d proved an alpha-0 entry draws through; partial palette alpha is unproven, so nothing between is written. Appended after every existing image |
| Record | As a moving background's, with its position at `+0x18/+0x1A`: panel coordinates, since an Animation has no alignment fields (the T1 probes' 64 px animation played at 96, 200) |
| Layer | Appended: the last record, so it draws on top and nothing is renumbered. The insert checks every existing record and image byte is unchanged and the new guide sits at the requested place and size |
| Size | Chosen before adding, from the picture ladder; the frames are resampled once from the source. Refused when it would cover the whole panel both ways (it would read as a background). `WidgetSchema.ANIMATION.resize` stays null, so it is not resized once added |
| Provenance | None new, as for a moving background. The snapshot recognises one from its record (type 4, no original, not full-panel) and reports `AddedWidgetKind.MOVING_PICTURE`, which is never written into import origins (a table claiming one is refused). Remove deletes it with the frames no other record draws: a duplicate shares them |

`MovingPictureTest` adds one to the first style of every catalogue face and removes it byte
for byte. On a watch (2026-10-22), two over `00112`'s widgets each played at its own
period and showed the face through their clear pixels. The one hanging 40 px past the
right edge played smoothly and was clipped cleanly at the panel, not wrapped, as T2's
Static, Sprite, Value and Composite overhangs were. Moving pictures added in the app, from a GIF and from a video, played over
a moving background.

The canvas plays every Animation it can decode: the composer returns each one's distinct
frames, table and period beside the layers, and the Canvas page draws the still runs
between animations once and each animation's current frame between them.

### Deleting widgets

`StructuralEditor.deleteWidget` is the only removal the editor makes, for every widget —
stock, imported, a duplicate or added. It cuts the record from each targeted variant
(refusing a widget others are positioned against), then drops every image record in that
variant no live widget points at, through `dropImages`. There is no Removed list and no
Restore: Undo, Reset and importing the widget again from the same face bring one back. This
replaced a model where stock removals kept their rasters for Restore. On 2026-11-06, the 789
stock widgets of `style0.bin` that can be deleted one at a time across the 99 faces freed
13,822,710 bytes between them (each measured alone from the shipped face).

- **Shared artwork stays.** A raster another widget still points at is drawn, so it is kept:
  a duplicate's pool, the digits an hour-tens sprite shares with hour-units (`00011`).
- **Undrawn means unneeded.** No `style*.bin` in the 99-container catalogue carries a raster
  nothing draws, so purging every undrawn image takes nothing a face relies on. It also takes
  what an older build kept for a Restore: saved removals in old checkpoints and archives are
  read and ignored, and their rasters go with the next deletion in that variant.
- **Never an empty section.** Every later edit refuses a style without an image section
  (`requireContiguousWidgets`), so deleting the last widget keeps the smallest raster, and
  `dropImages` refuses to take every image.
- **Relocation is checked.** `dropImages` rebuilds the section from survivors in order,
  rewrites every declared pointer through `relocatePointers` and asserts each survivor draws
  byte-identical artwork with otherwise identical record bytes.
- **Identity is the lineage.** Pristine-based resize and artwork turns (keyed by original
  image index) read the pristine entry through the saved `SessionLineage`, so a lower image
  count does not move them. The stateless pairing (`originalWidgetSources`, `payloadKey`)
  names rasters by index and stops matching once a shipped raster has gone; it is only a
  fallback for a project with no lineage yet, whose rasters are intact. Every commit
  saves the lineage, and `CanvasIntegrityTest` carries one through its edit chains. Lineage and import origins are renumbered for the cut record;
  import origins with no live widget are pruned (one donor table is kept while its added
  fonts remain).
- Keep font resources (removing them renumbers others). A kept binding is not lost to later
  imports (issue #11). An import may overwrite an appended binding in place, a same-size
  patch that renumbers nothing, when no live Value or Composite record in any style or the
  always-on display names it and no kept import baseline does. Vendor bindings, the pristine
  count, are never rewritten. `FontSlotsTest` replays the add-and-remove cycle that used to
  fill all ten slots.

`WidgetDeletionTest` sweeps every deletable stock widget of `style0.bin` on every face
(exact rasters freed, survivors' artwork identical, validation clean), import/delete byte
round trips, shared digits, emptied styles and leftovers from older builds.
`WidgetOriginPairingTest` and `CanvasIntegrityTest` check pairing and rendering after
deletions that renumber the table and move rasters. Hardware acceptance of an image count
below the shipped one, and of a style reduced to one raster, is **not yet verified**.

Duplicates are deleted the same way. A new copy is also moved `DuplicateOffset` (8 px) right and down in the same commit — the
other way near the panel edge, not at all for hands and other outline-less widgets — so it
does not sit invisibly on its original (`duplicateOffset`).

### Applying an edit to every style

Default: selected style only. Opt-in sibling edits use `StyleWidgetMatch`, strict
on the selected variant and best effort where siblings carry the same widget.
Matching uses the selected identity and unambiguous source/position fallback;
`changedStyles` reports actual rewrites. AOD is never part of a numbered-style edit.

Styles can differ: `00001` style0 has Values for sources 17/18 absent from style1.
Requiring every sibling to match blocked 183/2,833 selectable widgets on 20 faces
from moving, and 785 from structural edits on 43 faces. `EveryFaceRendersTest`
sweeps these paths. Global index is a selector within a snapshot, not an original identity.

### Editing the always-on display

All 99 vendor containers carry `aod.bin`: 442 widgets, 991 rasters; 66 digital and
33 analog faces. Only 32 have panel rasters (26 RGB565, 6 RGB565+A); 67 compose on
black. It has the same entry grammar and editing rules as styles.

The stock always-on envelope is narrower than a style's:

| Widget type | Sources used in stock AODs |
| --- | --- |
| Hands | hour 1 and minute 9 only (33 each), never seconds |
| Sprites | clock digits 2, 3, 10 and 11 (66 each), plus one each of 17, 106, 107, 109 and 110 |
| Values | 0, 5, 17, 18, 116 and 125 |
| Composites | dates |
| Statics | 68 |

No stock AOD carries an animation, a battery reading or a health metric. That is a
corpus fact. An added Animation does play there, about three times slower (T1e, and a
moving background in 2026-10-22's M1). Whether the firmware draws a battery reading or a
health metric in AOD is unknown, which matters for the always-on display warnings in
imports.

`Session.editTargets` enforces isolation in both directions, tested byte-for-byte by
`AodIsolationTest`. `AOD_ENTRY_NAME` belongs to `:core:model`. `selectedVariant`
chooses what is shown/edited; `activeStyleName` selects the numbered style to install
and persist. Reopen returns to that style; AOD selection is in-memory only.
`EditorVariant`/`VariantKind` carry this distinction without UI string matching.
AOD has no sampler, packaged style PNG or `preview.bin` frame. Refuse thumbnail
refresh from AOD; `styleNames`/style counts exclude it. The shared current-resource
renderer is described in [Architecture](architecture.md#the-preview-pipeline).

### Hardware coverage and open cases

Recorded SM-R390 successes include same-size background replacement, RGB565/RGB565+A
marker and tint changes, Pair position/colour, type-aware background/Sprite relocation,
non-final removal and append duplication on `00106`, added backgrounds, widget resize,
widget import, and original/modified standalone-BIN installation.

Probe results from one watch on 2026-10-14 are recorded where each feature is
described: type-4 animations (§7), palette alpha and appended RGB565+A pictures (§8),
half-off overhangs and empty styles (identity and structural edits), changed font
bindings (§5) and a swapped date order (Comp, §7). A session on 2026-10-22 covered
moving backgrounds and moving pictures, from GIFs and video, made by probes and through
the app, on a custom face started in the app
([moving background](#adding-a-moving-background), [moving picture](#adding-a-moving-picture)).
On 2026-10-26 a clock redrawn in another font through the app worked
([clock font](#drawing-the-clock-in-another-font)).

These do not establish a type-by-type matrix: Hand pivots, vector Arc and Rule resize
need particular attention; imported type/source combinations remain incompletely
verified. Composite, Rule and vector arc recolours are software/corpus/emulator checked
only. Apart from added Animations (T1e, M1), no AOD edit, including an added still
background, and no imported-image deletion has been verified on a watch. Resource
preview tests prove joins and edit invariants,
not exact ROM fonts, antialiasing or live data.
`AodCanvasSweepTest` covers all 99 AOD entries in software. Other firmware may
read fields treated as no-effect here. Delivery recovery gaps
are tracked in [Direct install](direct-install.md#unverified).

## 11 Fields this analysis established

The field tables in §§5–7 carry the readings and verification counts: metadata and
font/dictionary joins, type-specific geometry, Hand pivots (14/14), Sprite frame
counts (24/24), and alignment (nine reference Values, then 2,311 records across the
catalogue). Theme byte differences and the alpha relocation cascade are in §9.

The two reference files contain 109 widget records, all four-byte aligned with no
opaque tail. That observation is limited to those files: the wider corpus includes
50-byte LineBars. Preserve type-specific tails rather than rounding record length.
Per-face totals: `00046` has 17 entries, four styles, 28 widgets and 24 rasters;
`00106` has 19 entries, four styles, 81 widgets and 147 rasters.

## 12 Fields this later analysis resolved, and what remains

The later pass closes the old structural unknowns: style `+0x10`, the image
trailer, setting `+0x30/+0x34/+0x35`, Comp's words, vector/image Arc, LineBar, and all
17 dispatch slots now have explicit readings. A separate corpus audit assigns
every stored byte in all 99 vendor containers exactly one of format-control,
rendered-semantic, raster/string payload, or normal-path-no-effect, with zero
holes and zero overlaps. Its persistent vendor-only scope also checks the two
locale-rich reference variants used for this derivation; it deliberately does
not include widget-import experiments or the clean-room candidate as evidence.

No-effect bytes are still preserved or emitted canonically. They include the
outer CRCs (which the watch does not check on install), the style marker and
conventional image offset, the common reserved widget words, duplicate
colour/thickness fields, the image trailer, the font role string, and the unused
setting markers and name slots. “Never read” describes the firmware this was
established against; it does not promise every firmware build ignores them.

The byte-exact corrections from the final falsification pass are part of those
schemas: Static registers only the low `u16` of common `+0x04`; Pair, Comp,
vector Arc, image Arc and LineBar load their width/height halfwords signed;
vector Arc tests only `u16 +0x3C` and leaves `+0x3E/+0x3F` unread; LineBar
leaves `+0x28` unread and both loads and sentinel-tests its image pointer at
`+0x2C`; Badge `+0x31` has a diagnostic log effect but no face effect; and
`setting.bin +0x30` is formatted as a signed decimal `i32` with `%d`.

The preview picker is also stricter and stranger than a simple fixed-record
reader. It seeks a header at `style_index * 0x18570`, then independently seeks
the payload at `12 + style_index * (loaded_data_size + 12)`. Canonical records
use data size 99,684, so the two formulas agree; mutating that size can make the
header and payload calculations disagree.

What remains is evidence unavailable in this package set rather than an
unparsed byte:

| Gap | Exact boundary |
| --- | --- |
| Other firmware builds | Everything here is established against one firmware build; a different one could read a field this document calls never-read |
| Types 4 and 9 producer defaults | Their layouts are known, but no catalogue record reveals canonical padding, default bytes or authoring-tool labels |
| Source 70 name | Numeric current/goal/update behaviour is known; Samsung's user-facing label is absent |
| Compiled font selectors 4, 5, 7–12 | Exact pointer/size/fallback branches are known; friendly visual family names are absent |
| Device acceptance | A structurally exact package still needs an SM-R390 install; the phone emulator cannot stand in for the watch |
| Resize copy-on-write rejection | Private appended Sprite frames were ignored on hardware; background addition and import work. The exact distinction remains unresolved; resize keeps image count |

## 13 Reproducing this analysis

[Tools](../tools/README.md) owns commands, output
layout and corpus setup. The independent analyzer checks CRCs, exact reconstruction
and zero-residual coverage on each run. Recorded vendor census: 99 containers,
4,034 widget records and 7,716 rasters, all byte-identically rebuilt. Generated
reports remain local; keep vendor, locale-rich and experimental evidence separate.

## 14 Related work

[Ahmadjerj/galaxy-fit3-parser](https://github.com/Ahmadjerj/galaxy-fit3-parser) is an
independent read-only Python parser for the same container. The implementation
reviewed here extracts RGB565/RGB565+A images and renders style/AOD previews using
font bindings, locale groups and the common Static, Hand, Sprite, Pair, Badge, Comp,
Arc and LineBar records. Arc/LineBar are absent from this document's initial two files.

No code, data or documentation from that project is used here. This derivation
predates the reference and comes from raw bytes and the independent local analyzer.
The parsers have not been compared on a shared corpus; the link is related work,
not corroboration. Treat disagreements as open format questions.

Structural evidence rests on exact arithmetic/reconstruction and the scoped corpus
checks above; firmware-defined meanings need their own evidence. One hardware
result does not establish universal compatibility. See [NOTICE](../NOTICE.md) for
non-affiliation and terms; inspect and modify only files you are authorized to use.
