package io.mutanawa.callcollector;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PERMISSION_REQUEST = 101, EXPORT_REQUEST = 102;
    private TextView status;
    private DB db;
    private static class DB extends SQLiteOpenHelper {
        DB(Context c) { super(c, "calls.db", null, 1); }
        public void onCreate(SQLiteDatabase d) { d.execSQL("CREATE TABLE numbers (number TEXT PRIMARY KEY, last_seen INTEGER NOT NULL, occurrences INTEGER NOT NULL DEFAULT 1)"); }
        public void onUpgrade(SQLiteDatabase d,int a,int b) {}
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b); db = new DB(this);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(32,48,32,32);
        TextView title = new TextView(this); title.setText("Call History Collector"); title.setTextSize(23); l.addView(title);
        TextView note = new TextView(this); note.setText("For authorized company devices only. Call log access requires permission. Numbers remain on this device until you export them."); note.setPadding(0,20,0,24); l.addView(note);
        Button collect = new Button(this); collect.setText("Give All Permissions"); collect.setOnClickListener(v -> requestOrCollect()); l.addView(collect);
        status = new TextView(this); status.setPadding(0,24,0,0); l.addView(status);
        setContentView(l); showCount("Ready");
    }
    private void showCount(String message) {
        try (Cursor c = db.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM numbers",null)) {
            c.moveToFirst(); status.setText(message + "\nUnique numbers stored: " + c.getInt(0));
        }
    }
    private void requestOrCollect() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, PERMISSION_REQUEST);
        } else collect();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode,permissions,grants);
        if (requestCode == PERMISSION_REQUEST) {
            if (grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED) collect();
            else showCount("Permission denied. Enable Call Logs permission in Android Settings if permitted.");
        }
    }
    private String normalize(String raw) {
        if (raw == null) return "";
        String s=raw.trim(); boolean plus=s.startsWith("+");
        s=s.replaceAll("[^0-9]", "");
        if (s.length()<5) return "";
        return (plus?"+":"")+s;
    }
    private void collect() {
        int scanned=0, added=0;
        SQLiteDatabase d=db.getWritableDatabase();
        d.beginTransaction();
        try (Cursor c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.NUMBER, CallLog.Calls.DATE}, null, null, null)) {
            if (c==null) { showCount("Call log unavailable on this device."); return; }
            while (c.moveToNext()) {
                scanned++; String n=normalize(c.getString(0)); if(n.isEmpty())continue;
                long when=c.getLong(1);
                ContentValues values=new ContentValues(); values.put("number",n); values.put("last_seen",when); values.put("occurrences",1);
                long result=d.insertWithOnConflict("numbers",null,values,SQLiteDatabase.CONFLICT_IGNORE);
                if(result!=-1)added++;
                else d.execSQL("UPDATE numbers SET occurrences=occurrences+1, last_seen=MAX(last_seen,?) WHERE number=?",new Object[]{when,n});
            }
            d.setTransactionSuccessful();
        } catch (SecurityException e) { showCount("Android denied call log access: "+e.getMessage()); return; }
        catch (Exception e) { showCount("Collection error: "+e.getMessage()); return; }
        finally { d.endTransaction(); }
        showCount("Scanned "+scanned+" call entries; added "+added+" new unique numbers. Choose where to save the CSV file.");
        export();
    }
    private void export() {
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv"); i.putExtra(Intent.EXTRA_TITLE,"unique_call_numbers.csv");
        startActivityForResult(i,EXPORT_REQUEST);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=EXPORT_REQUEST || resultCode!=RESULT_OK || data==null || data.getData()==null)return;
        try (OutputStream out=getContentResolver().openOutputStream(data.getData());
             Cursor c=db.getReadableDatabase().rawQuery("SELECT number FROM numbers ORDER BY number",null)) {
            if(out==null)throw new IOException("Could not open output file");
            out.write("phone_number\r\n".getBytes(StandardCharsets.UTF_8));
            while(c.moveToNext()) {
                String number=c.getString(0);
                // Quote and prefix as Excel text to preserve leading zeroes and plus signs.
                String cell="\"="+"\"\""+number.replace("\"", "")+"\"\""+"\"\r\n";
                out.write(cell.getBytes(StandardCharsets.UTF_8));
            }
            showCount("CSV exported successfully.");
        } catch(Exception e) { showCount("Export failed: "+e.getMessage()); }
    }
}
