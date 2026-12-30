package com.kk.dental;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;

public class DentalDatabaseHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "kk_dental.db";
    private static final int DB_VERSION = 1;

    public DentalDatabaseHelper(Context context) { super(context, DB_NAME, null, DB_VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE patients (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, age TEXT, gender TEXT, phone TEXT, complaint TEXT, created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE appointments (id INTEGER PRIMARY KEY AUTOINCREMENT, patient_id INTEGER NOT NULL, appointment_date TEXT NOT NULL, appointment_time TEXT, treatment_item TEXT, notes TEXT, status TEXT DEFAULT '待就诊', created_at TEXT DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(patient_id) REFERENCES patients(id) ON DELETE CASCADE)");
        db.execSQL("CREATE TABLE treatment_records (id INTEGER PRIMARY KEY AUTOINCREMENT, patient_id INTEGER NOT NULL, tooth_number TEXT, visit_date TEXT, treatment_content TEXT, notes TEXT, created_at TEXT DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(patient_id) REFERENCES patients(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX idx_appointments_date ON appointments(appointment_date)");
        db.execSQL("CREATE INDEX idx_appointments_patient ON appointments(patient_id)");
        db.execSQL("CREATE INDEX idx_treatments_patient ON treatment_records(patient_id)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }

    private boolean allowed(String table) {
        return "patients".equals(table) || "appointments".equals(table) || "treatment_records".equals(table);
    }

    public synchronized String list(String table) {
        if (!allowed(table)) return "[]";
        JSONArray out = new JSONArray();
        try (Cursor c = getReadableDatabase().query(table, null, null, null, null, null, "id DESC")) {
            while (c.moveToNext()) {
                JSONObject row = new JSONObject();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    String key = c.getColumnName(i);
                    if (c.isNull(i)) row.put(key, JSONObject.NULL);
                    else if (c.getType(i) == Cursor.FIELD_TYPE_INTEGER) row.put(key, c.getLong(i));
                    else row.put(key, c.getString(i));
                }
                out.put(row);
            }
        } catch (Exception ignored) { }
        return out.toString();
    }

    public synchronized JSONObject save(String table, JSONObject data) throws Exception {
        if (!allowed(table)) throw new IllegalArgumentException("Unsupported table");
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        String[] fields = "patients".equals(table)
            ? new String[]{"name","age","gender","phone","complaint"}
            : "appointments".equals(table)
                ? new String[]{"patient_id","appointment_date","appointment_time","treatment_item","notes","status"}
                : new String[]{"patient_id","tooth_number","visit_date","treatment_content","notes"};
        for (String field : fields) {
            if (data.has(field) && !data.isNull(field)) {
                Object value = data.get(field);
                if (value instanceof Number) values.put(field, ((Number)value).longValue());
                else values.put(field, String.valueOf(value));
            }
        }
        if ("patients".equals(table) && !values.containsKey("name")) throw new IllegalArgumentException("患者姓名不能为空");
        if (("appointments".equals(table) || "treatment_records".equals(table)) && !values.containsKey("patient_id"))
            throw new IllegalArgumentException("缺少患者编号");
        long id = data.optLong("id", 0);
        long saved;
        db.beginTransaction();
        try {
            if (id > 0) {
                saved = db.update(table, values, "id=?", new String[]{String.valueOf(id)}) > 0 ? id : -1;
            } else saved = db.insertOrThrow(table, null, values);
            if (saved > 0) db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        JSONObject result = new JSONObject();
        result.put("ok", saved > 0);
        result.put("id", saved);
        return result;
    }

    public synchronized boolean delete(String table, long id) {
        if (!allowed(table) || id <= 0) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if ("patients".equals(table)) {
                db.delete("appointments", "patient_id=?", new String[]{String.valueOf(id)});
                db.delete("treatment_records", "patient_id=?", new String[]{String.valueOf(id)});
            }
            boolean ok = db.delete(table, "id=?", new String[]{String.valueOf(id)}) > 0;
            db.setTransactionSuccessful();
            return ok;
        } finally { db.endTransaction(); }
    }

    public synchronized String exportAll() {
        try {
            JSONObject root = new JSONObject();
            root.put("schema", 1);
            root.put("patients", new JSONArray(list("patients")));
            root.put("appointments", new JSONArray(list("appointments")));
            root.put("treatment_records", new JSONArray(list("treatment_records")));
            return root.toString();
        } catch (Exception e) { return "{}"; }
    }
}
