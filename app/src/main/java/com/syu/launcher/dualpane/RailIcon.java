package com.syu.launcher.dualpane;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Compact PCM-style symbols with distinct, bright category colors on black. */
final class RailIcon extends Drawable {
    private static final int[] COLORS={
        0xff67d4ff, // Navigation: sky blue
        0xffff786c, // Music: coral
        0xffffc65a, // 360: amber
        0xffffffff, // Apps: white, distinct from MyPorsche green
        0xffa8b7ff, // Media Share: periwinkle
        0xff7fe295  // MyPorsche: hybrid green
    };
    private static final int[] RESOURCES={
        R.drawable.firmware_rail_navigation, R.drawable.firmware_rail_music,
        R.drawable.firmware_rail_camera, R.drawable.firmware_rail_apps,
        R.drawable.firmware_rail_settings, R.drawable.firmware_rail_vehicle
    };
    private final int size,kind;
    private final Bitmap bitmap;
    private final Rect source;
    private final RectF destination=new RectF();
    private final Path arrow=new Path();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    RailIcon(MainActivity a,int kind){
        this.kind=kind;size=a.dp(26);
        int tint=COLORS[kind];
        paint.setColorFilter(new PorterDuffColorFilter(tint,PorterDuff.Mode.SRC_IN));
        paint.setColor(tint);
        arrow.moveTo(16,2);arrow.lineTo(27,29);arrow.lineTo(16,24);
        arrow.lineTo(5,29);arrow.close();
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inScaled=false;
        bitmap=BitmapFactory.decodeResource(a.getResources(),RESOURCES[kind],options);
        if(bitmap==null)throw new IllegalStateException("Missing firmware rail icon "+kind);
        int left=bitmap.getWidth(),top=bitmap.getHeight(),right=-1,bottom=-1;
        for(int y=0;y<bitmap.getHeight();y++)for(int x=0;x<bitmap.getWidth();x++){
            if(Color.alpha(bitmap.getPixel(x,y))!=0){
                left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x);bottom=Math.max(bottom,y);
            }
        }
        if(right<left)throw new IllegalStateException("Empty firmware rail icon "+kind);
        source=new Rect(left,top,right+1,bottom+1);
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void draw(Canvas canvas){
        Rect bounds=getBounds();
        if(kind==4){
            // Code-native cast/display symbol; no settings gear remains in the rail.
            canvas.save();canvas.translate(bounds.left,bounds.top);
            canvas.scale(bounds.width()/32f,bounds.height()/32f);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.2f);
            paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            Path screen=new Path();screen.moveTo(3,12);screen.lineTo(3,6);
            screen.quadTo(3,4,5,4);screen.lineTo(27,4);screen.quadTo(29,4,29,6);
            screen.lineTo(29,23);screen.quadTo(29,25,27,25);screen.lineTo(17,25);
            canvas.drawPath(screen,paint);
            canvas.drawArc(-9,14,15,38,270,90,false,paint);
            canvas.drawArc(-4,19,10,33,270,90,false,paint);
            paint.setStyle(Paint.Style.FILL);canvas.drawCircle(3,26,1.7f,paint);
            Path play=new Path();play.moveTo(15,9);play.lineTo(22,14.5f);play.lineTo(15,20);play.close();
            canvas.drawPath(play,paint);canvas.restore();return;
        }
        if(kind==0){
            // A symmetric forward pointer like the reference, not the vendor's
            // diagonal paper-plane silhouette with an off-center tail.
            canvas.save();canvas.translate(bounds.left,bounds.top);
            canvas.scale(bounds.width()/32f,bounds.height()/32f);
            canvas.drawPath(arrow,paint);canvas.restore();return;
        }
        if(kind==3){
            // The reference uses six small cells, not four large app tiles.
            float cell=bounds.width()*.23f,gap=bounds.width()*.10f;
            float left=bounds.exactCenterX()-(3*cell+2*gap)/2;
            float top=bounds.exactCenterY()-(2*cell+gap)/2;
            for(int row=0;row<2;row++)for(int col=0;col<3;col++){
                float x=left+col*(cell+gap),y=top+row*(cell+gap);
                canvas.drawRoundRect(x,y,x+cell,y+cell,cell*.18f,cell*.18f,paint);
            }
            return;
        }
        // Uniform fit preserves the vendor's faceted silhouettes and gradients.
        float scale=Math.min(bounds.width()/(float)source.width(),bounds.height()/(float)source.height());
        float w=source.width()*scale,h=source.height()*scale;
        destination.set(bounds.exactCenterX()-w/2,bounds.exactCenterY()-h/2,
                bounds.exactCenterX()+w/2,bounds.exactCenterY()+h/2);
        canvas.drawBitmap(bitmap,source,destination,paint);
    }
    @Override public void setAlpha(int value){paint.setAlpha(value);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
