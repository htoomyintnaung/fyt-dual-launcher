package com.syu.launcher.dualpane;

import android.os.*;

/** Fixed operations only: deliberately not a general-purpose shell command API. */
final class BridgeProtocol {
    static final String DESCRIPTOR="com.syu.launcher.dualpane.DisplayBridge.v1";
    static final String AUTHORITY="com.syu.launcher.dualpane.bridge";
    static final int HELLO=1,CREATE=2,RESIZE=3,LAUNCH=4,STATE=5,CLOSE=6,TOUCH=7,STOP=8,STATUS=9,KEY=10,SURFACE=11;
    static final int CAMERA_INFO=12,CAMERA_SIZE=13,CAMERA_OPEN=14,CAMERA_CLOSE=15,CAMERA_STATE=16;
    static final int CAMERA_SCAN_START=17,CAMERA_SCAN_STATUS=18,CAMERA_SCAN_STOP=19;
    static final int CLOSE_WAIT=20;
    static final int RESTORE=21;
    static final int SECONDARY_STATE=22;
    static final int SECONDARY_HOME=23;
    interface Writer {void write(Parcel p);}
    static Parcel call(IBinder service,int operation,Writer writer)throws Exception{
        Parcel request=Parcel.obtain(),reply=Parcel.obtain();
        try{request.writeInterfaceToken(DESCRIPTOR);if(writer!=null)writer.write(request);
            if(!service.transact(operation,request,reply,0))throw new IllegalStateException("Unknown helper operation");
            reply.readException();return reply;
        }catch(Exception e){reply.recycle();throw e;}finally{request.recycle();}
    }
    static void run(IBinder service,int operation,Writer writer)throws Exception{Parcel result=call(service,operation,writer);result.recycle();}
}
