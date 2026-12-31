package com.titan.core.pilot

import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists Teach-a-Task routines (`List<TaughtAct>`) into Room's `RoutineEntity.stepsJson`.
 */
object TaughtRoutineCodec {
    fun encode(steps: List<TaughtAct>): String {
        val arr = JSONArray()
        steps.forEach { s ->
            val o = JSONObject()
                .put("cmd", s.cmd)
                .put("pkg", s.pkg)
                .put("label", s.label)
                .put("code", s.code)
                .put("text", s.text)
                .put("title", s.title)
                .put("near", s.near)
            if (s.on != null) o.put("on", s.on)
            arr.put(o)
        }
        return arr.toString()
    }

    fun decode(json: String): List<TaughtAct> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            TaughtAct(
                cmd = o.optString("cmd"),
                pkg = o.optString("pkg"),
                label = o.optString("label"),
                code = o.optString("code"),
                text = o.optString("text"),
                on = if (o.has("on")) o.optBoolean("on") else null,
                title = o.optString("title"),
                near = o.optString("near"),
            )
        }
    }.getOrDefault(emptyList())
}
