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
    private static final int DATABASE_VERSION = 2;

    // أسماء الجداول للسهولة ومنع الأخطاء الإملائية مستقبلاً
    private static final String TABLE_FOLDERS = "folders";
    private static final String TABLE_CARDS = "saved_cards";

    public ArchiveDatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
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
                "FOREIGN KEY(folder_id) REFERENCES " + TABLE_FOLDERS + "(id) ON DELETE CASCADE)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_CARDS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_FOLDERS);
        onCreate(db);
    }

    public long createFolder(String folderName) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("name", folderName);
        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date());
        v.put("date", date);
        return db.insert(TABLE_FOLDERS, null, v);
    }

    /** حفظ كل الكروت في معاملة واحدة: أسرع بكثير من حفظ كل كرت وحده. */
    public void saveCards(long folderId, List<CardModel> cards) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            for (CardModel c : cards) {
                ContentValues v = new ContentValues();
                v.put("folder_id", folderId);
                v.put("name", c.getName());
                v.put("remain", c.getRemain());
                v.put("profile", c.getProfile());
                v.put("comment", c.getComment());
                db.insert(TABLE_CARDS, null, v);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void updateCardProfile(String name, String newProfile) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("profile", newProfile);
        db.update(TABLE_CARDS, v, "name = ?", new String[]{name});
    }

    // حذف كرت من أي مكان (الدالة القديمة)
    public void deleteCard(String name) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_CARDS, "name = ?", new String[]{name});
    }

    // --- الدالة المطلوبة: حذف الكرت من مجلد محدد فقط بناءً على طلبك ---
    public boolean deleteCardFromFolder(String cardName, long folderId) {
        SQLiteDatabase db = this.getWritableDatabase();
        // تم تصحيح اسم الجدول إلى saved_cards
        int deletedRows = db.delete(TABLE_CARDS, "name = ? AND folder_id = ?", 
                          new String[]{cardName, String.valueOf(folderId)});
        return deletedRows > 0;
    }

    public Cursor getAllFolders() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT * FROM " + TABLE_FOLDERS + " ORDER BY id DESC", null);
    }

    public List<CardModel> getCardsByFolder(long folderId) {
        List<CardModel> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT * FROM " + TABLE_CARDS + " WHERE folder_id = ?", new String[]{String.valueOf(folderId)});
        
        if (cursor != null && cursor.moveToFirst()) {
            do {
                list.add(new CardModel(
                        cursor.getString(2), 
                        cursor.getString(3), 
                        cursor.getString(4), 
                        cursor.getString(5)
                ));
            } while (cursor.moveToNext());
        }
        if (cursor != null) cursor.close();
        return list;
    }

    public void deleteFolder(long folderId) {
        SQLiteDatabase db = this.getWritableDatabase();
        try {
            db.delete(TABLE_CARDS, "folder_id = ?", new String[]{String.valueOf(folderId)});
            db.delete(TABLE_FOLDERS, "id = ?", new String[]{String.valueOf(folderId)});
        } finally {
            db.close();
        }
    }

    public boolean isFolderNameExists(String name) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT id FROM " + TABLE_FOLDERS + " WHERE name = ?", new String[]{name});
        boolean exists = (cursor != null && cursor.getCount() > 0);
        if (cursor != null) cursor.close();
        return exists;
    }
}
