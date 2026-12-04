package art.picotronnest.executionlab;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shared desktop host for managed sessions and explicit diagnostic launches. */
public class MainActivity extends Activity {
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static volatile boolean managedRunning;
    static boolean isManagedRunning() { return RUNNING.get() && managedRunning; }
    private static volatile FrontendPlay playing;
    private FrontendPlay frontend;
    private boolean failureShown;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable receipt=new Runnable() {
        @Override public void run() {
            if (frontend==null || frontend.confirmed || failureShown || isFinishing() || isDestroyed()) return;
            if (frontend.error==null && playing==frontend) { handler.postDelayed(this,250); return; }
            String reason=frontend.error==null ? "The managed session ended before the game started." : frontend.error;
            if (playing==frontend && (inputControls==null || inputControls.menu==null)) {
                handler.postDelayed(this,250); return;
            }
            failureShown=true;
            new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Cartridge launch failed").setMessage(reason)
                    .setPositiveButton("Return",(dialog,which) -> {
                        if (playing!=frontend) finish();
                        else inputControls.menu.quitFrontend();
                    }).setCancelable(false).show();
        }
    };
    private DesktopView desktop;
    private LabInputControls inputControls;
    private boolean keyboardControls;
    private boolean managedRuntime;
    private WorkstationOverlay overlay;
    final DesktopView desktopView() { return desktop; }
    final LabInputControls inputControls() { return inputControls; }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (overlay!=null && overlay.key(event)) return true;
        return inputControls!=null && inputControls.key(event) || super.dispatchKeyEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
        if (overlay!=null && overlay.drawerOpen() && event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK)) return true;
        return super.dispatchGenericMotionEvent(event);
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused); if (inputControls!=null) inputControls.focus(focused);
    }

    @Override protected void onResume() {
        super.onResume(); handler.post(receipt); AudioReceiver.foreground(true); if (inputControls!=null) inputControls.resume();
    }
    @Override protected void onDestroy() {
        if (inputControls!=null) inputControls.close(); super.onDestroy();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(receipt);
        if (overlay!=null) overlay.closeDrawer();
        AudioReceiver.foreground(false);
        if (inputControls!=null) inputControls.pause();
        if (BuildConfig.DESKTOP) DesktopView.releaseInput();
        super.onPause();
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (android.content.Intent.ACTION_MAIN.equals(getIntent().getAction()) && RUNNING.get() && managedRunning)
            getIntent().putExtra("managed_runtime",true);
        if (getIntent().getBooleanExtra("storage_controls",false)
                || android.content.Intent.ACTION_MAIN.equals(getIntent().getAction()) && !getIntent().getBooleanExtra("managed_runtime",false)) {
            startActivity(new android.content.Intent(this,RuntimeSetupActivity.class)
                    .putExtra("auto_launch",!getIntent().getBooleanExtra("storage_controls",false))); finish(); return;
        }
        managedRuntime=getIntent().getBooleanExtra("managed_runtime",false);
        String requestId=managedRuntime ? getIntent().getStringExtra(FrontendActivity.REQUEST) : null;
        if (requestId!=null && saved!=null) {
            frontend=playing;
            if (frontend==null || !requestId.equals(frontend.request.id)) {
                android.widget.Toast.makeText(this,"The previous session ended. Reopen PicotronNest for recovery.",android.widget.Toast.LENGTH_LONG).show();
                finish(); return;
            }
        }
        boolean sessionControls=managedRuntime || getIntent().getBooleanExtra("session_controls",false);
        keyboardControls=sessionControls || getIntent().getBooleanExtra("keyboard_controls",false);
        TextView text = new TextView(this);
        text.setText("PicotronNest execution probe\nResults are saved in app-private storage.");
        text.setPadding(24, 48, 24, 24);
        if (BuildConfig.DESKTOP) {
            if (keyboardControls || getIntent().getBooleanExtra("input_controls",false)) {
                CursorProfile profile;
                InputSettings settings;
                try {
                    settings=managedRuntime ? InputSettings.load(this) : null;
                    profile=managedRuntime ? settings.profile : LabInputControls.parseProfile(getIntent().getStringExtra("cursor_profile"));
                }
                catch (java.io.IOException invalid) {
                    text.setText("Invalid input settings. Open Input settings in setup and save new bindings.");
                    if (requestId!=null) { rejectRequest(requestId,text.getText()); return; }
                    setContentView(text); return; // Reject configuration before starting any runtime.
                }
                int[] menuKeys=managedRuntime ? settings.menu : sessionControls ? new int[]{getIntent().getIntExtra("menu_key",108),
                    getIntent().getIntExtra("menu_accept_key",96),getIntent().getIntExtra("menu_cancel_key",97)} : null;
                if (menuKeys!=null) {
                    java.util.HashSet<Integer> codes=new java.util.HashSet<>();
                    boolean valid=true;
                    for (int code:menuKeys) if (code<=0 || code>65535 || code>=19 && code<=22 || !codes.add(code)) valid=false;
                    if (profile!=null) {
                        for (int i=2;i<8;i++) if (profile.control(i)==menuKeys[0]) valid=false;
                        for (int i=0;i<5;i++) if (profile.action(i)==menuKeys[0]) valid=false;
                    }
                    if (!valid) { desktop=null; text.setText("Invalid session menu bindings."); if (requestId!=null) { rejectRequest(requestId,text.getText()); return; } setContentView(text); return; }
                }
                desktop=new DesktopView(this);
                desktop.workstation=managedRuntime;
                inputControls=new LabInputControls(this,desktop,profile,keyboardControls,menuKeys);
                inputControls.workstation=managedRuntime;
                if (managedRuntime) {
                    overlay=new WorkstationOverlay(this,desktop,inputControls); setContentView(overlay); immersive();
                    if (android.os.Build.VERSION.SDK_INT>=33)
                        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,overlay::back);
                } else {
                android.widget.LinearLayout layout=new android.widget.LinearLayout(this);
                layout.setOrientation(android.widget.LinearLayout.VERTICAL);
                layout.addView(inputControls.view);
                layout.addView(desktop,new android.widget.LinearLayout.LayoutParams(-1,0,1));
                setContentView(layout);
                }
            } else { desktop=new DesktopView(this); setContentView(desktop); }
        } else setContentView(text);
        if (BuildConfig.DESKTOP) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            // DesktopView fits against root IME insets; system panning would hide the host controls.
            getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        }
        if (saved!=null) return;
        if (!RUNNING.compareAndSet(false,true)) {
            if (requestId!=null) {
                rejectRequest(requestId,"Quit the open Picotron session first.");
            }
            return;
        }
        if (requestId!=null) {
            try { frontend=new FrontendPlay(new FrontendCart(getCacheDir(),requestId)); }
            catch (java.io.IOException invalid) {
                RUNNING.set(false);
                rejectRequest(requestId,invalid.getMessage()); return;
            }
        }
        playing=frontend;
        managedRunning=managedRuntime;
        LabSession.clear();
        android.content.Context app = getApplicationContext();
        if (managedRuntime) {
            try { startForegroundService(new android.content.Intent(this,RuntimeService.class)); }
            catch (RuntimeException error) { if (frontend!=null) FrontendActivity.discard(frontend.request); playing=null; managedRunning=false; RUNNING.set(false); text.setText("Could not start the session service. Reopen PicotronNest and retry."); setContentView(text); return; }
        }
        new Thread(() -> {
            try { runProbe(app); }
            finally {
                LabSession finished=LabSession.current();
                try { if (managedRuntime) app.stopService(new android.content.Intent(app,RuntimeService.class)); }
                catch (RuntimeException error) { if (finished!=null) finished.fail("Session service cleanup failed"); }
                finally {
                    if (frontend!=null) FrontendActivity.discard(frontend.request);
                    playing=null; managedRunning=false; RUNNING.set(false);
                    // ExecutionProbe has returned: reports, runtime lease and process guard are closed.
                    if (finished!=null) finished.released();
                }
            }
        }, "execution-probe").start();
    }

    private void rejectRequest(String id,CharSequence message) {
        try {
            FrontendCart pending=new FrontendCart(getCacheDir(),id);
            pending.resumePending();
            FrontendActivity.discard(pending);
        }
        catch (java.io.IOException invalid) { /* malformed internal identifier has no directory */ }
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show(); finish();
    }

    void restartAfterExit(LabSession previous) {
        if (!managedRuntime || RUNNING.get() || LabSession.current()!=previous || !previous.exit.claimRestart()) return;
        try {
            startActivity(new android.content.Intent(this,MainActivity.class)
                    .putExtra("managed_runtime",true).putExtra("session_controls",true));
            finish();
        } catch (RuntimeException error) {
            new android.app.AlertDialog.Builder(this).setTitle("Picotron could not restart")
                    .setMessage("The previous session is closed. Reopen PicotronNest to try again. Saved projects and diagnostics are retained.")
                    .setPositiveButton("OK",null).show();
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (managedRuntime && overlay!=null) overlay.back(); else super.onBackPressed();
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        if (android.os.Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController bars=getWindow().getInsetsController();
            if (bars!=null) {
                bars.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(android.view.WindowInsets.Type.systemBars());
            }
        } else getWindow().getDecorView().setSystemUiVisibility(5894);
    }

    /** Test subclasses replace only the owned process, retaining the real lifecycle gate. */
    protected void runProbe(android.content.Context app) {
        ExecutionProbe probe=new ExecutionProbe(app,keyboardControls,managedRuntime);
        probe.frontend=frontend;
        probe.run();
    }
}
