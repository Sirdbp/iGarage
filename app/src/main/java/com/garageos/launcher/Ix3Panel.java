package com.garageos.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.Date;

/** Actions on this screen only. No trip detection, vehicle commands or external services. */
final class Ix3Panel {
    private Ix3Panel() {}
    static String tr(String es,String en) { return "es".equals(I18n.lang) ? es : en; }
    private static final String[] FIELDS = {"empty","clock","date","city","weather","track","dest","altitude","compass","humidity","air"};
    private static String[] names() {
        return new String[]{tr("Vacío","Empty"),tr("Hora","Time"),tr("Fecha","Date"),
            tr("Ciudad","City"),tr("Tiempo exterior","Weather"),tr("Reproducción","Now playing"),
            tr("Destino: tiempo y distancia","Destination: time and distance"),tr("Altitud","Altitude"),tr("Brújula","Compass"),
            tr("Humedad","Humidity"),tr("Calidad del aire","Air quality")};
    }
    private static String field(Main a,int slot) {
        return a.prefs.getString("ix3_field_"+slot,slot==0?"clock":"city");
    }
    static int index(String[] list,String key) {
        for(int i=0;i<list.length;i++) if(list[i].equals(key)) return i;
        return 0;
    }
    private static String value(Main a,String field) {
        if("clock".equals(field)) return android.text.format.DateFormat.getTimeFormat(a).format(new Date());
        if("date".equals(field)) return android.text.format.DateFormat.getDateFormat(a).format(new Date());
        if("city".equals(field)) return a.prefs.getString("city_name","—");
        if("track".equals(field)) return TextUtils.isEmpty(a.curTitle)?tr("Sin música","No music"):a.curTitle;
        if("dest".equals(field))
            return Nav.active==null?tr("Sin ruta","No route"):Nav.fmtEta(a,Nav.remDurS,Nav.remDistM,a.tarjetas.useMph());
        if("altitude".equals(field)){
            android.location.Location l=a.lastGps;
            double m=l!=null&&l.hasAltitude()?l.getAltitude():a.weatherNow!=null?a.weatherNow.elevation:Double.NaN;   // sin GPS: altura del terreno
            if(Double.isNaN(m)) return "—";
            return a.tarjetas.useMph()?I18n.integer(Math.round(m*3.28084))+" ft":I18n.integer(Math.round(m))+" m";
        }
        if("compass".equals(field)){
            float h=a.heading;
            return Float.isNaN(h)?"—":Weather.windFrom(Math.round(h))+" "+Math.round(h)+"°";
        }
        if("humidity".equals(field)){
            Weather.Now n=a.weatherNow;
            return n==null||n.humidity<0?"—":tr("Humedad ","Humidity ")+n.humidity+"%";
        }
        if("air".equals(field)){
            Weather.Now n=a.weatherNow;
            return n==null||n.aqi<0?"—":tr("Aire ","Air ")+n.aqi+" · "+I18n.t(Weather.aqiLevel(n.aqi));
        }
        if("weather".equals(field)){
            Weather.Now n=a.weatherNow;
            return n==null||!a.prefs.getBoolean("weather_on",true)?"—":Math.round(n.temp)+"°"+n.unit;
        }
        return "";
    }
    private static StateListDrawable states(Main a,int bg) {
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed},a.round(0xff1559ae,8));
        d.addState(new int[]{android.R.attr.state_focused},a.round(0xff1559ae,8));
        d.addState(new int[]{},a.round(bg,8));
        return d;
    }
    static void top(final Main a,float width) {
        if(a.vertical || width<960) return;
        for(int slot=0;slot<2;slot++){
            final String key=field(a,slot);
            if("empty".equals(key)) continue;
            final String label=names()[index(FIELDS,key)];
            TextView v=new TextView(a) {
                final Runnable tick=new Runnable(){ public void run(){
                    String s=value(a,key);
                    if(!TextUtils.equals(getText(),s)){
                        setText(s);setContentDescription(label+" · "+s+" · "+tr("Abrir panel de viaje","Open trip panel"));
                    }
                    postDelayed(this,3000);
                }};
                protected void onAttachedToWindow(){super.onAttachedToWindow();post(tick);}
                protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
            };
            v.setSingleLine(true); v.setEllipsize(TextUtils.TruncateAt.END);
            v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,15*a.s*Main.FONT);
            v.setGravity(Gravity.CENTER); v.setTextColor(Main.TEXT);
            v.setBackground(states(a,0x182e91ff));v.setFocusable(true);
            v.setOnClickListener(x->open(a));
            final int which=slot;
            v.setOnLongClickListener(x->{select(a,which);return true;});
            a.place(a.board,v,width/2+(slot==0?-165:42),0,123,46);
        }
    }
    private static void refresh(Main a) {
        boolean settings=a.settingsCat==Main.C_STYLE;
        a.rebuild();
        if(settings)a.showSettings(Main.C_STYLE);
    }
    static void select(Main a,int slot) {
        new AlertDialog.Builder(a,Main.dlg()).setTitle(slot==0?tr("Panel izquierdo","Left panel"):tr("Panel derecho","Right panel"))
            .setSingleChoiceItems(names(),index(FIELDS,field(a,slot)),(d,i)->{
                String old=field(a,slot);
                SharedPreferences.Editor e=a.prefs.edit().putString("ix3_field_"+slot,FIELDS[i]);
                if(i!=0 && FIELDS[i].equals(field(a,1-slot)))e.putString("ix3_field_"+(1-slot),old);
                e.apply();d.dismiss();refresh(a);
            }).setNegativeButton(android.R.string.cancel,null).show();
    }
    static void open(Main a) {
        String[] labels=names();
        String[] items={tr("Iniciar viaje","Start trip"),tr("Llegada","Arrival"),
            tr("Configurar inicio","Edit departure"),tr("Configurar llegada","Edit arrival"),
            tr("Izquierda · ","Left · ")+labels[index(FIELDS,field(a,0))],
            tr("Derecha · ","Right · ")+labels[index(FIELDS,field(a,1))],
            tr("Vaciar ambos espacios","Clear both fields")};
        new AlertDialog.Builder(a,Main.dlg()).setTitle(tr("Panel de viaje","Trip panel"))
            .setItems(items,(d,i)->{
                if(i<2)run(a,i);
                else if(i<4)configure(a,i-2);
                else if(i<6)select(a,i-4);
                else {a.prefs.edit().putString("ix3_field_0","empty").putString("ix3_field_1","empty").apply();refresh(a);}
            }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private static String[] actions(int i){
        return new String[]{tr("Centrar el mapa","Center map"),
            i==0?tr("Zoom automático","Auto zoom"):tr("Vista de barrio · zoom 16","Neighbourhood · zoom 16"),
            i==0?tr("Mostrar tarjeta Buscar","Show Search card"):tr("Mostrar accesos","Show shortcuts"),
            tr("Abrir búsqueda de destino","Open destination search")};
    }
    private static int mask(Main a,int i){return a.prefs.getInt("ix3_manual_"+i,7);}
    private static void configure(Main a,int i){
        boolean[] checked=new boolean[4];
        for(int k=0;k<4;k++)checked[k]=(mask(a,i)&(1<<k))!=0;
        new AlertDialog.Builder(a,Main.dlg()).setTitle(i==0?tr("Inicio manual","Manual departure"):tr("Llegada manual","Manual arrival"))
            .setMultiChoiceItems(actions(i),checked,(d,k,b)->checked[k]=b)
            .setPositiveButton(tr("Guardar","Save"),(d,k)->{
                int bits=0;for(int n=0;n<4;n++)if(checked[n])bits|=1<<n;
                a.prefs.edit().putInt("ix3_manual_"+i,bits).apply();
                a.toast(tr("Rutina guardada. Se ejecuta a petición.","Saved. Runs on request."));
            }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private static void run(Main a,int i){
        int bits=mask(a,i);
        if(bits==0){configure(a,i);return;}
        if(a.settingsCat>=0)a.closeSettings();
        boolean partial=false;
        if((bits&3)!=0){
            if(a.liveMap==null || !a.liveMap.hasFix())partial=true;
            else {
                if((bits&1)!=0)a.liveMap.follow();
                if((bits&2)!=0){if(i==0)a.liveMap.autoZoom();else a.liveMap.setZoom(16);}
            }
        }
        if((bits&4)!=0&&!a.cardsUi.showFn(i==0?"search":"quick"))partial=true;
        if((bits&8)!=0)a.carbonoUi.openNavSearch();
        if(partial)a.toast(tr("Comprueba la posición y las tarjetas disponibles.","Check location and available cards."));
    }
    static void search(Main a,FrameLayout host,float cy,float w,float h){
        FrameLayout panel=new FrameLayout(a);
        panel.setBackground(new Faro.Card(Main.LIGHT,8*a.s,8*a.s,a.s));
        a.place(host,panel,0,cy,w+16,h+16);
        String[] labels={tr("Buscar destino","Find destination"),tr("Panel de viaje","Trip panel"),
            tr("Centrar mapa","Center map"),tr("Zoom automático","Auto zoom")};
        for(int i=0;i<4;i++){
            TextView b=a.tv(labels[i],14,Main.TEXT,true);
            b.setGravity(Gravity.CENTER);b.setFocusable(true);
            b.setBackground(states(a,Faro.tile(Main.LIGHT)));
            final int k=i;
            b.setOnClickListener(v->{
                if(k==0)a.carbonoUi.openNavSearch();
                else if(k==1)open(a);
                else if(a.liveMap==null||!a.liveMap.hasFix())a.toast(tr("Sin posición GPS","No GPS position"));
                else if(k==2)a.liveMap.follow();
                else a.liveMap.autoZoom();
            });
            float cw=(w-64)/2,ch=(h-40)/2;
            a.place(panel,b,34+(i%2)*(cw+10),23+(i/2)*(ch+10),cw,ch);
        }
    }
}
