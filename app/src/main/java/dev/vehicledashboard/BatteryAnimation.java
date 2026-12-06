package dev.vehicledashboard;

/** Interpolates reported SOC only; moving bands never fabricate a charge increase. */
final class BatteryAnimation {
    private Integer target;
    private float from;
    private long changed;
    void set(Integer charge,long now){
        if(charge!=null&&(charge<0||charge>100))charge=null;
        if(charge==null){target=null;return;}
        if(charge.equals(target))return;
        from=target==null?charge:value(now);target=charge;changed=now;
    }
    float value(long now){
        if(target==null)return Float.NaN;
        float t=Math.max(0,Math.min(1,(now-changed)/650f));float smooth=t*t*(3-2*t);
        return from+(target-from)*smooth;
    }
    boolean settling(long now){return target!=null&&from!=target&&now-changed<650;}
    static float phase(long now,int direction){float t=Math.floorMod(now,2400)/2400f;return direction>0?1-t:t;}
}
