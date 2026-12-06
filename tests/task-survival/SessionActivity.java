package dev.dualpane.sessionfixture;
import android.app.Activity;
import android.os.*;
import android.widget.TextView;
import java.io.*;

/** Emulator fixture: intentionally volatile session state, never restored from a Bundle. */
public final class SessionActivity extends Activity {
    private final String session=java.util.UUID.randomUUID().toString();
    private final long started=SystemClock.elapsedRealtime();
    public void onCreate(Bundle state){super.onCreate(state);TextView label=new TextView(this);label.setText(getPackageName()+"\nSession: "+session);label.setTextSize(24);setContentView(label);}
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter writer,String[] args){super.dump(prefix,fd,writer,args);writer.println("SESSION_PROBE package="+getPackageName()+" session="+session+" task="+getTaskId()+" display="+getDisplay().getDisplayId()+" age="+(SystemClock.elapsedRealtime()-started));}
}
