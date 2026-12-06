package com.syu.launcher.dualpane;
/** Owner-thread gate: one outstanding batch and one dirty bit, never a backlog. */
final class WorkGate {
    private boolean busy,dirty;
    boolean begin(){if(busy){dirty=true;return false;}busy=true;return true;}
    boolean complete(){busy=false;boolean retry=dirty;dirty=false;return retry;}
}
