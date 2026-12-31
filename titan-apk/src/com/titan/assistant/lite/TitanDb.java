package com.titan.assistant.lite;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;

public class TitanDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "titan_lite.db";
    private static final int DB_VER = 1;

    public TitanDb(Context context) {
        super(context, DB_NAME, null, DB_VER);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE memories (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, certainty TEXT, origin TEXT, ts INTEGER)");
        db.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, done INTEGER DEFAULT 0, priority INTEGER DEFAULT 2, estimate INTEGER DEFAULT 30, category TEXT DEFAULT 'General', due TEXT DEFAULT '', ts INTEGER)");
        db.execSQL("CREATE TABLE routines (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, trigger_phrase TEXT NOT NULL, steps TEXT NOT NULL, ts INTEGER)");
        db.execSQL("CREATE TABLE research (id INTEGER PRIMARY KEY AUTOINCREMENT, query TEXT NOT NULL, summary TEXT, sources TEXT, ts INTEGER)");
        db.execSQL("CREATE TABLE audit (seq INTEGER PRIMARY KEY AUTOINCREMENT, phase TEXT, cap TEXT, origin TEXT, detail TEXT, prev_hash TEXT, hash TEXT, ts INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // v1
    }

    // ---- MEMORY ----
    public synchronized String addMemory(String text, String origin) {
        if (TitanGuard.isSecretField(text) || TitanGuard.isSensitiveSecret(text)) {
            return "DENIED: Passwords, OTP codes, payment cards, and API keys are never saved to memory.";
        }
        ContentValues cv = new ContentValues();
        cv.put("text", text.trim());
        cv.put("certainty", "OWNER".equals(origin) ? "CONFIRMED" : "PROPOSED");
        cv.put("origin", origin);
        cv.put("ts", System.currentTimeMillis());
        getWritableDatabase().insert("memories", null, cv);
        appendAudit("SAVED", "memory.write", origin, "Saved local memory");
        return "OK";
    }

    public synchronized JSONArray listMemories(String filter) {
        JSONArray arr = new JSONArray();
        String sql = (filter == null || filter.trim().isEmpty())
                ? "SELECT id,text,certainty,origin,ts FROM memories ORDER BY id DESC LIMIT 200"
                : "SELECT id,text,certainty,origin,ts FROM memories WHERE text LIKE ? ORDER BY id DESC LIMIT 100";
        String[] args = (filter == null || filter.trim().isEmpty()) ? null : new String[]{"%" + filter.trim() + "%"};
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", c.getLong(0));
                o.put("text", c.getString(1));
                o.put("certainty", c.getString(2));
                o.put("origin", c.getString(3));
                o.put("ts", c.getLong(4));
                arr.put(o);
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
        return arr;
    }

    public synchronized void deleteMemory(long id) {
        getWritableDatabase().delete("memories", "id=?", new String[]{String.valueOf(id)});
    }

    public synchronized void clearMemories() {
        getWritableDatabase().delete("memories", null, null);
        appendAudit("CLEARED", "memory.clear", "OWNER", "Cleared all memories");
    }

    public synchronized String memoryContextSnippet() {
        JSONArray arr = listMemories("");
        StringBuilder sb = new StringBuilder();
        int max = Math.min(arr.length(), 10);
        for (int i = 0; i < max; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) sb.append("- ").append(o.optString("text")).append("\n");
        }
        return sb.toString();
    }

    // ---- TASKS ----
    public synchronized void addTask(String title, int priority, int estimate, String category, String due) {
        ContentValues cv = new ContentValues();
        cv.put("title", title.trim());
        cv.put("priority", priority);
        cv.put("estimate", estimate);
        cv.put("category", category == null || category.isEmpty() ? "General" : category);
        cv.put("due", due == null ? "" : due);
        cv.put("ts", System.currentTimeMillis());
        getWritableDatabase().insert("tasks", null, cv);
        appendAudit("SAVED", "task.write", "OWNER", "Added task: " + title);
    }

    public synchronized JSONArray listTasks() {
        JSONArray arr = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,done,priority,estimate,category,due,ts FROM tasks ORDER BY done ASC, priority DESC, id DESC", null);
        try {
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", c.getLong(0));
                o.put("title", c.getString(1));
                o.put("done", c.getInt(2) == 1);
                o.put("priority", c.getInt(3));
                o.put("estimate", c.getInt(4));
                o.put("category", c.getString(5));
                o.put("due", c.getString(6));
                o.put("ts", c.getLong(7));
                arr.put(o);
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
        return arr;
    }

    public synchronized void toggleTask(long id, boolean done) {
        ContentValues cv = new ContentValues();
        cv.put("done", done ? 1 : 0);
        getWritableDatabase().update("tasks", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public synchronized void deleteTask(long id) {
        getWritableDatabase().delete("tasks", "id=?", new String[]{String.valueOf(id)});
    }

    // ---- ROUTINES ----
    public synchronized void addRoutine(String name, String trigger, String steps) {
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        cv.put("trigger_phrase", trigger.trim().toLowerCase());
        cv.put("steps", steps.trim());
        cv.put("ts", System.currentTimeMillis());
        getWritableDatabase().insert("routines", null, cv);
    }

    public synchronized JSONArray listRoutines() {
        JSONArray arr = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,name,trigger_phrase,steps,ts FROM routines ORDER BY id DESC", null);
        try {
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", c.getLong(0));
                o.put("name", c.getString(1));
                o.put("trigger", c.getString(2));
                o.put("steps", c.getString(3));
                o.put("ts", c.getLong(4));
                arr.put(o);
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
        return arr;
    }

    public synchronized void deleteRoutine(long id) {
        getWritableDatabase().delete("routines", "id=?", new String[]{String.valueOf(id)});
    }

    // ---- RESEARCH ----
    public synchronized void saveResearch(String query, String summary, String sourcesJson) {
        ContentValues cv = new ContentValues();
        cv.put("query", query);
        cv.put("summary", summary);
        cv.put("sources", sourcesJson);
        cv.put("ts", System.currentTimeMillis());
        getWritableDatabase().insert("research", null, cv);
    }

    public synchronized JSONArray listResearch() {
        JSONArray arr = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,query,summary,sources,ts FROM research ORDER BY id DESC LIMIT 30", null);
        try {
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", c.getLong(0));
                o.put("query", c.getString(1));
                o.put("summary", c.getString(2));
                o.put("sources", c.getString(3));
                o.put("ts", c.getLong(4));
                arr.put(o);
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
        return arr;
    }

    // ---- HASH-CHAINED AUDIT LEDGER ----
    public synchronized void appendAudit(String phase, String cap, String origin, String detail) {
        SQLiteDatabase db = getWritableDatabase();
        String prevHash = "genesis";
        Cursor c = db.rawQuery("SELECT hash FROM audit ORDER BY seq DESC LIMIT 1", null);
        try {
            if (c.moveToFirst()) prevHash = c.getString(0);
        } finally {
            c.close();
        }
        long ts = System.currentTimeMillis();
        String safeDetail = TitanGuard.redact(detail);
        String hash = TitanGuard.sha256(prevHash + "|" + phase + "|" + cap + "|" + origin + "|" + safeDetail + "|" + ts);
        ContentValues cv = new ContentValues();
        cv.put("phase", phase);
        cv.put("cap", cap);
        cv.put("origin", origin);
        cv.put("detail", safeDetail);
        cv.put("prev_hash", prevHash);
        cv.put("hash", hash);
        cv.put("ts", ts);
        db.insert("audit", null, cv);
    }

    public synchronized JSONArray listAudit() {
        JSONArray arr = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery("SELECT seq,phase,cap,origin,detail,hash,ts FROM audit ORDER BY seq DESC LIMIT 80", null);
        try {
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("seq", c.getLong(0));
                o.put("phase", c.getString(1));
                o.put("cap", c.getString(2));
                o.put("origin", c.getString(3));
                o.put("detail", c.getString(4));
                o.put("hash", c.getString(5));
                o.put("ts", c.getLong(6));
                arr.put(o);
            }
        } catch (Exception ignored) {
        } finally {
            c.close();
        }
        return arr;
    }

    public synchronized String verifyAuditChain() {
        String expectedPrev = "genesis";
        int count = 0;
        Cursor c = getReadableDatabase().rawQuery("SELECT seq,phase,cap,origin,detail,prev_hash,hash,ts FROM audit ORDER BY seq ASC", null);
        try {
            while (c.moveToNext()) {
                count++;
                long seq = c.getLong(0);
                String phase = c.getString(1);
                String cap = c.getString(2);
                String origin = c.getString(3);
                String detail = c.getString(4);
                String prevHash = c.getString(5);
                String hash = c.getString(6);
                long ts = c.getLong(7);
                String expected = TitanGuard.sha256(expectedPrev + "|" + phase + "|" + cap + "|" + origin + "|" + detail + "|" + ts);
                if (!expectedPrev.equals(prevHash) || !expected.equals(hash)) {
                    return "BROKEN: Tamper mismatch detected at entry #" + seq;
                }
                expectedPrev = hash;
            }
        } finally {
            c.close();
        }
        return "INTACT: Verified " + count + " SHA-256 hash-chained audit entries.";
    }
}
