package com.saveeditor.app

import org.json.JSONArray
import org.json.JSONObject

data class Leaf(val path: List<Any>, val value: Any?)

fun collect(node: Any?, path: List<Any>, out: MutableList<Leaf>) {
    when (node) {
        is JSONObject -> {
            val keys = node.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                collect(node.opt(k), path + k, out)
            }
        }
        is JSONArray -> {
            for (i in 0 until node.length()) {
                collect(node.opt(i), path + i, out)
            }
        }
        else -> out.add(Leaf(path, node))
    }
}

// Dipakai mode lengkap (path berupa daftar kunci/indeks).
fun setAt(root: Any, path: List<Any>, value: Any) {
    var cur: Any = root
    for (i in 0 until path.size - 1) {
        val p = path[i]
        val c = cur
        cur = if (c is JSONObject) c.get(p as String) else (c as JSONArray).get(p as Int)
    }
    val last = path.last()
    val c = cur
    if (c is JSONObject) {
        c.put(last as String, value)
    } else {
        (c as JSONArray).put(last as Int, value)
    }
}

fun parseLike(old: Any?, text: String): Any? = when (old) {
    is Int -> text.toIntOrNull()
    is Long -> text.toLongOrNull()
    is Double -> text.toDoubleOrNull()
    is Boolean -> text.toBooleanStrictOrNull()
    is String -> text
    else -> null
}

fun dump(root: Any?): String = when (root) {
    is JSONObject -> root.toString(2)
    is JSONArray -> root.toString(2)
    else -> ""
}

fun parseRoot(text: String): Any =
    if (text.startsWith("[")) JSONArray(text) else JSONObject(text)

// ---- Path berbentuk teks, dipakai profil game: "player.gold", "heroes.0.unlocked" ----

sealed class Lookup {
    object Missing : Lookup()
    data class Found(val value: Any?) : Lookup()
}

private fun childOf(node: Any?, seg: String): Lookup {
    return when (node) {
        is JSONObject -> if (node.has(seg)) Lookup.Found(node.get(seg)) else Lookup.Missing
        is JSONArray -> {
            val i = seg.toIntOrNull()
            if (i != null && i >= 0 && i < node.length()) Lookup.Found(node.get(i)) else Lookup.Missing
        }
        else -> Lookup.Missing
    }
}

fun lookup(root: Any?, path: String): Lookup {
    var cur: Any? = root
    for (seg in path.split(".")) {
        when (val r = childOf(cur, seg)) {
            is Lookup.Found -> cur = r.value
            Lookup.Missing -> return Lookup.Missing
        }
    }
    return Lookup.Found(cur)
}

// Hanya mengubah field yang sudah ada. Tidak pernah membuat field baru,
// supaya struktur save tidak berubah. Mengembalikan false kalau path tidak ada.
fun assign(root: Any?, path: String, value: Any): Boolean {
    val segs = path.split(".")
    var cur: Any? = root
    for (i in 0 until segs.size - 1) {
        when (val r = childOf(cur, segs[i])) {
            is Lookup.Found -> cur = r.value
            Lookup.Missing -> return false
        }
    }
    val last = segs.last()
    val node = cur
    return when (node) {
        is JSONObject -> {
            if (node.has(last)) {
                node.put(last, value)
                true
            } else {
                false
            }
        }
        is JSONArray -> {
            val i = last.toIntOrNull()
            if (i != null && i >= 0 && i < node.length()) {
                node.put(i, value)
                true
            } else {
                false
            }
        }
        else -> false
    }
}
