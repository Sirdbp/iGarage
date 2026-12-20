package com.garageos.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import org.json.JSONObject;
import java.io.InputStream;
import java.util.Scanner;

/** Preset independiente. Nunca escribe ni sustituye la casilla de Tema propio. */
final class Ix3 {
    static final String ID = "ix3";
    static int accent = 0xff479dff;
    static Custom.Box[] wide, portrait;
    static Custom.Sh shadow;
    private static final Custom.Mode night = Custom.panorama(false), day = Custom.panorama(true);
    private Ix3() {}
    static String labelKey() { return Prem.ix3() ? "ix3_dock_labels" : "dock_labels"; }
    static Custom.Mode mode(boolean light) { return light ? day : night; }

    static void init(Context context) {
        if (wide != null) return;
        try (InputStream in = context.getAssets().open("themes/ix3.json")) {
            String json = new Scanner(in, "UTF-8").useDelimiter("\\A").next();
            String error = ThemeCheck.check(json);
            if (error != null) throw new IllegalArgumentException(error);
            JSONObject o = new JSONObject(json);
            Custom.mode(o.getJSONObject("dark"), night);
            Custom.mode(o.getJSONObject("light"), day);
            accent = Custom.color(o.getString("accent"), accent);
            shadow = Custom.sh(o.optJSONObject("shadow"));
            portrait = Custom.boxes(o.getJSONArray("boxesPortrait"), 8, 12);
            wide = Custom.boxes(o.getJSONArray("boxes"), 12, 8);
        } catch (Exception e) { Guard.log("iX3: " + e); }
    }

    private static void box(Canvas c, Paint p, int color, float x, float y, float w, float h, float radius) {
        p.setColor(color);
        c.drawRoundRect(new RectF(x,y,x+w,y+h),radius,radius,p);
    }
    private static void arrow(Canvas c, Paint p, int color, float x, float y, float size) {
        Path a = new Path();
        a.moveTo(x,y-size); a.lineTo(x+size*.8f,y+size); a.lineTo(x,y+size*.6f);
        a.lineTo(x-size*.8f,y+size); a.close();
        p.setColor(color); c.drawPath(a,p);
    }
    static void preview(Canvas c, int w, int h, boolean vertical, boolean light, boolean selected) {
        if (w<=0 || h<=0) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int ink = light ? 0xff102443 : 0xffedf5ff;
        Custom.Mode palette = mode(light);
        c.save();
        c.scale(w/400f,h/(vertical?568f:234f));
        float bottom = vertical ? 568 : 234, mapEnd = vertical ? 263 : 213;
        box(c,p,palette.base,0,0,400,bottom,12);
        box(c,p,light?0xffd3deed:0xff10162a,0,18,400,mapEnd-18,0);
        c.save();
        c.clipRect(0,18,400,mapEnd);
        c.rotate(-14,200,115);
        p.setColor(light?0xffa4b9d1:0xff505e7e);
        for(int i=-3;i<22;i++) {
            p.setStrokeWidth(i%5==0?3:1);
            c.drawLine(i*23,-80,i*23,340,p);
            c.drawLine(-80,i*23,480,i*23,p);
        }
        Path road=new Path();
        road.moveTo(130,310); road.cubicTo(180,130,340,180,350,-50);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setColor(light?0xffffffff:0xff8e9dc2);
        c.drawPath(road,p); c.restore();
        p.setStyle(Paint.Style.FILL);
        float cx=vertical?200:281;
        p.setColor(0x55479dff); c.drawCircle(cx,105,17,p);
        arrow(c,p,ink,cx,105,10); arrow(c,p,accent,cx,105,7);
        box(c,p,palette.pill,vertical?14:166,25,90,19,7);
        box(c,p,ink,vertical?23:175,32,45,3,1);
        for(int i=0;i<3;i++){p.setColor(ink);c.drawCircle(383-12*i,9,2.5f,p);}
        for(int k=0;k<2;k++){
            c.save();
            c.translate(vertical?16:6+k*5,vertical?274+122*k:32+94*k);
            if(vertical)c.scale(2.45f,1.53f);
            c.save(); c.skew(vertical?0:.075f,0);
            box(c,p,palette.glass,0,0,150,72,5);
            box(c,p,accent,1,3,2,66,1);
            c.restore();
            if(k==0){
                box(c,p,ink,13,12,71,6,2);
                box(c,p,light?0xff6281a9:0xffa6c3ea,13,25,52,3,1);
                box(c,p,palette.tile,108,8,30,30,5);
                p.setColor(accent); c.drawCircle(123,23,7,p);
                c.save(); c.rotate(90,43,53); arrow(c,p,ink,43,53,6); c.restore();
                for(int i=0;i<4;i++) if(i!=1) box(c,p,ink,17+24*i+(i>0?2:0),50,5,6,1);
            }else{
                for(int i=0;i<4;i++){
                    int x=13+(i%2)*66,y=9+(i/2)*29;
                    box(c,p,palette.tile,x,y,61,24,3);
                    p.setColor(ink); c.drawCircle(x+10,y+12,4,p);
                    box(c,p,ink,x+19,y+10,28,3,1);
                }
            }
            c.restore();
        }
        for(int i=0;i<7;i++)box(c,p,ink,24+i*57,bottom-14,8,8,2);
        if(selected){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);box(c,p,accent,2,2,396,bottom-4,11);}
        c.restore();
    }
}
