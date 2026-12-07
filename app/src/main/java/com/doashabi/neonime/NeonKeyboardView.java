package com.doashabi.neonime;

import android.content.Context;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/** Native IME view using the user's new keyboard image as its visual base. */
public class NeonKeyboardView extends View {
    static final int VOICE_IDLE=0, VOICE_CONNECTING=1, VOICE_LISTENING=2, VOICE_RETRYING=3, VOICE_ERROR=4;
    static final int TEXT=0, DELETE=1, ENTER=2, SHIFT=3, SPACE=4, LANG=5,
            COPY=6, PASTE=7, CUT=8, EMOJI=9, NUMBERS=10, DRAWER=11, SELECT_ALL=12, VOICE=13;
    interface KeyListener { void onKey(String value, int type); }
    private final Bitmap reference;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private KeyListener listener;
    private boolean persian = true;
    private boolean shifted = false;
    private boolean numeric = false;
    private boolean drawerOpen = false;
    private int voiceState = VOICE_IDLE;
    private float pulsePhase = 0f;
    private ValueAnimator pulseAnimator;
    private float density;

    private static final float[] TOP_X = {.047f,.148f,.249f,.350f,.451f,.552f,.652f,.753f,.853f,.952f};
    private static final float[] HOME_X = {.095f,.198f,.300f,.402f,.504f,.603f,.704f,.806f,.908f};
    private static final float[] BOTTOM_X = {.195f,.300f,.404f,.505f,.605f,.705f,.808f};
    private static final String[] FA_TOP = {"ض","ص","ث","ق","ف","غ","ع","ه","خ","ح"};
    private static final String[] FA_HOME = {"ش","س","ی","ب","ل","ا","ت","ن","م"};
    private static final String[] FA_BOTTOM = {"ظ","ط","ز","ر","ذ","د","پ"};
    private static final String[] EN_TOP = {"q","w","e","r","t","y","u","i","o","p"};
    private static final String[] EN_HOME = {"a","s","d","f","g","h","j","k","l"};
    private static final String[] EN_BOTTOM = {"z","x","c","v","b","n","m"};
    private static final String[] NUM_TOP = {"1","2","3","4","5","6","7","8","9","0"};
    private static final String[] NUM_HOME = {"@","#","$","%","&","-","+","(",")"};
    private static final String[] NUM_BOTTOM = {".",",","?","!","'",":",";"};

    public NeonKeyboardView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        reference = BitmapFactory.decodeResource(getResources(), R.drawable.reference_keyboard);
        setFocusable(true);
        setClickable(true);
    }
    void setListener(KeyListener value) { listener = value; }
    void setLanguage(boolean fa) { persian = fa; numeric = false; invalidate(); }
    void setShifted(boolean value) { shifted = value; invalidate(); }
    void toggleNumeric() { numeric = !numeric; invalidate(); }
    void setVoiceState(int state) {
        if (voiceState == state) return;
        voiceState = state;
        if (pulseAnimator != null) { pulseAnimator.cancel(); pulseAnimator = null; }
        if (state == VOICE_LISTENING || state == VOICE_CONNECTING || state == VOICE_RETRYING) {
            pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
            pulseAnimator.setDuration(state == VOICE_LISTENING ? 1500 : 2200);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            pulseAnimator.addUpdateListener(a -> { pulsePhase=(float)a.getAnimatedValue(); invalidate(); });
            pulseAnimator.start();
        }
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int preferred = (int)(density * (getResources().getConfiguration().orientation == 2 ? 218 : 268));
        int mode = MeasureSpec.getMode(heightSpec);
        int height = mode == MeasureSpec.EXACTLY ? MeasureSpec.getSize(heightSpec)
                : mode == MeasureSpec.AT_MOST ? Math.min(preferred, MeasureSpec.getSize(heightSpec)) : preferred;
        setMeasuredDimension(width, height);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (reference != null) canvas.drawBitmap(reference, null, new RectF(0, 0, getWidth(), getHeight()), paint);
        if (persian || shifted || numeric) drawMappedLabels(canvas);
        drawDrawer(canvas);
        drawTopDrawerButton(canvas);
        drawVoiceControl(canvas);
    }

    private void drawVoiceControl(Canvas canvas) {
        float w=getWidth(),h=getHeight(),cx=w*.916f,cy=h*.925f;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        // Mask the reference's static microphone glyph so the new voice-typing state is unmistakable.
        p.setColor(Color.rgb(27,27,27)); canvas.drawCircle(cx,cy,w*.048f,p);
        if (voiceState == VOICE_LISTENING || voiceState == VOICE_CONNECTING || voiceState == VOICE_RETRYING) {
            float radius=w*(.060f + .055f*pulsePhase);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(density*1.8f);
            int pulseColor = voiceState == VOICE_LISTENING ? Color.rgb(255,55,70)
                    : voiceState == VOICE_CONNECTING ? Color.rgb(255,190,40) : Color.rgb(255,125,35);
            p.setColor(Color.argb((int)(190*(1f-pulsePhase)),Color.red(pulseColor),Color.green(pulseColor),Color.blue(pulseColor)));
            canvas.drawCircle(cx,cy,radius,p);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(density*1.8f,w*.004f));
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        int iconColor = voiceState == VOICE_LISTENING ? Color.rgb(255,65,75)
                : voiceState == VOICE_CONNECTING ? Color.rgb(255,205,65)
                : voiceState == VOICE_RETRYING ? Color.rgb(255,145,55)
                : voiceState == VOICE_ERROR ? Color.rgb(255,75,75) : Color.WHITE;
        p.setColor(iconColor);
        RectF capsule=new RectF(cx-w*.013f,cy-h*.035f,cx+w*.013f,cy+h*.010f);
        canvas.drawRoundRect(capsule,w*.013f,w*.013f,p);
        Path base=new Path(); base.moveTo(cx-w*.024f,cy-h*.002f);
        base.cubicTo(cx-w*.024f,cy+h*.030f,cx+w*.024f,cy+h*.030f,cx+w*.024f,cy-h*.002f);
        base.moveTo(cx,cy+h*.025f); base.lineTo(cx,cy+h*.039f);
        base.moveTo(cx-w*.018f,cy+h*.039f); base.lineTo(cx+w*.018f,cy+h*.039f);
        canvas.drawPath(base,p);
        // Small sound-wave ticks make it a voice-input control rather than a decorative microphone.
        canvas.drawLine(cx-w*.033f,cy-h*.010f,cx-w*.033f,cy+h*.002f,p);
        canvas.drawLine(cx+w*.033f,cy-h*.010f,cx+w*.033f,cy+h*.002f,p);
    }

    private void drawDrawer(Canvas canvas) {
        if (!drawerOpen) return;
        float w=getWidth(), h=getHeight();
        Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG); fill.setColor(Color.rgb(45,45,45));
        Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG); edge.setColor(Color.WHITE); edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(density*1.3f);
        Paint label=new Paint(Paint.ANTI_ALIAS_FLAG); label.setColor(Color.WHITE); label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        RectF panel=new RectF(w*.245f,h*.855f,w*.755f,h*.995f);
        canvas.drawRoundRect(panel,density*8,density*8,fill); canvas.drawRoundRect(panel,density*8,density*8,edge);
        label.setTextSize(h*.040f);
        float rowY=h*.925f-(label.ascent()+label.descent())/2;
        canvas.drawText("Copy",w*.325f,rowY,label);
        canvas.drawText("Paste",w*.445f,rowY,label);
        canvas.drawText("All",w*.565f,rowY,label);
        label.setTextSize(h*.060f); canvas.drawText("×",w*.705f,h*.925f-(label.ascent()+label.descent())/2,label);
    }

    /** Drawer toggle moved into the empty far-left slot of the reference toolbar. */
    private void drawTopDrawerButton(Canvas canvas) {
        float w=getWidth(), h=getHeight(), cx=w*.055f, cy=h*.075f;
        Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG); fill.setColor(Color.rgb(45,45,45));
        Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG); edge.setColor(Color.WHITE);
        edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(density*1.3f);
        RectF button=new RectF(w*.012f,h*.022f,w*.098f,h*.128f);
        canvas.drawRoundRect(button,density*7,density*7,fill);
        canvas.drawRoundRect(button,density*7,density*7,edge);
        Paint label=new Paint(Paint.ANTI_ALIAS_FLAG); label.setColor(Color.WHITE);
        label.setTextAlign(Paint.Align.CENTER); label.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        label.setTextSize(h*.060f);
        canvas.drawText("⌄",cx,cy-(label.ascent()+label.descent())/2,label);
    }

    /** Paint over the old Latin legends only, retaining the reference image's keycaps, spacing and icons. */
    private void drawMappedLabels(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
        mask.setColor(Color.rgb(98, 98, 98));
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        text.setTextSize(h * .063f);
        drawRow(canvas, mask, text, TOP_X, numeric ? NUM_TOP : (persian ? FA_TOP : EN_TOP), .216f, w, h);
        drawRow(canvas, mask, text, HOME_X, numeric ? NUM_HOME : (persian ? FA_HOME : EN_HOME), .396f, w, h);
        drawRow(canvas, mask, text, BOTTOM_X, numeric ? NUM_BOTTOM : (persian ? FA_BOTTOM : EN_BOTTOM), .578f, w, h);
    }
    private void drawRow(Canvas canvas, Paint mask, Paint text, float[] centers, String[] labels,
                         float cy, float w, float h) {
        float patchW = w * .056f, patchH = h * .083f;
        for (int i = 0; i < centers.length; i++) {
            String label = labels[i];
            if (!persian && shifted && !numeric) label = label.toUpperCase();
            float cx = centers[i] * w, y = cy * h;
            RectF patch = new RectF(cx - patchW/2, y - patchH/2, cx + patchW/2, y + patchH/2);
            canvas.drawRoundRect(patch, density * 2, density * 2, mask);
            canvas.drawText(label, cx, y - (text.ascent() + text.descent())/2, text);
        }
    }

    private int nearest(float x, float[] centers) {
        float n = x / Math.max(1f, getWidth());
        int best = 0;
        float dist = Math.abs(n - centers[0]);
        for (int i=1; i<centers.length; i++) {
            float d = Math.abs(n - centers[i]);
            if (d < dist) { dist=d; best=i; }
        }
        return best;
    }
    private String letter(String en, String fa) {
        String value = persian ? fa : (shifted ? en.toUpperCase() : en);
        return value;
    }
    private String currentLetter(int i, String[] en, String[] fa, String[] nums) {
        if (numeric) return nums[i];
        return letter(en[i], fa[i]);
    }
    private Key key(String value, int type) { return new Key(value, type); }
    private static final class Key { final String value; final int type; Key(String v,int t){value=v;type=t;} }

    private Key hit(float x, float y) {
        float nx = x / Math.max(1f, getWidth()), ny = y / Math.max(1f, getHeight());
        if (ny >= .145f && ny <= .300f) { int i=nearest(x,TOP_X); return key(currentLetter(i,EN_TOP,FA_TOP,NUM_TOP),TEXT); }
        if (ny >= .315f && ny <= .480f) { int i=nearest(x,HOME_X); return key(currentLetter(i,EN_HOME,FA_HOME,NUM_HOME),TEXT); }
        if (ny >= .485f && ny <= .665f) {
            if (nx < .13f) return key("",SHIFT);
            if (nx > .865f) return key("",DELETE);
            int i=nearest(x,BOTTOM_X); return key(currentLetter(i,EN_BOTTOM,FA_BOTTOM,NUM_BOTTOM),TEXT);
        }
        if (ny >= .675f && ny <= .845f) {
            if (nx < .12f) return key("",NUMBERS);
            if (nx < .25f) return key("🙂",EMOJI);
            if (nx >= .25f && nx <= .75f) return key(" ",SPACE);
            return key("",ENTER);
        }
        if (ny >= .86f && ny <= .99f) {
            if (nx < .20f) return key("",LANG);
            if (nx > .82f) return key("",VOICE);
            if (drawerOpen) {
                if (nx >= .66f && nx <= .755f) return key("",DRAWER);
                if (nx >= .52f && nx < .66f) return key("",SELECT_ALL);
                if (nx >= .39f && nx < .52f) return key("",PASTE);
                if (nx >= .255f && nx < .39f) return key("",COPY);
                return key("",DRAWER);
            }
        }
        if (ny < .135f) {
            if (nx < .105f) return key("",DRAWER);
            if (nx >= .80f) return key("",DELETE);
            if (nx >= .55f && nx < .72f) return key("",PASTE);
            if (nx >= .35f && nx < .48f) return key("",CUT);
            if (nx >= .12f && nx < .22f) return key("",COPY);
        }
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            Key pressed = hit(event.getX(), event.getY());
            if (pressed != null && pressed.type == DRAWER) {
                drawerOpen = !drawerOpen;
                invalidate();
            } else if (pressed != null && listener != null) listener.onKey(pressed.value, pressed.type);
            performClick();
            return true;
        }
        return event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE
                || event.getAction() == MotionEvent.ACTION_CANCEL;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    @Override protected void onDetachedFromWindow() {
        if (pulseAnimator != null) { pulseAnimator.cancel(); pulseAnimator = null; }
        super.onDetachedFromWindow();
    }
}
