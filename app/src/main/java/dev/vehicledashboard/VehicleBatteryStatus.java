package dev.vehicledashboard;

import android.content.Context;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** One read-only connection shared by launcher, drawer and settings status bars. Main thread only. */
public final class VehicleBatteryStatus implements CanClient.Listener {
    public interface Listener {void battery(Integer percent,int direction);}
    private static VehicleBatteryStatus instance;
    public static VehicleBatteryStatus get(Context c){
        if(instance==null)instance=new VehicleBatteryStatus(c.getApplicationContext());
        return instance;
    }
    private final Context context;
    private final BatteryStatusState state=new BatteryStatusState();
    private final Set<Listener> listeners=new HashSet<>();
    private CanClient client;
    private VehicleBatteryStatus(Context c){context=c;}
    public void add(Listener listener){
        listeners.add(listener);
        listener.battery(state.percent(),state.direction());
        if(client==null){client=new CanClient(context,this,new int[]{1000,134,135,136,137,138,139,140});client.start();}
    }
    public void remove(Listener listener){
        listeners.remove(listener);
        if(listeners.isEmpty()){if(client!=null){client.close();client=null;}state.connected(false);}
    }
    private void publish(){for(Listener l:new ArrayList<>(listeners))l.battery(state.percent(),state.direction());}
    public void state(String message,boolean connected){state.connected(connected);publish();}
    public void value(int code,int value){state.value(code,value);publish();}
    public void error(String message){state.connected(false);publish();}
}
