package io.mutanawa.callcollector;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.content.Context;
import android.content.RestrictionsManager;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.work.*;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private TextView status;
    private static final int REQUEST=31;
    @Override public void onCreate(Bundle state){super.onCreate(state);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setPadding(32,48,32,32);layout.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ScrollView scroll=new ScrollView(this);scroll.addView(layout);setContentView(scroll);
        TextView title=new TextView(this);title.setText("سجل المكالمات - FetchCH");title.setTextSize(25);title.setGravity(Gravity.CENTER);layout.addView(title);
        TextView disclosure=new TextView(this);disclosure.setText("تطبيق مخصص لأجهزة العمل المُدارة من الشركة. بعد منح الأذونات، يقرأ سجل المكالمات الموجود والجديد، بما في ذلك الأرقام وأسماء جهات الاتصال المحفوظة إن توفرت، ونوع المكالمة وتاريخها ومدتها، ويرسل هذه البيانات إلى خادم الشركة. قد يشمل ذلك مكالمات شخصية محفوظة على الجهاز. تتم المزامنة دورياً حسب قيود نظام أندرويد. للاستفسار عن الوصول إلى البيانات أو مدة الاحتفاظ بها أو طلب حذفها، يرجى التواصل مع إدارة الشركة.");disclosure.setTextSize(16);disclosure.setPadding(0,28,0,28);layout.addView(disclosure);
        Button grant=new Button(this);grant.setText("منح الأذونات وبدء التشغيل");layout.addView(grant);
        status=new TextView(this);status.setTextSize(16);status.setPadding(0,28,0,0);layout.addView(status);
        grant.setOnClickListener(v->{if(!hasPermissions())requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG,Manifest.permission.READ_CONTACTS},REQUEST);else safeSchedule();});
        showStatus();
        if(hasPermissions())safeSchedule();
    }
    private boolean hasPermissions(){return checkSelfPermission(Manifest.permission.READ_CALL_LOG)==PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;}
    private boolean configured(){try { RestrictionsManager rm=(RestrictionsManager)getSystemService(Context.RESTRICTIONS_SERVICE);Bundle b=rm==null?null:rm.getApplicationRestrictions();return b!=null && b.getString("upload_token","").length()>=16; } catch(Exception e){Log.e("FetchCH","Managed configuration unavailable",e);return false;} }
    private void safeSchedule(){
        try { schedule(); } catch (Exception e) {
            Log.e("FetchCH", "Unable to initialize synchronization", e);
            if(status!=null) status.setText("تعذر بدء المزامنة. يرجى إعادة فتح التطبيق أو التواصل مع مسؤول النظام.");
        }
    }
    private void schedule(){if(!hasPermissions()){showStatus();return;}if(!configured()){showStatus();return;}
        Constraints net=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        PeriodicWorkRequest periodic=new PeriodicWorkRequest.Builder(SyncWorker.class,15,TimeUnit.MINUTES).setConstraints(net).build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("fetchch-periodic",ExistingPeriodicWorkPolicy.KEEP,periodic);
        WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).setConstraints(net).build());showStatus();}
    private void showStatus(){if(status==null)return;String msg=!hasPermissions()?"يرجى منح أذونات سجل المكالمات وجهات الاتصال":!configured()?"بانتظار إعداد الجهاز من مسؤول الشركة عبر Hexnode":"التطبيق يعمل تلقائياً في الخلفية";String last=getSharedPreferences("fetch",0).getString("last","");status.setText(msg+(last.isEmpty()?"":"\n"+last));}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==REQUEST && hasPermissions())safeSchedule();else showStatus();}
    @Override protected void onResume(){super.onResume();showStatus();}
}
