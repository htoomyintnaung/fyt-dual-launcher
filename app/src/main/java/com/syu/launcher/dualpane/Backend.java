package com.syu.launcher.dualpane;
import android.content.ComponentName;
interface Backend {
    void launch(int pane,ComponentName app);
    void restore(int pane,ComponentName app);
    void closePane(int pane);
    void releaseApp(String packageName,Runnable complete,java.util.function.Consumer<String> failed);
    void parkForUpdate(Runnable complete,java.util.function.Consumer<String> failed);
    void refresh();
    void visible(boolean visible);
    void release();
    default void touch(int pane,android.view.MotionEvent event){}
    default void back(int pane){}
}
