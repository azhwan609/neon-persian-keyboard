package com.doashabi.neonime;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.*;

/** Native touch IME. Persian mode displays the exact supplied reference image; English uses a fitted neon key layout. */
public class NeonKeyboardView extends View {
    static final int TEXT=0, DELETE=1, ENTER=2, SHIFT=3, SPACE=4, LANG=5, TAB=6, LEFT=7, RIGHT=8;
    interface KeyListener { void onKey(String value, int type); }
    private static class Key { String label,value; int type; float weight; Key(String l,String v,int t,float w){label=l;value=v;type=t;weight=w;} }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private final List<List<Key>> rows=new ArrayList<>();
    private final Bitmap reference; private KeyListener listener; private boolean persian=true,shifted=false; private float density;
    private int activeRow=-1,activeKey=-1;
    public NeonKeyboardView(Context c){super(c);density=getResources().getDisplayMetrics().density;reference=BitmapFactory.decodeResource(getResources(),R.drawable.reference_keyboard);setFocusable(true);setClickable(true);buildRows();}
    void setListener(KeyListener l){listener=l;} void setLanguage(boolean fa){persian=fa;buildRows();invalidate();} void setShifted(boolean on){shifted=on;buildRows();invalidate();}
    private Key k(String s,String v,int t,float w){return new Key(s,v,t,w);} private Key ch(String fa,String en){String v=persian?fa:(shifted?en.toUpperCase():en);return k(v,v,TEXT,1);}
    private void buildRows(){rows.clear();List<Key> a=new ArrayList<>();String ns=persian?"۱۲۳۴۵۶۷۸۹۰":"1234567890";for(int i=0;i<10;i++){String v=""+ns.charAt(i);a.add(k(v,v,TEXT,1));}rows.add(a);
        List<Key>b=new ArrayList<>();String[] fa={"ض","ص","ث","ق","ف","غ","ع","ه","خ","ح"},en={"q","w","e","r","t","y","u","i","o","p"};for(int i=0;i<10;i++)b.add(ch(fa[i],en[i]));b.add(k("⌫","",DELETE,1.35f));rows.add(b);
        List<Key>d=new ArrayList<>();if(persian){String[] q={"ش","س","ی","ب","ل","ا","ت","ن","م","ک","گ"};for(String s:q)d.add(k(s,s,TEXT,1));}else{String[] q={"a","s","d","f","g","h","j","k","l"};for(String s:q){String v=shifted?s.toUpperCase():s;d.add(k(v,v,TEXT,1));}}d.add(k("↵","",ENTER,1.35f));rows.add(d);
        List<Key>e=new ArrayList<>();e.add(k("⇧","",SHIFT,1.45f));if(persian){String[] q={"ظ","ط","ز","ر","ذ","د","پ"};for(String s:q)e.add(k(s,s,TEXT,1));}else{String[] q={"z","x","c","v","b","n","m"};for(String s:q){String v=shifted?s.toUpperCase():s;e.add(k(v,v,TEXT,1));}}e.add(k("⌫","",DELETE,1.45f));rows.add(e);
        List<Key>f=new ArrayList<>();f.add(k("Tab","\t",TAB,1.1f));f.add(k("🌐","",LANG,1.05f));f.add(k("123","",LANG,1.05f));f.add(k(persian?"فارسی":"English"," ",SPACE,4.9f));f.add(k("،.?",".",TEXT,1.05f));f.add(k("↵","",ENTER,1.15f));rows.add(f);}
    private float dp(float v){return v*density;}
    @Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w),wanted=(int)dp(getResources().getConfiguration().orientation==2?218:268),mode=MeasureSpec.getMode(h);int height=mode==MeasureSpec.EXACTLY?MeasureSpec.getSize(h):mode==MeasureSpec.AT_MOST?Math.min(wanted,MeasureSpec.getSize(h)):wanted;setMeasuredDimension(width,height);}
    @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();if(persian&&reference!=null){p.setFilterBitmap(true);c.drawBitmap(reference,null,new RectF(0,0,w,h),p);return;}
        p.setShader(new LinearGradient(0,0,0,h,0xff565c60,0xff262a2d,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);float out=dp(4);RectF bezel=new RectF(out,out,w-out,h-out);p.setColor(0xff15191c);c.drawRoundRect(bezel,dp(12),dp(12),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.4f));p.setColor(0xff7b8589);c.drawRoundRect(bezel,dp(12),dp(12),p);p.setStyle(Paint.Style.FILL);
        float px=dp(5),py=dp(5),gap=dp(3),rh=(h-py*2-gap*(rows.size()-1))/rows.size();for(int r=0;r<rows.size();r++){List<Key> row=rows.get(r);float sum=0;for(Key z:row)sum+=z.weight;float unit=(w-px*2-gap*(row.size()-1))/sum,x=px,y=py+r*(rh+gap);for(int j=0;j<row.size();j++){Key z=row.get(j);float kw=unit*z.weight;drawCap(c,new RectF(x,y,x+kw,y+rh),z,r==activeRow&&j==activeKey);x+=kw+gap;}}}
    private void drawCap(Canvas c,RectF r,Key key,boolean pressed){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2.5f));p.setColor(pressed?0xff8ef1ff:0xff04cfff);c.drawRoundRect(r,dp(5),dp(5),p);RectF in=new RectF(r.left+dp(3),r.top+dp(3),r.right-dp(3),r.bottom-dp(3));p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(in.left,in.top,in.left,in.bottom,0xff111619,0xff030506,Shader.TileMode.CLAMP));c.drawRoundRect(in,dp(3),dp(3),p);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(.8f));p.setColor(0xff1499b4);c.drawRoundRect(in,dp(3),dp(3),p);p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);p.setColor(Color.WHITE);p.setTextSize(Math.min(dp(23),r.height()*.46f));while(p.measureText(key.label)>r.width()-dp(8)&&p.getTextSize()>dp(10))p.setTextSize(p.getTextSize()-dp(1));c.drawText(key.label,r.centerX(),r.centerY()-(p.ascent()+p.descent())/2,p);}
    private int[] hitCustom(float x,float y){float w=getWidth(),h=getHeight(),px=dp(5),py=dp(5),gap=dp(3),rh=(h-py*2-gap*(rows.size()-1))/rows.size();int r=(int)((y-py)/(rh+gap));if(r<0||r>=rows.size())return new int[]{-1,-1};List<Key>row=rows.get(r);float sum=0;for(Key z:row)sum+=z.weight;float unit=(w-px*2-gap*(row.size()-1))/sum,pos=px;for(int j=0;j<row.size();j++){float kw=unit*row.get(j).weight;if(x>=pos&&x<=pos+kw)return new int[]{r,j};pos+=kw+gap;}return new int[]{-1,-1};}
    private Key photoHit(float x,float y){float nx=x/getWidth(),ny=y/getHeight();if(ny<.132f){if(nx>=.075f&&nx<.82f){int i=Math.min(9,(int)((nx-.075f)/.0745f));String n="1234567890";String v=""+n.charAt(i);return k(v,v,TEXT,1);}return null;}
        if(ny<.223f){if(nx>.91f)return k("⌫","",DELETE,1);String[] q={".","◆","۱","۲","۳","۴","۵","۶","۷","۸","۹","۰"};int i=Math.min(q.length-1,Math.max(0,(int)(nx*q.length)));return k(q[i],q[i],TEXT,1);}
        if(ny<.319f){if(nx<.09f)return k("Tab","\t",TAB,1);String[] q={"◈","۱","۲","۳","۴","۵","۶","۷","۸","۹","۰","÷"};int i=Math.min(q.length-1,Math.max(0,(int)(nx*q.length)));return k(q[i],q[i],TEXT,1);}
        if(ny<.416f){if(nx<.105f)return k("Caps","",SHIFT,1);if(nx>.88f)return k("Enter","",ENTER,1);String[] q={"ض","ض","ت","ق","ف","غ","ع","خ","ج","چ","و"};int i=Math.min(q.length-1,Math.max(0,(int)((nx-.105f)/.071f)));return k(q[i],q[i],TEXT,1);}
        if(ny<.511f){if(nx<.14f)return k("Shift","",SHIFT,1);if(nx>.85f)return k("⌫","",DELETE,1);String[] q={"ش","ی","س","ب","ا","ت","ن","م","ک","گ","گ"};int i=Math.min(q.length-1,Math.max(0,(int)((nx-.14f)/.064f)));return k(q[i],q[i],TEXT,1);}
        if(ny<.615f){if(nx<.16f)return k("Ctrl","\t",TAB,1);if(nx<.24f)return k("🌐","",LANG,1);if(nx<.30f)return k("Fn","",LANG,1);if(nx>.91f)return k("→","",RIGHT,1);if(nx>.76f&&nx<.84f)return k("←","",LEFT,1);if(nx>=.30f&&nx<.64f)return k(" "," ",SPACE,1);return null;}return null;}
    @Override public boolean onTouchEvent(MotionEvent e){float x=e.getX(),y=e.getY();if(e.getAction()==MotionEvent.ACTION_DOWN){if(!persian){int[]h=hitCustom(x,y);activeRow=h[0];activeKey=h[1];}invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP){Key z=null;if(persian)z=photoHit(x,y);else{int[]h=hitCustom(x,y);if(h[0]>=0&&h[1]>=0&&h[0]<rows.size()&&h[1]<rows.get(h[0]).size())z=rows.get(h[0]).get(h[1]);}if(listener!=null&&z!=null)listener.onKey(z.value,z.type);activeRow=activeKey=-1;invalidate();performClick();return true;}if(e.getAction()==MotionEvent.ACTION_CANCEL){activeRow=activeKey=-1;invalidate();return true;}return true;}
    @Override public boolean performClick(){super.performClick();return true;}
}
