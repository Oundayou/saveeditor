package com.saveeditor.app

sealed class Presence {
    object Missing : Presence()
    object WrongType : Presence()
    data class Ok(val value: Any?) : Presence()
}

fun typeMatches(type: FieldType, v: Any?): Boolean = when (type) {
    FieldType.INT -> v is Int
    FieldType.LONG -> v is Int || v is Long
    FieldType.DOUBLE -> v is Number
    FieldType.STRING -> v is String
    FieldType.BOOL -> v is Boolean
}

fun inspect(root: Any?, path: String, type: FieldType): Presence {
    return when (val r = lookup(root, path)) {
        Lookup.Missing -> Presence.Missing
        is Lookup.Found -> if (typeMatches(type, r.value)) Presence.Ok(r.value) else Presence.WrongType
    }
}

// Berapa field/item profil yang benar-benar ada di file (dan bertipe benar).
fun countPresent(profile: GameProfile, root: Any?): Int {
    var n = 0
    for (f in profile.fields) {
        if (inspect(root, f.path, f.type) is Presence.Ok) n++
    }
    for (g in profile.groups) {
        for (item in g.items) {
            if (inspect(root, item.path, FieldType.BOOL) is Presence.Ok) n++
        }
    }
    return n
}

fun countTotal(profile: GameProfile): Int =
    profile.fields.size + profile.groups.sumOf { it.items.size }

sealed class Parsed {
    data class Value(val value: Any) : Parsed()
    data class Error(val message: String) : Parsed()
}

fun parseInput(spec: FieldSpec, text: String): Parsed {
    val t = text.trim()
    val v: Any = when (spec.type) {
        FieldType.INT -> t.toIntOrNull() ?: return Parsed.Error("Harus bilangan bulat (Int32).")
        FieldType.LONG -> t.toLongOrNull() ?: return Parsed.Error("Harus bilangan bulat (Int64).")
        FieldType.DOUBLE -> t.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: return Parsed.Error("Harus angka desimal.")
        FieldType.BOOL -> t.toBooleanStrictOrNull() ?: return Parsed.Error("Isi true atau false.")
        FieldType.STRING -> text
    }
    val num = (v as? Number)?.toDouble()
    if (num != null) {
        val min = spec.min
        val max = spec.max
        if (min != null && num < min) {
            return Parsed.Error("Minimal " + trimNumber(min) + ".")
        }
        if (max != null && num > max) {
            return Parsed.Error("Maksimal " + trimNumber(max) + ".")
        }
    }
    return Parsed.Value(v)
}

private fun trimNumber(d: Double): String =
    if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

data class Change(val path: String, val value: Any)

sealed class BuildResult {
    data class Ok(val changes: List<Change>) : BuildResult()
    data class Errors(val byPath: Map<String, String>) : BuildResult()
}

// Memeriksa semua isian. Kalau ada satu saja yang salah, tidak ada yang diterapkan.
// Hanya nilai yang benar-benar berubah yang masuk ke daftar perubahan.
fun buildChanges(
    profile: GameProfile,
    root: Any?,
    drafts: Map<String, String>,
    unlocks: Map<String, Boolean>
): BuildResult {
    val errors = linkedMapOf<String, String>()
    val changes = mutableListOf<Change>()

    for (f in profile.fields) {
        val p = inspect(root, f.path, f.type)
        if (p !is Presence.Ok) continue
        val text = drafts[f.path] ?: continue
        when (val r = parseInput(f, text)) {
            is Parsed.Error -> errors[f.path] = r.message
            is Parsed.Value -> {
                if (r.value.toString() != p.value.toString()) {
                    changes.add(Change(f.path, r.value))
                }
            }
        }
    }

    for (g in profile.groups) {
        for (item in g.items) {
            val p = inspect(root, item.path, FieldType.BOOL)
            if (p !is Presence.Ok) continue
            val want = unlocks[item.path] ?: continue
            if (want != p.value) {
                changes.add(Change(item.path, want))
            }
        }
    }

    return if (errors.isNotEmpty()) BuildResult.Errors(errors) else BuildResult.Ok(changes)
}

fun applyChanges(root: Any?, changes: List<Change>): Boolean {
    var allOk = true
    for (c in changes) {
        if (!assign(root, c.path, c.value)) allOk = false
    }
    return allOk
}
