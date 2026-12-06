package dev.vehicledashboard;
import com.syu.launcher.dualpane.R;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

/** Spatial telemetry only; all hotspots open panels and never send commands. */
final class DashboardView extends View {
    interface Host {Integer data(int code);Integer door(int code);void panel(String category);}
    private final Host host;private final Bitmap car;private final Paint p=new Paint(3);
    private final LinkedHashMap<RectF,String> hits=new LinkedHashMap<>();
    private final float[] doorProgress=new float[6];private long lastFrame;
    private Integer previousCharge;
    private float displayedCharge=Float.NaN,chargeFrom;private long chargeChangedAt;
    void resetEnergy(){previousCharge=null;displayedCharge=Float.NaN;invalidate();}
    void setCharge(Integer charge){long now=SystemClock.uptimeMillis();
        if(charge==null){displayedCharge=Float.NaN;}
        else if(previousCharge==null){displayedCharge=charge;chargeFrom=charge;chargeChangedAt=now;}
        else if(!previousCharge.equals(charge)){chargeFrom=Float.isNaN(displayedCharge)?previousCharge:displayedCharge;chargeChangedAt=now;}
        previousCharge=charge;invalidate();
    }
    private float scale=1,ox,oy;private String pressed;
    private static final int WHITE=0xfff1f5f5,MUTED=0xffb0b0b0,TEAL=0xff36d9af,LINE=0xff555555,AMBER=0xffffb875;
    // Axles and track widths now derive from actual 970 S E-Hybrid dimensions.
    private static final float FRONT_AXLE=VehicleGeometry.FRONT_AXLE,REAR_AXLE=VehicleGeometry.REAR_AXLE;
    private static final float CAR_CENTER_Y=VehicleGeometry.CENTER_Y,BMS_X=VehicleGeometry.BMS_X;
    private static final float ENERGY_CENTER_Y=VehicleGeometry.ENERGY_CENTER_Y;
    private static final float BMS_HALF_WIDTH=42,BMS_HALF_HEIGHT=18;
    private static final float HOOD_HINGE_X=410;
    DashboardView(Context context,Host host){super(context);this.host=host;car=BitmapFactory.decodeResource(getResources(),R.drawable.panamera_horizontal);setFocusable(true);setContentDescription("Panamera. Speed at front, hybrid energy at rear. Tap a wheel for pressures, a graphical door for access, or the illuminated rear hatch glass for PE details.");}
    private void txt(Canvas c,String text,float x,float y,float size,int color,Paint.Align align){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextAlign(align);c.drawText(text,x,y,p);}
    private void line(Canvas c,float x,float y,float tx,float ty,int color){p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(color);c.drawLine(x,y,tx,ty,p);}
    private void rect(Canvas c,RectF r,int fill,int stroke,float radius){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(fill);c.drawRoundRect(r,radius,radius,p);if(stroke!=0){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(stroke);c.drawRoundRect(r,radius,radius,p);}p.setStyle(Paint.Style.FILL);}
    private void hit(RectF r,String panel){hits.put(r,panel);}
    private Integer valid(int code,int min,int max){Integer v=host.data(code);return v!=null&&v>=min&&v<=max?v:null;}
    private String number(int code,int min,int max,String suffix){Integer v=valid(code,min,max);return v==null?"—":v+suffix;}
    /** Reuse the full dashboard's geometry, arrows, battery, doors and lamps.
     * The compact owner schedules frames; this unattached renderer creates no CAN client. */
    boolean drawCompactVehicle(Canvas c,RectF bounds,long now){
        float elapsed=lastFrame==0?.016f:(now-lastFrame)/1000f;lastFrame=now;boolean animate=false;
        for(int i=0;i<6;i++){
            Integer state=host.door(i);float target=Integer.valueOf(1).equals(state)?1:0;
            doorProgress[i]=Model.openingProgress(doorProgress[i],state,elapsed,i==0||i==5?.7f:1/3.5f);
            if(state!=null&&doorProgress[i]!=target)animate=true;
        }
        Integer charge=valid(140,0,100);
        if(!Objects.equals(charge,previousCharge))setCharge(charge);
        if(charge!=null){float t=Math.max(0,Math.min(1,(now-chargeChangedAt)/900f));
            displayedCharge=chargeFrom+(charge-chargeFrom)*t*t*(3-2*t);if(t<1)animate=true;}
        Model.EnergyState energy=new Model.EnergyState(valid(134,0,1),valid(135,0,1),valid(136,0,1),valid(137,0,1),valid(138,0,1),valid(139,0,1));
        float s=Math.min(bounds.width()/720f,bounds.height()/360f);
        c.save();c.translate(bounds.centerX()-570*s,bounds.centerY()-220*s);c.scale(s,s);hits.clear();
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(WHITE);
        c.drawBitmap(car,null,new RectF(210,40,930,400),p);
        lid(c,false);lid(c,true);animate|=powerPaths(c,now,energy);
        door(c,2,466,103,126,false);door(c,4,600,103,115,false);
        door(c,1,466,335,126,true);door(c,3,600,335,115,true);
        wheel(c,143,FRONT_AXLE,VehicleGeometry.MARKER_TOP,false);
        wheel(c,145,REAR_AXLE,VehicleGeometry.MARKER_TOP,false);
        wheel(c,142,FRONT_AXLE,VehicleGeometry.MARKER_BOTTOM,true);
        wheel(c,144,REAR_AXLE,VehicleGeometry.MARKER_BOTTOM,true);
        int direction=charge==null?0:energy.direction;
        c.save();c.concat(lidTransform(true));lidSurface(c,true);hatchBattery(c,now,charge,direction);c.restore();
        animate|=direction!=0;animate|=turnLamps(c,now);c.restore();return animate;
    }
    @Override protected void onDraw(Canvas c){super.onDraw(c);scale=Math.min(getWidth()/1280f,getHeight()/430f);ox=(getWidth()-1280*scale)/2;oy=(getHeight()-430*scale)/2;
        c.save();c.translate(ox,oy);c.scale(scale,scale);hits.clear();
        long now=SystemClock.uptimeMillis();float elapsed=lastFrame==0?.016f:(now-lastFrame)/1000f;lastFrame=now;boolean animate=false;
        for(int i=0;i<6;i++){Integer state=host.door(i);float target=Integer.valueOf(1).equals(state)?1:0;
            doorProgress[i]=Model.openingProgress(doorProgress[i],state,elapsed,i==0||i==5?.7f:1/3.5f);
            if(state!=null&&doorProgress[i]!=target)animate=true;}
        Model.EnergyState energy=new Model.EnergyState(valid(134,0,1),valid(135,0,1),valid(136,0,1),valid(137,0,1),valid(138,0,1),valid(139,0,1));
        // The nose faces left. Right-side doors are above; left-side doors below.
        p.setColor(WHITE);p.setAlpha(255);p.setStyle(Paint.Style.FILL);c.drawBitmap(car,null,new RectF(210,40,930,400),p);
        lid(c,false); // Hood surface, before the schematic energy overlay.
        lid(c,true);  // Cargo aperture; raised hatch is drawn with its battery.
        if(powerPaths(c,now,energy))animate=true;
        hit(new RectF(240,130,330,290),"LIGHTING");hit(new RectF(410,140,490,300),"WIPERS");hit(new RectF(500,145,710,300),"CLIMATE");
        RectF hoodBounds=new RectF();lidOutline(false).computeBounds(hoodBounds,true);hit(hoodBounds,"ACCESS & COMFORT");
        door(c,2,466,103,126,false);door(c,4,600,103,115,false);
        door(c,1,466,335,126,true);door(c,3,600,335,115,true);
        wheel(c,143,FRONT_AXLE,VehicleGeometry.MARKER_TOP,false);
        wheel(c,145,REAR_AXLE,VehicleGeometry.MARKER_TOP,false);
        wheel(c,142,FRONT_AXLE,VehicleGeometry.MARKER_BOTTOM,true);
        wheel(c,144,REAR_AXLE,VehicleGeometry.MARKER_BOTTOM,true);
        control(c,"Lights",VehicleGeometry.FRONT_CONTROL_X,VehicleGeometry.LIGHTS_Y,276,149,"LIGHTING",null);
        openStatus(c,"Hood Open",VehicleGeometry.FRONT_CONTROL_X,VehicleGeometry.HOOD_Y,330,2*CAR_CENTER_Y-172,host.door(0));
        openStatus(c,"Tailgate Open",917,85,880,207,host.door(5));
        control(c,"Access",640,32,650,104,"ACCESS & COMFORT",null);
        control(c,"Wipers",480,38,450,169,"WIPERS",null);
        control(c,"Climate",630,399,555,249,"CLIMATE",null);
        // The front is dedicated to speed.
        txt(c,"GPS SPEED",100,161,12,MUTED,Paint.Align.CENTER);
        txt(c,Model.speed(host.data(Model.SPEED)),100,248,82,WHITE,Paint.Align.CENTER);
        txt(c,"km/h",100,280,17,MUTED,Paint.Align.CENTER);
        txt(c,"AMBIENT",100,316,10,MUTED,Paint.Align.CENTER);
        txt(c,Model.ambientTemperature(host.data(Model.AMBIENT_TEMP)),100,344,23,WHITE,Paint.Align.CENTER);
        // Quiet rear-side summary; protocol indicators stay in the detail drawer.
        Integer charge=valid(140,0,100);
        if(charge!=null){float t=Math.min(1,(now-chargeChangedAt)/900f);float eased=t*t*(3-2*t);
            displayedCharge=chargeFrom+(charge-chargeFrom)*eased;
            if(t<1)animate=true;
        }
        int direction=charge==null?0:energy.direction;
        Matrix hatchTransform=lidTransform(true);
        c.save();c.concat(hatchTransform);
        lidSurface(c,true);hatchBattery(c,now,charge,direction);c.restore();if(direction!=0)animate=true;
        if(turnLamps(c,now))animate=true;
        // Anchor only the summary to the content's right edge, including any
        // horizontal letterbox space. The centered vehicle keeps its geometry.
        float panelOffset=(getWidth()-ox)/scale-1260;
        c.save();c.translate(panelOffset,0);energySummary(c,charge,energy);c.restore();
        hit(new RectF(982+panelOffset,18,1260+panelOffset,215),"PE");
        RectF glassHit=new RectF(737,140,848,291);hatchTransform.mapRect(glassHit);hit(glassHit,"PE");
        hit(new RectF(BMS_X-BMS_HALF_WIDTH-6,ENERGY_CENTER_Y-24,BMS_X+BMS_HALF_WIDTH+6,ENERGY_CENTER_Y+24),"PE");
        c.restore();if(animate&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(33);
    }
    private void energySummary(Canvas c,Integer charge,Model.EnergyState energy){
        rect(c,new RectF(982,18,1260,412),0xff000000,0xff333333,22);
        txt(c,"HYBRID ENERGY",1004,46,11,MUTED,Paint.Align.LEFT);
        txt(c,"↗",1237,47,18,MUTED,Paint.Align.RIGHT);
        txt(c,charge==null?"—":charge+"%",1004,98,42,charge==null?MUTED:WHITE,Paint.Align.LEFT);
        txt(c,number(141,0,65534," km"),1238,96,25,WHITE,Paint.Align.RIGHT);
        txt(c,"CHARGE",1004,115,9,MUTED,Paint.Align.LEFT);
        txt(c,"REMAINING RANGE",1238,115,9,MUTED,Paint.Align.RIGHT);
        rect(c,new RectF(1004,126,1238,129),0xff303030,0,2);
        if(charge!=null&&charge>0)rect(c,new RectF(1004,126,1004+234*charge/100f,129),0x9936d9af,0,2);
        sourceRow(c,"Driving",energy.drivingSource(),151,WHITE);
        sourceRow(c,"Charging",energy.chargingSource(),176,TEAL);
        sourceRow(c,"Total range",number(150,0,65534," km"),201,WHITE);
        line(c,1004,215,1238,215,0xff333333);
        txt(c,"CURRENT TRIP",1004,242,11,MUTED,Paint.Align.LEFT);
        tripMetric(c,"DURATION",Model.tripTime(host.data(152)),"h:mm",1004,266);
        tripMetric(c,"DISTANCE",Model.tripDistance(host.data(153)),"km",1130,266);
        line(c,1004,325,1238,325,0xff242424);
        tripMetric(c,"AVG CONSUMPTION",Model.tripKmPerLiter(host.data(154)),"km/L",1004,346);
        tripMetric(c,"AVG SPEED",Model.tripTenths(host.data(155)),"km/h",1130,346);
    }
    private void sourceRow(Canvas c,String label,String value,float baseline,int accent){
        txt(c,label,1004,baseline,11,MUTED,Paint.Align.LEFT);
        txt(c,value,1238,baseline,16,"—".equals(value)?MUTED:accent,Paint.Align.RIGHT);
    }
    private void tripMetric(Canvas c,String label,String value,String unit,float x,float y){
        txt(c,label,x,y,8.5f,MUTED,Paint.Align.LEFT);
        p.setTextSize(25);float width=p.measureText(value);
        float size=width>108?25*108/width:25;
        txt(c,value,x,y+29,size,"—".equals(value)?MUTED:WHITE,Paint.Align.LEFT);
        txt(c,unit,x,y+46,10,MUTED,Paint.Align.LEFT);
    }
    /** Centered drivetrain spine, e-Hybrid junction and symmetric rear-wheel branches.
     * The junction is schematic, not an independently decoded module. */
    private boolean powerPaths(Canvas c,long now,Model.EnergyState e){
        boolean active=e.engineCharge||e.regenCharge||e.engineDrive||e.batteryDrive;
        int warm=0xffe9bf83;float cy=ENERGY_CENTER_Y,left=BMS_X-BMS_HALF_WIDTH,right=BMS_X+BMS_HALF_WIDTH;
        if(e.engineCharge||e.engineDrive){
            flowCurve(c,now,warm,338,cy,440,cy,565,cy,left,cy);
            rect(c,new RectF(296,cy-19,336,cy+19),0xff000000,0x99e9bf83,14);
            rect(c,new RectF(307,cy-6,323,cy+6),0,warm,2);
            line(c,311,cy-10,319,cy-10,warm);line(c,315,cy-10,315,cy-6,warm);
            line(c,303,cy-4,307,cy-4,warm);line(c,323,cy-3,327,cy-3,warm);line(c,327,cy-3,327,cy+3,warm);
            txt(c,"ENGINE",316,cy+32,8,warm,Paint.Align.CENTER);
        }
        if(e.engineCharge)flowCurve(c,now,warm,right,cy,710,cy,726,cy,742,cy);
        if(e.engineDrive){
            wheelFlow(c,now,warm,e.batteryDrive?-5:0,false);
        }
        if(e.regenCharge){
            wheelFlow(c,now,TEAL,e.engineDrive?5:0,true);
            flowCurve(c,now,TEAL,right,cy,710,cy,726,cy,742,cy);
        }
        if(e.batteryDrive){
            flowCurve(c,now,TEAL,742,cy,726,cy,710,cy,right,cy);
            wheelFlow(c,now,TEAL,e.engineDrive?5:0,false);
        }
        int accent=e.regenCharge||e.batteryDrive?TEAL:e.engineCharge||e.engineDrive?warm:LINE;
        rect(c,new RectF(left-3,cy-BMS_HALF_HEIGHT-3,right+3,cy+BMS_HALF_HEIGHT+3),0x40000000,0,12);
        rect(c,new RectF(left,cy-BMS_HALF_HEIGHT,right,cy+BMS_HALF_HEIGHT),0xff000000,accent,9);
        p.setTextSize(14);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
        float baseline=cy-(p.ascent()+p.descent())/2;
        txt(c,"e-Hybrid",BMS_X,baseline,14,WHITE,Paint.Align.CENTER);
        return active;
    }
    private void wheelFlow(Canvas c,long now,int color,float offset,boolean reverse){
        for(float edge:new float[]{VehicleGeometry.MARKER_TOP,VehicleGeometry.MARKER_BOTTOM}){
            float x=REAR_AXLE+offset,sx=BMS_X+offset;
            float side=edge<ENERGY_CENTER_Y?-1:1,port=ENERGY_CENTER_Y+side*BMS_HALF_HEIGHT;
            if(reverse)flowCurve(c,now,color,x,edge,x-35,edge,sx,port+side*65,sx,port);
            else flowCurve(c,now,color,sx,port,sx,port+side*65,x-35,edge,x,edge);
        }
    }
    private void flowCurve(Canvas c,long now,int color,float sx,float sy,float ax,float ay,float bx,float by,float ex,float ey){
        Path path=new Path();path.moveTo(sx,sy);path.cubicTo(ax,ay,bx,by,ex,ey);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
        // Broad translucent ribbons keep the body details visible underneath.
        p.setStrokeWidth(12);p.setColor(0x18202c32);c.drawPath(path,p);
        p.setStrokeWidth(6);p.setColor((color&0xffffff)|0x30000000);c.drawPath(path,p);
        PathMeasure measure=new PathMeasure(path,false);float length=measure.getLength();
        // Constant travel speed on long and short routes; arrowheads follow the
        // tangent instead of pointing toward arbitrary tail-lamp locations.
        float phase=(now%60000)*.065f;
        int packets=Math.max(1,(int)(length/135));float gap=length/packets;
        float[] pos=new float[2],tan=new float[2];
        for(int i=0;i<packets;i++){float end=(phase%gap)+i*gap;Path streak=new Path();measure.getSegment(Math.max(0,end-25),Math.min(length,end),streak,true);
            p.setStrokeWidth(12);p.setColor((color&0xffffff)|0x12000000);c.drawPath(streak,p);
            p.setStrokeWidth(6.5f);p.setColor((color&0xffffff)|0x70000000);c.drawPath(streak,p);
            measure.getPosTan(end,pos,tan);arrow(c,pos,tan,(color&0xffffff)|0x88000000,6.5f);
        }
        measure.getPosTan(Math.max(0,length-6),pos,tan);arrow(c,pos,tan,(color&0xffffff)|0x70000000,5);
        p.setStrokeCap(Paint.Cap.BUTT);
    }
    private void arrow(Canvas c,float[] pos,float[] tan,int color,float size){
        c.save();c.translate(pos[0],pos[1]);c.rotate((float)Math.toDegrees(Math.atan2(tan[1],tan[0])));
        Path tip=new Path();tip.moveTo(size,0);tip.lineTo(-size,-size*.7f);tip.lineTo(-size*.4f,0);tip.lineTo(-size,size*.7f);tip.close();
        p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawPath(tip,p);c.restore();p.setStyle(Paint.Style.STROKE);
    }
    /** Hinged top-view projection. Binary open/closed input, not measured angle. */
    private float lidAmount(boolean rear){float t=doorProgress[rear?5:0];return t*t*(3-2*t);}
    private Matrix lidTransform(boolean rear){
        // A subtle ajar status cue: retain 86% of the closed panel projection.
        float a=lidAmount(rear),hinge=rear?730:HOOD_HINGE_X,compression=1-.14f*a;
        float shear=(rear?-.03f:.03f)*a;
        Matrix m=new Matrix();m.setValues(new float[]{compression,0,hinge*(1-compression),shear,1,-hinge*shear,0,0,1});return m;
    }
    private Path lidOutline(boolean rear){
        Path path=new Path();
        if(rear){path.moveTo(730,135);path.cubicTo(785,132,846,143,863,160);path.cubicTo(881,183,881,252,863,277);path.cubicTo(842,297,781,302,730,300);path.close();}
        else{
            // Trace the generated image's actual hood seam in source pixels:
            // broad tapered sides, rounded nose and curved windshield boundary.
            path.moveTo(523,194);
            path.cubicTo(499,177,286,235,130,306);
            path.cubicTo(78,333,80,371,80,438);
            path.cubicTo(80,516,83,546,130,575);
            path.cubicTo(250,628,493,684,523,669);
            path.cubicTo(430,570,430,300,523,194);path.close();
            Matrix sourceToCar=new Matrix();sourceToCar.setRectToRect(new RectF(0,0,1774,887),new RectF(210,40,930,400),Matrix.ScaleToFit.FILL);path.transform(sourceToCar);
        }
        return path;
    }
    private void lid(Canvas c,boolean rear){
        int code=rear?5:0;float a=lidAmount(rear);Path outline=lidOutline(rear);
        RectF bounds=new RectF();outline.computeBounds(bounds,true);hit(bounds,"ACCESS & COMFORT");
        if(host.door(code)==null){
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x8091a5ad);
            p.setPathEffect(new DashPathEffect(new float[]{4,5},0));c.drawPath(outline,p);p.setPathEffect(null);p.setStyle(Paint.Style.FILL);return;
        }
        if(a<.001f)return;
        c.save();c.clipPath(outline);
        p.setStyle(Paint.Style.FILL);p.setColor(Color.argb(Math.round(245*a),12,22,27));c.drawPath(outline,p);
        // Original vector compartment details, revealed as the panel lifts.
        int detail=Color.argb(Math.round(180*a),83,104,111);
        if(rear){for(int y=162;y<=276;y+=19)line(c,748,y,863,y,detail);}
        else{rect(c,new RectF(315,178,395,258),Color.argb(Math.round(235*a),33,48,55),detail,10);
            for(int y=187;y<252;y+=11)line(c,327,y,385,y,detail);
            rect(c,new RectF(301,190,311,244),detail,0,4);}
        c.restore();p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(Color.argb(Math.round(180*a),255,184,117));c.drawPath(outline,p);p.setStyle(Paint.Style.FILL);
        Matrix m=lidTransform(rear);m.mapRect(bounds);bounds.inset(-6,-6);hit(bounds,"ACCESS & COMFORT");
        if(!rear){c.save();c.concat(m);lidSurface(c,false);c.restore();}
    }
    private void lidSurface(Canvas c,boolean rear){
        float a=lidAmount(rear);if(a<.001f)return;Path outline=lidOutline(rear);
        // Reuse only our generated car artwork, clipped to the moving panel.
        c.save();c.clipPath(outline);p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(WHITE);
        c.drawBitmap(car,null,new RectF(210,40,930,400),p);
        p.setColor(Color.argb(Math.round(30*a),224,244,250));c.drawPath(outline,p);c.restore();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(Color.argb(Math.round(220*a),255,184,117));c.drawPath(outline,p);p.setStyle(Paint.Style.FILL);
    }
    /** Contour traced to the generated asset's actual rear hatch glass, not an icon. */
    private Path hatchGlass(){
        Path glass=new Path();glass.moveTo(742,144);
        glass.cubicTo(774,145,809,148,824,158);
        glass.cubicTo(839,171,838,200,838,219);
        glass.cubicTo(838,244,836,264,824,275);
        glass.cubicTo(807,281,776,284,742,286);
        glass.cubicTo(745,240,745,186,742,144);glass.close();return glass;
    }
    private void hatchBattery(Canvas c,long now,Integer charge,int direction){
        boolean boost=Model.boostActive(host.data(132));
        Path glass=hatchGlass();c.save();c.clipPath(glass);
        // Preserve the glass reflections and interior detail through a translucent tint.
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(boost?0x80c52642:0x2020343c);c.drawPath(glass,p);
        if(charge!=null){
            float top=286-142*displayedCharge/100f;
            p.setColor(WHITE);p.setShader(new LinearGradient(742,top,845,286,boost?new int[]{0x68ff3658,0xcce52d4b}:new int[]{0x3836d9af,0x8836d9af},null,Shader.TileMode.CLAMP));
            c.drawRect(739,top,847,287,p);p.setShader(null);
            if(displayedCharge>0&&displayedCharge<100)line(c,740,top,846,top,boost?0xddffd2db:0xaab2f7e3);
            if(direction!=0){float phase=(now%2600)/2600f;for(int i=-1;i<4;i++){
                float y=144+i*65+(direction>0?-phase:phase)*65;
                p.setColor(WHITE);p.setShader(new LinearGradient(0,y-14,0,y+14,new int[]{0x00ffffff,direction>0?0x35dcfff5:0x30ffdab0,0x00ffffff},null,Shader.TileMode.CLAMP));
                p.setStyle(Paint.Style.FILL);c.drawRect(739,y-14,847,y+14,p);
            }p.setShader(null);}
        }
        if(boost){rect(c,new RectF(750,201,831,230),0xc08e112c,0x99ff8399,6);txt(c,"BOOST",790.5f,221,18,WHITE,Paint.Align.CENTER);}
        c.restore();p.setShader(null);p.setColor(boost?0xeeff3658:charge==null?0x606e818a:0x9036d9af);p.setStrokeWidth(1);p.setStyle(Paint.Style.STROKE);c.drawPath(glass,p);p.setStyle(Paint.Style.FILL);
    }
    /** Individual lamp contours traced in the generated bitmap's 1774x887 coordinates.
     * Do not mirror around the schematic drivetrain: the artwork is asymmetric. */
    private Path indicatorLens(boolean rear,boolean lower){
        Path lens=new Path();
        if(!rear&&!lower){
            lens.moveTo(105,287);lens.cubicTo(116,246,150,207,187,190);
            lens.cubicTo(204,182,217,183,216,197);
            lens.cubicTo(210,230,170,269,133,284);lens.cubicTo(116,292,105,296,105,287);
        }else if(!rear){
            lens.moveTo(104,582);lens.cubicTo(125,589,158,613,181,637);
            lens.cubicTo(202,658,218,683,211,693);
            lens.cubicTo(194,704,151,676,129,650);lens.cubicTo(110,628,100,598,104,582);
        }else if(!lower){
            lens.moveTo(1558,185);lens.cubicTo(1614,199,1657,239,1680,286);
            lens.lineTo(1673,289);lens.cubicTo(1650,245,1611,207,1556,191);
        }else{
            lens.moveTo(1558,693);lens.cubicTo(1619,679,1661,638,1681,590);
            lens.lineTo(1674,587);lens.cubicTo(1653,631,1614,672,1556,687);
        }
        lens.close();return lens;
    }
    private boolean turnLamps(Canvas c,long now){
        Integer bits=host.data(Model.TURN_BITS);
        boolean left=Model.turnActive(bits,true,0),right=Model.turnActive(bits,false,0);
        if(!left&&!right)return false;
        float phase=now%800;
        float brightness=phase<65?phase/65f:phase<330?1:phase<440?(440-phase)/110f:0;
        if(brightness<=0)return true;
        c.save();c.translate(210,40);c.scale(720f/1774,360f/887);
        for(boolean lower:new boolean[]{false,true}){
            if(!(lower?left:right))continue; // Nose left: vehicle left is lower edge.
            for(boolean rear:new boolean[]{false,true}){
                Path lens=indicatorLens(rear,lower);RectF bounds=new RectF();lens.computeBounds(bounds,true);
                c.save();c.clipPath(lens);
                p.setStyle(Paint.Style.FILL);p.setColor(WHITE);
                p.setShader(new LinearGradient(bounds.left,bounds.top,bounds.right,bounds.bottom,
                    new int[]{Color.argb(Math.round((rear?210:155)*brightness),255,172,30),
                    Color.argb(Math.round((rear?235:105)*brightness),255,202,86)},null,Shader.TileMode.CLAMP));
                c.drawPath(lens,p);p.setShader(null);
                // Fine edge illumination stays inside the lens; no glow outside the body.
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(rear?2:3);
                p.setColor(Color.argb(Math.round(180*brightness),255,215,130));c.drawPath(lens,p);
                c.restore();
            }
        }
        p.setShader(null);p.setStyle(Paint.Style.FILL);c.restore();return true;
    }
    private void wheel(Canvas c,int code,float x,float edge,boolean lower){
        // Wheel contact marks also locate the energy-flow endpoints, independent of TPMS.
        rect(c,new RectF(x-21,edge-3,x+21,edge+3),0xff000000,0xff91a5ad,3);
        Integer raw=host.data(code),unit=host.data(148);
        // Never leave an empty pressure chip, leader or hit target behind.
        if(!Model.hasPressure(raw,unit))return;
        float y=lower?373:67;
        line(c,x,lower?y-13:y+13,x,edge,LINE);
        rect(c,new RectF(x-53,y-16,x+53,y+16),0xff000000,0xff333333,12);
        String pressure=Model.pressure(raw,unit);
        txt(c,pressure.replace(" psi",""),x+16,y+7,23,WHITE,Paint.Align.RIGHT);txt(c,"psi",x+23,y+5,11,MUTED,Paint.Align.LEFT);
        hit(new RectF(x-58,y-23,x+58,y+23),"TPMS");hit(new RectF(x-30,edge-17,x+30,edge+17),"TPMS");
    }
    /** Hinged vector doors: metallic outer skin and dark glazing, not status pills. */
    private void door(Canvas c,int code,float x,float y,float length,boolean lower){
        Integer state=host.door(code);float progress=doorProgress[code],side=lower?-1:1;
        hit(new RectF(x-10,y-30,x+length+10,y+30),"ACCESS & COMFORT");
        if(state==null){
            p.setColor(MUTED);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setPathEffect(new DashPathEffect(new float[]{4,5},0));
            c.drawLine(x,y,x+length,y,p);p.setPathEffect(null);p.setStyle(Paint.Style.FILL);return;
        }
        if(progress<.001f)return; // Closed: preserve the original closed-door rendering.
        c.save();c.translate(x,y);c.scale(1,side);
        Path aperture=new Path();aperture.moveTo(0,0);aperture.lineTo(length,0);aperture.lineTo(length-8,24);aperture.lineTo(8,24);aperture.close();
        p.setStyle(Paint.Style.FILL);p.setColor(Color.argb(Math.round(235*progress),13,22,27));c.drawPath(aperture,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(AMBER);c.drawPath(aperture,p);c.restore();
        float angle=(lower?1:-1)*42*progress;
        c.save();c.rotate(angle,x,y);c.translate(x,y);c.scale(1,side);
        Path skin=new Path();skin.moveTo(0,0);skin.lineTo(length-8,0);skin.quadTo(length+2,6,length-4,15);skin.lineTo(length-17,29);skin.lineTo(12,26);skin.quadTo(4,16,0,0);skin.close();
        p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,0,0,29,new int[]{0xffe9eeef,0xff8c979f,0xffd5dce0,0xff525f69},null,Shader.TileMode.CLAMP));c.drawPath(skin,p);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0xffe0e6e8);c.drawPath(skin,p);
        Path glass=new Path();glass.moveTo(18,8);glass.lineTo(length-16,8);glass.lineTo(length-24,22);glass.lineTo(14,20);glass.close();
        p.setStyle(Paint.Style.FILL);p.setColor(0xff172b35);c.drawPath(glass,p);
        line(c,18,9,length-18,9,0xff7a939e);rect(c,new RectF(length-36,1,length-18,4),0xffedf2f3,0,2);
        p.setColor(AMBER);c.drawCircle(3,3,2,p);c.restore();
        RectF bounds=new RectF(x,y-30,x+length,y+30);Matrix rotation=new Matrix();rotation.setRotate(angle,x,y);rotation.mapRect(bounds);bounds.inset(-8,-8);hit(bounds,"ACCESS & COMFORT");
    }
    /** Conditional read-only status: no button outline, plus sign or touch target. */
    private void openStatus(Canvas c,String name,float x,float y,float targetX,float targetY,Integer state){
        if(!Integer.valueOf(1).equals(state))return;
        float sy=y+Math.copySign(12,targetY-y),mid=(sy+targetY)/2;
        Path leader=new Path();leader.moveTo(x,sy);leader.cubicTo(x,mid,targetX,mid,targetX,targetY);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x80ffb875);c.drawPath(leader,p);
        p.setStyle(Paint.Style.FILL);p.setColor(AMBER);c.drawCircle(targetX,targetY,2.3f,p);
        txt(c,name,x,y+4,12,AMBER,Paint.Align.CENTER);
    }
    private void control(Canvas c,String name,float x,float y,float targetX,float targetY,String group,Integer state){
        // Hairline callouts are deliberately distinct from the wide energy ribbons.
        float dx=targetX-x,dy=targetY-y;
        boolean vertical=Math.abs(dy)>Math.abs(dx);
        float sx=vertical?x:x+Math.copySign(51,dx),sy=vertical?y+Math.copySign(16,dy):y;
        Path leader=new Path();leader.moveTo(sx,sy);
        if(vertical){float mid=(sy+targetY)/2;leader.cubicTo(sx,mid,targetX,mid,targetX,targetY);}
        else {float mid=(sx+targetX)/2;leader.cubicTo(mid,sy,mid,targetY,targetX,targetY);}
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x908fa6ad);c.drawPath(leader,p);
        p.setStyle(Paint.Style.FILL);p.setColor(0xffa8bdc4);c.drawCircle(targetX,targetY,2.3f,p);
        int color=Integer.valueOf(1).equals(state)?AMBER:LINE;RectF r=new RectF(x-51,y-16,x+51,y+16);rect(c,r,0xff000000,color,15);
        txt(c,name+"  +",x,y+4,12,WHITE,Paint.Align.CENTER);
        if(Integer.valueOf(1).equals(state)){p.setColor(AMBER);c.drawCircle(x-40,y,2.5f,p);}
        hit(new RectF(x-54,y-21,x+54,y+21),group);
    }
    @Override public boolean onTouchEvent(MotionEvent e){float x=(e.getX()-ox)/scale,y=(e.getY()-oy)/scale;String found=null;for(Map.Entry<RectF,String> h:hits.entrySet())if(h.getKey().contains(x,y))found=h.getValue();
        if(e.getAction()==MotionEvent.ACTION_DOWN){pressed=found;return true;}
        if(e.getAction()==MotionEvent.ACTION_UP){if(found!=null&&found.equals(pressed)){performClick();host.panel(found);}pressed=null;return true;}
        if(e.getAction()==MotionEvent.ACTION_CANCEL){pressed=null;return true;}return true;}
    @Override public boolean performClick(){super.performClick();return true;}
}
