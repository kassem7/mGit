package com.kassem.skymanv2;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ArchiveDatabaseHelper extends SQLiteOpenHelper {
    
    private static final String DATABASE_NAME = "HotspotArchiveV2.db";
    private static final int DATABASE_VERSION = 3;

    // أسماء الجداول للسهولة ومنع الأخطاء الإملائية مستقبلاً
    private static final String TABLE_FOLDERS = "folders";
    private static final String TABLE_CARDS = "saved_cards";

    public ArchiveDatabaseHelper(Context context) { this(context, false); }

    /** لكل نوع من الكروت ملف أرشيف مستقل. */
    public ArchiveDatabaseHelper(Context context, boolean um) {
        super(context, um ? "UserManagerArchive.db" : DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // جدول المجلدات
        db.execSQL("CREATE TABLE " + TABLE_FOLDERS + " (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, date TEXT)");
        
        // جدول الكروت مربوط برقم المجلد
        db.execSQL("CREATE TABLE " + TABLE_CARDS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "folder_id INTEGER, " +
                "name TEXT, " +
                "remain TEXT, " +
                "profile TEXT, " +
                "comment TEXT, " +
                "password TEXT, server TEXT, limit_bytes INTEGER, used_bytes INTEGER, seconds INTEGER, max_seconds INTEGER, disabled INTEGER, " +
                "FOREIGN KEY(folder_id) REFERENCES " + TABLE_FOLDERS + "(id) ON DELETE CASCADE)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        if (oldV < 2) {
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_CARDS);
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_FOLDERS);
            onCreate(db);
            return;
        }
        // المجلدات القديمة تبقى. كانت تحفظ المتبقي وحده، وصفر فيها قد يعني منتهياً أو بلا حد
        for (String c : new String[]{"password TEXT", "server TEXT", "limit_bytes INTEGER", "used_bytes INTEGER", "seconds INTEGER", "max_seconds INTEGER", "disabled INTEGER"})
            db.execSQL("ALTER TABLE " + TABLE_CARDS + " ADD COLUMN " + c);
        db.execSQL("UPDATE " + TABLE_CARDS + " SET used_bytes = -1, limit_bytes = CASE WHEN CAST(remain AS INTEGER) > 0 THEN CAST(remain AS INTEGER) ELSE -1 END");
    }

    /** ينشئ المجلد ويحفظ كروته في معاملة واحدة، فلا يبقى مجلد ناقص. */
    public long saveFolder(String folderName, List<CardModel> cards) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues f = new ContentValues();
            f.put("name", folderName);
            f.put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date()));
            long folder = db.insertOrThrow(TABLE_FOLDERS, null, f);
            for (CardModel c : cards) {
                ContentValues v = values(c);
                v.put("folder_id", folder);
                c.id = db.insertOrThrow(TABLE_CARDS, null, v);
            }
            db.setTransactionSuccessful();
            return folder;
        } finally {
            db.endTransaction();
        }
    }

    private static ContentValues values(CardModel c) {
        ContentValues v = new ContentValues();
        v.put("name", c.name);
        v.put("remain", String.valueOf(c.left()));
        v.put("profile", c.profile);
        v.put("comment", c.comment);
        v.put("password", c.password);
        v.put("server", c.server);
        v.put("limit_bytes", c.limit);
        v.put("used_bytes", c.used);
        v.put("seconds", c.seconds);
        v.put("max_seconds", c.maxSeconds);
        v.put("disabled", c.disabled ? 1 : 0);
        return v;
    }

    /** يحفظ تعديل كروت في مجلدها فقط. */
    public void update(List<CardModel> cards) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            for (CardModel c : cards) db.update(TABLE_CARDS, values(c), "id = ?", new String[]{String.valueOf(c.id)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void delete(List<CardModel> cards) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            for (CardModel c : cards) db.delete(TABLE_CARDS, "id = ?", new String[]{String.valueOf(c.id)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public Cursor getAllFolders() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT f.id, f.name, f.date, (SELECT COUNT(*) FROM " + TABLE_CARDS + " c WHERE c.folder_id = f.id) AS cards FROM " + TABLE_FOLDERS + " f ORDER BY f.id DESC", null);
    }

    public List<CardModel> getCardsByFolder(long folderId) {
        List<CardModel> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor r = db.rawQuery("SELECT id, name, profile, comment, password, server, limit_bytes, used_bytes, seconds, max_seconds, disabled FROM "
                + TABLE_CARDS + " WHERE folder_id = ? ORDER BY id", new String[]{String.valueOf(folderId)})) {
            while (r.moveToNext()) {
                CardModel c = new CardModel();
                c.id = r.getLong(0);
                c.name = text(r, 1); c.profile = text(r, 2); c.comment = text(r, 3); c.password = text(r, 4); c.server = text(r, 5);
                c.limit = r.getLong(6); c.used = r.getLong(7); c.seconds = r.getLong(8); c.maxSeconds = r.getLong(9);
                c.disabled = r.getInt(10) == 1;
                list.add(c);
            }
        }
        return list;
    }

    private static String text(Cursor r, int i) { return r.isNull(i) ? "" : r.getString(i); }

    public void deleteFolder(long folderId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_CARDS, "folder_id = ?", new String[]{String.valueOf(folderId)});
        db.delete(TABLE_FOLDERS, "id = ?", new String[]{String.valueOf(folderId)});
    }

    public boolean isFolderNameExists(String name) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT id FROM " + TABLE_FOLDERS + " WHERE name = ?", new String[]{name});
        boolean exists = (cursor != null && cursor.getCount() > 0);
        if (cursor != null) cursor.close();
        return exists;
    }
}
