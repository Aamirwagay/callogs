package io.mutanawa.callcollector;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.RestrictionsManager;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.*;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.Settings;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

public class SyncWorker extends Worker {
    private static final String URL="https://mutanawa.io/call-history/ingest.php";
    private final Context context;
    public SyncWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);context=c;}
    static class BundleConfig {
        final String token,company;
        BundleConfig(RestrictionsManager rm){android.os.Bundle b=null;try{if(rm!=null)b=rm.getApplicationRestrictions();}catch(Exception ignored){}token=b==null?"":b.getString("upload_token","");String c=b==null?"mutanawa":b.getString("company","mutanawa");company="afaq".equals(c)?"afaq":"mutanawa";}
    }
    static class Store extends SQLiteOpenHelper {
        Store(Context c){super(c,"fetchch_pending.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE pending (id INTEGER PRIMARY KEY, phone TEXT NOT NULL, contact_name TEXT, type TEXT NOT NULL, time TEXT NOT NULL, duration INTEGER NOT NULL, UNIQUE(id))");d.execSQL("CREATE TABLE seen (id INTEGER PRIMARY KEY)");}
        public void onUpgrade(SQLiteDatabase d,int o,int n){}
    }
    @NonNull public Result doWork(){SharedPreferences prefs=context.getSharedPreferences("fetch",0);
        
        if(context.checkSelfPermission(Manifest.permission.READ_CALL_LOG)!=PackageManager.PERMISSION_GRANTED)return Result.failure();
        RestrictionsManager rm=(RestrictionsManager)context.getSystemService(Context.RESTRICTIONS_SERVICE);
        BundleConfig cfg=new BundleConfig(rm);String token=cfg.token;if(token.length()<16)return Result.retry();
        try(Store store=new Store(context)){
            importCalls(store);
            int uploaded=0;
            while(true){JSONArray events=new JSONArray();ArrayList<Long> ids=new ArrayList<>();
                try(Cursor c=store.getReadableDatabase().rawQuery("SELECT id,phone,contact_name,type,time,duration FROM pending ORDER BY time ASC LIMIT 100",null)){
                    while(c.moveToNext()){ids.add(c.getLong(0));JSONObject e=new JSONObject();e.put("phone",c.getString(1));e.put("contact_name",c.isNull(2)?"":c.getString(2));e.put("call_type",c.getString(3));e.put("call_time",c.getString(4));e.put("duration_seconds",c.getInt(5));events.put(e);}
                }
                if(ids.isEmpty())break;
                JSONObject payload=new JSONObject();payload.put("device_id","android-"+Settings.Secure.getString(context.getContentResolver(),Settings.Secure.ANDROID_ID));payload.put("company",cfg.company);payload.put("events",events);
                int code=post(payload.toString(),token);
                if(code!=200){prefs.edit().putString("last","Upload error HTTP "+code+" at "+new Date()).apply();return code==401||code==403?Result.failure():Result.retry();}
                SQLiteDatabase d=store.getWritableDatabase();d.beginTransaction();try{for(Long id:ids)d.delete("pending","id=?",new String[]{String.valueOf(id)});d.setTransactionSuccessful();}finally{d.endTransaction();}uploaded+=ids.size();
            }
            prefs.edit().putString("last","Last successful sync: "+new Date()+" · records sent: "+uploaded).apply();return Result.success();
        }catch(Exception ex){prefs.edit().putString("last","Sync error: "+ex.getClass().getSimpleName()).apply();return Result.retry();}
    }
    private void importCalls(Store store){
        ContentResolver cr=context.getContentResolver();
        String[] columns={CallLog.Calls._ID,CallLog.Calls.NUMBER,CallLog.Calls.TYPE,CallLog.Calls.DATE,CallLog.Calls.DURATION,CallLog.Calls.CACHED_NAME};
        SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();
        try(Cursor c=cr.query(CallLog.Calls.CONTENT_URI,columns,null,null,CallLog.Calls.DATE+" ASC")){
            if(c==null)throw new IllegalStateException("No call log cursor");
            SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            while(c.moveToNext()){
                String number=normalize(c.getString(1));if(number.isEmpty())continue;
                ContentValues v=new ContentValues();v.put("id",c.getLong(0));v.put("phone",number);
                String name=c.getString(5);
                if((name==null||name.isEmpty())&&context.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED)name=lookupName(cr,number);
                v.put("contact_name",name==null?"":name);v.put("type",type(c.getInt(2)));v.put("time",fmt.format(new Date(c.getLong(3))));v.put("duration",Math.max(0,Math.min(604800,c.getInt(4))));
                ContentValues seen=new ContentValues();seen.put("id",c.getLong(0));if(db.insertWithOnConflict("seen",null,seen,SQLiteDatabase.CONFLICT_IGNORE)!=-1){
                    long queued=db.insertWithOnConflict("pending",null,v,SQLiteDatabase.CONFLICT_IGNORE);
                    if(queued==-1)throw new IllegalStateException("Failed to queue call record");
                }
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    private String lookupName(ContentResolver cr,String number){
        android.net.Uri u=android.net.Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,android.net.Uri.encode(number));
        try(Cursor c=cr.query(u,new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return c.getString(0);}catch(Exception ignored){}return "";
    }
    private String normalize(String raw){if(raw==null)return "";String n=raw.trim();boolean plus=n.startsWith("+");n=n.replaceAll("[^0-9]","");return n.length()<5||n.length()>20?"":(plus?"+":"")+n;}
    private String type(int n){switch(n){case CallLog.Calls.INCOMING_TYPE:return "incoming";case CallLog.Calls.OUTGOING_TYPE:return "outgoing";case CallLog.Calls.MISSED_TYPE:return "missed";case CallLog.Calls.REJECTED_TYPE:return "rejected";default:return "unknown";}}
    private int post(String json,String token)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(URL).openConnection();c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.setRequestProperty("Authorization","Bearer "+token);
        try(OutputStream out=c.getOutputStream()){out.write(json.getBytes(StandardCharsets.UTF_8));}
        int code=c.getResponseCode();c.disconnect();return code;
    }
}
