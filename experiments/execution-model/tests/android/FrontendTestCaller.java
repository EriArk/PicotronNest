package art.picotronnest.executionlab;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;

/** Separate UID, disposable emulator only. A fixed owned URI or a user-picked document. */
public final class FrontendTestCaller extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Button play=new Button(this);
        play.setText("Select fixture again"); setContentView(play);
        play.setOnClickListener(v -> select());
        if (state==null) select();
    }
    private void select() {
        String mode=getIntent().getStringExtra("mode");
        if ("pick".equals(mode)) {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"),1);
            return;
        }
        ManagementDocuments.release=true;
        Uri uri=Uri.parse("content://art.picotronnest.screenshottest.management/owned.p64");
        if ("unreadable".equals(mode)) uri=uri.buildUpon().path("/missing.p64").build();
        launch(uri,!"no-grant".equals(mode));
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==1 && result==RESULT_OK && data!=null && data.getData()!=null) launch(data.getData(),true);
    }
    private void launch(Uri uri,boolean grant) {
        Intent play=new Intent(Intent.ACTION_VIEW,uri)
                .setClassName("art.picotronnest","art.picotronnest.executionlab.FrontendActivity");
        if (grant) play.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(play);
    }
}
