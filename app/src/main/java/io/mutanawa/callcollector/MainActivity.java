package io.mutanawa.callcollector;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import androidx.work.*;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private EditText token; private Spinner company; private TextView status; private CheckBox acknowledge;
    @Override public void onCreate(Bundle b) { super.onCreate(b);
        LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setPadding(35,35,35,35);
        ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);
        TextView title=new TextView(this);title.setText("FetchCH · Company Call History");title.setTextSize(23);root.addView(title);
        TextView notice=new TextView(this);notice.setText("This company-managed app reads existing and new call records (phone number, contact name when saved, time, type and duration) and uploads them to the company's Mutanawa server. It can include personal calls stored on this phone. Background sync runs approximately every 15 minutes when Android permits. Contact your administrator for access, retention and deletion requests.");notice.setPadding(0,24,0,20);root.addView(notice);
        company=new Spinner(this);company.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"mutanawa","afaq"}));root.addView(company);
        token=new EditText(this);token.setHint("Administrator-issued upload token");token.setSingleLine(true);root.addView(token);
        acknowledge=new CheckBox(this);acknowledge.setText("I have read the collection notice and am authorized to enroll this company phone.");root.addView(acknowledge);
        Button enroll=new Button(this);enroll.setText("Enroll and request permissions");root.addView(enroll);
        Button sync=new Button(this);sync.setText("Synchronize now");root.addView(sync);
        Button stop=new Button(this);stop.setText("Stop synchronization");root.addView(stop);
        status=new TextView(this);status.setPadding(0,20,0,0);root.addView(status);
        String saved=getPreferences(0).getString("company","mutanawa");company.setSelection(saved.equals("afaq")?1:0);
        enroll.setOnClickListener(v->{ if(!acknowledge.isChecked()){msg("Read and acknowledge the notice first.");return;}String t=token.getText().toString().trim();if(t.length()<16){msg("Enter the administrator token.");return;}
            getSharedPreferences("fetch",0).edit().putString("token",t).putString("company",company.getSelectedItem().toString()).putBoolean("enabled",true).apply();token.setText("");
            if(checkSelfPermission(Manifest.permission.READ_CALL_LOG)!=PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG,Manifest.permission.READ_CONTACTS},7);
            else schedule(); });
        sync.setOnClickListener(v->{if(!ready()){msg("Enroll and grant call log permission first.");return;}WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).build());msg("Synchronization queued. Check status after a minute.");});
        stop.setOnClickListener(v->{getSharedPreferences("fetch",0).edit().putBoolean("enabled",false).remove("token").apply();WorkManager.getInstance(this).cancelUniqueWork("fetchch-periodic");msg("Sync disabled and enrollment token cleared.");});
        msg("Device ID: "+deviceId()+"\n"+getSharedPreferences("fetch",0).getString("last","Not synchronized yet"));
    }
    private String deviceId(){return "android-"+Settings.Secure.getString(getContentResolver(),Settings.Secure.ANDROID_ID);}
    private boolean ready(){return getSharedPreferences("fetch",0).getBoolean("enabled",false)&&checkSelfPermission(Manifest.permission.READ_CALL_LOG)==PackageManager.PERMISSION_GRANTED;}
    private void schedule(){if(!ready()){msg("Call log permission is required; enrollment is not active.");return;}
        PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(SyncWorker.class,15,TimeUnit.MINUTES).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("fetchch-periodic",ExistingPeriodicWorkPolicy.KEEP,request);
        WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).build());msg("Enrolled. Initial import queued; future sync is automatic (Android scheduling may delay it).");}
    @Override public void onRequestPermissionsResult(int r,String[] ps,int[] gs){super.onRequestPermissionsResult(r,ps,gs);if(r==7)schedule();}
    private void msg(String s){status.setText(s);}
}
