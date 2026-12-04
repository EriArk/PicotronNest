package art.picotronnest.executionlab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.widget.TextView;
import java.io.IOException;

/** Explicit VIEW only. The only data crossing into setup is our own request identifier. */
public final class FrontendActivity extends Activity {
    static final String REQUEST="frontend_request";
    private final CancellationSignal query=new CancellationSignal();
    private final Handler timer=new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private FrontendCart cart;
    private boolean resumed, prepared, handedOff;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state!=null) {
            // Setup and gameplay own their own Activities. Never replay an interrupted provider read.
            fail("Opening the cartridge was interrupted. Select it again in your frontend.");
            return;
        }
        Intent intent=getIntent();
        Uri uri=intent.getData();
        int read=Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if (!Intent.ACTION_VIEW.equals(intent.getAction()) || uri==null || !"content".equals(uri.getScheme())
                || uri.getAuthority()==null || uri.getAuthority().isEmpty() || (intent.getFlags()&read)==0
                || checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),read)!=PackageManager.PERMISSION_GRANTED) {
            fail("Choose a cartridge through a frontend that shares a readable Android content URI.");
            return;
        }
        if (MainActivity.isManagedRunning()) { fail("Quit the open Picotron session before starting another game."); return; }
        try { cart=FrontendCart.begin(getCacheDir()); }
        catch (IOException unavailable) { fail(unavailable.getMessage()); return; }

        TextView status=new TextView(this); status.setText("Opening Picotron cartridge…"); setContentView(status);
        timer.postDelayed(query::cancel,15000);
        new Thread(() -> {
            try {
                String name;
                try (Cursor row=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null,query)) {
                    if (row==null || !row.moveToFirst()) throw new IOException("The provider did not supply a cartridge name.");
                    name=row.getString(row.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));
                }
                timer.removeCallbacksAndMessages(null);
                AndroidRuntimeStore.readDocument(this,uri,() -> cancelled,input -> {
                    cart.stage(input,name,() -> cancelled); return null;
                });
                runOnUiThread(() -> {
                    if (cancelled || isFinishing() || isDestroyed()) { discard(cart); return; }
                    prepared=true; continueToSetup();
                });
            } catch (Exception invalid) {
                discard(cart);
                runOnUiThread(() -> { if (!cancelled && !isFinishing() && !isDestroyed())
                    fail(invalid instanceof IOException ? invalid.getMessage() : "The cartridge provider could not share this file."); });
            } finally { timer.removeCallbacksAndMessages(null); }
        },"frontend-cartridge").start();
    }

    @Override protected void onResume() {
        super.onResume(); resumed=true; continueToSetup();
    }

    @Override protected void onPause() {
        resumed=false; super.onPause();
    }

    private void continueToSetup() {
        if (!resumed || !prepared || handedOff || isFinishing()) return;
        prepared=false;
        try {
            startActivity(new Intent(this,RuntimeSetupActivity.class)
                    .putExtra("auto_launch",true).putExtra(REQUEST,cart.id));
            handedOff=true; finish();
        } catch (RuntimeException unavailable) { discard(cart); fail("Picotron setup is unavailable."); }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        android.widget.Toast.makeText(this,"Finish opening the current cartridge first.",android.widget.Toast.LENGTH_SHORT).show();
    }

    static void discard(FrontendCart cart) {
        if (cart!=null) try { cart.release(); }
        catch (IOException error) { android.util.Log.w("PicotronNest","Temporary cartridge cleanup deferred."); }
    }

    private void fail(String message) {
        new AlertDialog.Builder(this).setTitle("Could not open cartridge").setMessage(message)
                .setPositiveButton("Return",(d,w) -> finish()).setOnCancelListener(d -> finish()).show();
    }

    @Override protected void onDestroy() {
        if (!handedOff) { cancelled=true; query.cancel(); if (prepared) discard(cart); }
        super.onDestroy();
    }
}
