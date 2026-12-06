package com.syu.launcher.dualpane;

import android.graphics.*;
import android.graphics.drawable.*;

/** PCM-style charcoal frame with inset, uncropped app branding. */
final class SquareAppIcon extends Drawable {
    private final Drawable source;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha=255;
    SquareAppIcon(Drawable icon){source=icon.mutate();}
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();if(b.isEmpty())return;
        float side=Math.min(b.width(),b.height()),radius=side*.16f;
        RectF tile=new RectF(b);tile.inset(side*.012f,side*.012f);
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(alpha);
        paint.setShader(new LinearGradient(0,tile.top,0,tile.bottom,0xff363d43,0xff20252a,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(tile,radius,radius,paint);paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(side*.009f);paint.setColor(0xff8d969d);paint.setAlpha(alpha);
        canvas.drawRoundRect(tile,radius,radius,paint);
        RectF inset=new RectF(tile);inset.inset(side*.025f,side*.025f);
        paint.setStrokeWidth(side*.008f);paint.setColor(0xff171b1f);paint.setAlpha(alpha);canvas.drawRoundRect(inset,radius*.85f,radius*.85f,paint);
        // The frame remains visible around every icon, including adaptive icons
        // with bright backgrounds. Branding occupies about 58% of the tile.
        int padding=Math.round(side*.21f);
        Rect logo=new Rect(b.left+padding,b.top+padding,b.right-padding,b.bottom-padding);
        Path mask=new Path();mask.addRoundRect(new RectF(logo),side*.075f,side*.075f,Path.Direction.CW);
        int save=canvas.save();canvas.clipPath(mask);
        if(source instanceof AdaptiveIconDrawable){
            AdaptiveIconDrawable adaptive=(AdaptiveIconDrawable)source;
            // Adaptive layers include an extra 25% on every side, normally
            // clipped by the launcher's mask. Keep their intended visual scale.
            int x=Math.round(logo.width()*.25f),y=Math.round(logo.height()*.25f);
            drawLayer(canvas,adaptive.getBackground(),logo.left-x,logo.top-y,logo.right+x,logo.bottom+y);
            drawLayer(canvas,adaptive.getForeground(),logo.left-x,logo.top-y,logo.right+x,logo.bottom+y);
        }else{
            // Legacy artwork may contain its own circle; preserve its branding
            // inside the same square tile rather than cutting away logo content.
            drawLayer(canvas,source,logo.left,logo.top,logo.right,logo.bottom);
        }
        canvas.restoreToCount(save);
    }
    private void drawLayer(Canvas canvas,Drawable layer,int l,int t,int r,int b){
        if(layer==null)return;Rect old=new Rect(layer.getBounds());layer.setBounds(l,t,r,b);layer.setAlpha(alpha);layer.draw(canvas);layer.setBounds(old);
    }
    @Override public void setAlpha(int value){alpha=value;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){source.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
