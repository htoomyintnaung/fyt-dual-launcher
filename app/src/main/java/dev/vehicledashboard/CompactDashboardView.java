package dev.vehicledashboard;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

/** Read-only third column with the full dashboard's horizontal vehicle renderer. */
public final class CompactDashboardView extends View implements CanClient.Listener {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer,Integer> values=new HashMap<>();
    private final DashboardView vehicle;
    private final RectF vehicleBounds=new RectF(0,49,360,209);
    private CanClient client;
    private boolean live;
    private long turnSeen;
    private String status="OFFLINE";
    private static final int WHITE=0xfff1f5f5,MUTED=0xffa3aaaa,TEAL=0xff36d9af;
    public CompactDashboardView(Context context){
        super(context);setBackgroundColor(Color.BLACK);
        vehicle=new DashboardView(context,new DashboardView.Host(){
            public Integer data(int code){return CompactDashboardView.this.data(code);}
            public Integer door(int code){
                boolean swap=getContext().getSharedPreferences("dev.vehicledashboard.MainActivity",0).getBoolean("swapRear",false);
                return valid(Model.doorCode(code,swap),0,1);
            }
            public void panel(String category){} // No vehicle commands or panels in compact view.
        });
        setContentDescription("MyPorsche compact dashboard. Horizontal vehicle, energy flow, charge, range and current trip. Read-only.");
    }
    public void start(){if(client!=null)return;client=new CanClient(getContext(),this);client.start();}
    public void stop(){if(client!=null){client.close();client=null;}live=false;values.clear();vehicle.resetEnergy();status="OFFLINE";invalidate();}
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
    @Override public void state(String text,boolean connected){live=connected;if(!connected){values.clear();vehicle.resetEnergy();}status=connected?"WAITING FOR VEHICLE DATA":"OFFLINE";invalidate();}
    @Override public void error(String text){status="CONNECTION ERROR";invalidate();}
    @Override public void value(int code,int value){
        if(code==1000&&!Integer.valueOf(value).equals(values.get(1000))){values.clear();vehicle.resetEnergy();}
        if(code==Model.TURN_BITS)turnSeen=SystemClock.elapsedRealtime();
        values.put(code,value);
        status=Model.supportsProfile(values.get(1000))?"LIVE VEHICLE DATA":values.containsKey(1000)?"UNSUPPORTED PROFILE":"WAITING FOR VEHICLE DATA";
        invalidate();
    }
    private Integer data(int code){
        if(code==Model.TURN_BITS&&SystemClock.elapsedRealtime()-turnSeen>3000)return null;
        return live&&Model.supportsProfile(values.get(1000))?values.get(code):null;
    }
    private Integer valid(int code,int min,int max){Integer v=data(code);return v!=null&&v>=min&&v<=max?v:null;}
    private String number(int code,String suffix){Integer v=valid(code,0,65534);return v==null?"—":v+suffix;}
    private void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align align){
        paint.setShader(null);paint.setColor(color);paint.setStyle(Paint.Style.FILL);paint.setTextSize(size);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextAlign(align);c.drawText(s,x,y,paint);
    }
    private void row(Canvas c,String label,String value,float y,int color){
        text(c,label,18,y,11,MUTED,Paint.Align.LEFT);text(c,value,342,y,13,color,Paint.Align.RIGHT);
    }
    private void metric(Canvas c,String label,String value,String unit,float x,float y){
        text(c,label,x,y,9,MUTED,Paint.Align.LEFT);
        paint.setTextSize(20);float size=Math.min(20,140f/Math.max(1,paint.measureText(value+" "+unit))*20);
        text(c,value+("—".equals(value)?"":" "+unit),x,y+21,size,WHITE,Paint.Align.LEFT);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float scale=Math.min(getWidth()/360f,getHeight()/434f);
        c.save();c.translate((getWidth()-360*scale)/2,(getHeight()-434*scale)/2);c.scale(scale,scale);
        text(c,status,18,12,8,live&&Model.supportsProfile(values.get(1000))?TEAL:MUTED,Paint.Align.LEFT);
        text(c,Model.speed(data(Model.SPEED)),18,46,32,WHITE,Paint.Align.LEFT);
        text(c,"km/h",90,44,11,MUTED,Paint.Align.LEFT);
        text(c,Model.ambientTemperature(data(Model.AMBIENT_TEMP)),342,42,16,MUTED,Paint.Align.RIGHT);
        long now=SystemClock.uptimeMillis();boolean animate=vehicle.drawCompactVehicle(c,vehicleBounds,now);
        Integer charge=valid(140,0,100);
        boolean boost=Model.boostActive(data(132));
        Model.EnergyState energy=new Model.EnergyState(valid(134,0,1),valid(135,0,1),valid(136,0,1),valid(137,0,1),valid(138,0,1),valid(139,0,1));
        text(c,charge==null?"—":charge+"%",18,233,28,boost?0xffff4968:WHITE,Paint.Align.LEFT);
        text(c,number(141," km"),342,233,23,WHITE,Paint.Align.RIGHT);
        text(c,"BATTERY CHARGE",18,249,9,MUTED,Paint.Align.LEFT);
        text(c,"ELECTRIC RANGE",342,249,9,MUTED,Paint.Align.RIGHT);
        row(c,"Driving",energy.drivingSource(),270,WHITE);
        row(c,"Charging",energy.chargingSource(),290,TEAL);
        row(c,"Total range",number(150," km"),310,WHITE);
        paint.setColor(0xff303030);c.drawRect(18,322,342,323,paint);
        text(c,"CURRENT TRIP",18,340,10,MUTED,Paint.Align.LEFT);
        metric(c,"DURATION (h:mm)",Model.tripTime(data(152)),"",18,358);
        metric(c,"DISTANCE",Model.tripDistance(data(153)),"km",190,358);
        metric(c,"AVG CONSUMPTION",Model.tripKmPerLiter(data(154)),"km/L",18,402);
        metric(c,"AVG SPEED",Model.tripTenths(data(155)),"km/h",190,402);
        c.restore();
        if(animate&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(33);
    }
}
