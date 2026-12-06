package dev.vehicledashboard;

import java.util.HashMap;
import java.util.Map;

/** Uses exactly the same profile, percentage and provisional flow interpretation as MyPorsche. */
final class BatteryStatusState {
    private final Map<Integer,Integer> values=new HashMap<>();
    private boolean live;
    void connected(boolean value){live=value;if(!value)values.clear();}
    void value(int code,int value){
        if(code==1000&&!Integer.valueOf(value).equals(values.get(1000)))values.clear();
        values.put(code,value);
    }
    private Integer data(int code){return live&&Model.supportsProfile(values.get(1000))?values.get(code):null;}
    Integer percent(){Integer n=data(140);return n!=null&&n>=0&&n<=100?n:null;}
    int direction(){
        if(percent()==null)return 0;
        return new Model.EnergyState(data(134),data(135),data(136),data(137),data(138),data(139)).direction;
    }
}
