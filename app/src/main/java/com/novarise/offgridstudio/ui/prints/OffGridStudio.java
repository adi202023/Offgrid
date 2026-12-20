package com.novarise.offgridstudio.ui.prints;

import com.novarise.offgridstudio.R;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.SparseArray;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

/**
 * OffGrid Studio, Android 8+. Copy this file and the og_ PNGs from res/drawable-nodpi.
 * In an Activity, setContentView(new OffGridStudio(this)).
 * The console and register use local examples. Call home() to bind your own app.
 */
public final class OffGridStudio extends FrameLayout {
    private static final int INK=0xff161511, GRAY=0xff6a6762, WHITE=0xffffffff, BG=0xfffffaf3;
    private static final int INTRO=0, PAPER=1, HOME=2;
    private final OffGridHome dashboard;
    private final Prints console;
    private final PaperDemo register;
    private final Path aperture=new Path();
    private final Paint rim=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int screen=INTRO;
    private boolean returnToIntro=true;
    private int sales,stage=2,order=104;
    private static final String[] STAGE={"Cut fabric","Stitching","Ready","Collected"};
    private static final String[] NEXT={"Start stitching","Mark ready","Mark collected","Next order"};
    private static final String[] CLIENT={"Nisha Rao","Isha Das","Dev Shah","Maya Roy"};
    private long openedAt=-1;
    private float startX,startY;
    private final Runnable finishReveal=this::settleReveal;

    public OffGridStudio(Context context){this(context,null);}
    public OffGridStudio(Context context,AttributeSet attrs){
        super(context,attrs);
        setBackgroundColor(BG);
        dashboard=new OffGridHome(context);
        dashboard.owner=this;
        register=new PaperDemo(context,this);
        console=new Prints(context,this);
        addView(console,new FrameLayout.LayoutParams(-1,-1));
        addView(register,new FrameLayout.LayoutParams(-1,-1));
        addView(dashboard,new FrameLayout.LayoutParams(-1,-1));
        replayOpening();
    }
    /** Access the scrollable home and its action, language, project and speech APIs. */
    public OffGridHome home(){return dashboard;}
    /** Called when the opening ends (Open Studio, the end of the tour or Skip). */
    public Runnable onEnter;
    public void replayOpening(){
        returnToIntro=true;
        preview(0,true);
    }
    /** Keep the first print still until the opening is on screen. */
    public void holdOpening(){console.pause();}
    public void skipOpening(){returnToIntro=false;finish(true);}

    private void preview(int channel,boolean tour){
        settleReveal();
        register.pause();
        register.setVisibility(GONE);
        dashboard.setVisibility(INVISIBLE);
        if(dashboard.handler==null)dashboard.setVoiceState(false,"",0);
        console.setVisibility(VISIBLE);
        screen=INTRO;
        console.start(channel,tour);
    }
    private void show(boolean digital){
        settleReveal();
        console.pause();
        screen=PAPER;
        console.setVisibility(GONE);
        dashboard.setVisibility(INVISIBLE);
        register.setVisibility(VISIBLE);
        register.start(digital);
    }
    // The dashboard owns the sample records. They never appear on the tickets.
    private boolean openSample(String id){
        if(dashboard.externalData || id==null)return false;
        if(id.equals("attendance")){show(true);return true;}
        boolean stock=id.equals("stock");
        if(!stock&&!id.equals("tailor"))return false;
        OffGridHome.Project item=dashboard.projects.get(stock?1:2);
        String label=stock?(sales==17?"Reset sales":"Log sale   +₹80"):NEXT[stage];
        dashboard.show(dashboard.popup(item.title).setMessage(dashboard.summary(item))
            .setPositiveButton(label,(d,i)->{
                if(stock)sales=(sales+1)%18;
                else if(stage<3)stage++;
                else{order++;stage=0;}
                syncProjects();
            }));
        return true;
    }
    private void syncProjects(){
        if(dashboard.externalData)return;
        Attendance a=register.records();
        dashboard.projects.set(0,new OffGridHome.Project("attendance","Attendance",
            a.count()+" present", Attendance.money(a.total()),"Total pay",OffGridHome.Icon.PEOPLE));
        dashboard.projects.set(1,new OffGridHome.Project("stock","Stock & Profit",
            (17-sales)+" in stock", Attendance.money(1320+sales*80),"Profit",OffGridHome.Icon.BOX));
        dashboard.projects.set(2,new OffGridHome.Project("tailor","Tailor Orders",
            CLIENT[(order-104)%CLIENT.length],STAGE[stage],"",OffGridHome.Icon.SCISSORS));
        dashboard.refresh();
    }
    private void finish(boolean instant){
        // In Offgrid Studio the opening hands over to the real home screen instead of the sample dashboard.
        if(onEnter!=null){register.pause();console.pause();screen=HOME;onEnter.run();return;}
        boolean paper=screen==PAPER;
        register.pause();
        console.pause();
        syncProjects();
        dashboard.scrollTo(0,0);
        dashboard.board.landing=paper && !dashboard.externalData && !instant?0:-1;
        dashboard.board.entered=instant?SystemClock.uptimeMillis()-7000:-1;
        screen=HOME;
        dashboard.setVisibility(VISIBLE);
        dashboard.board.invalidate();
        removeCallbacks(finishReveal);
        if(instant||!ValueAnimator.areAnimatorsEnabled()||getWidth()==0){
            settleReveal();
        }else{
            // The active input key expands into the studio microphone.
            startX=paper?getWidth()/2f:console.originX+console.scale*(91+107*console.channel);
            startY=paper?register.y0+register.unit*731:console.originY+console.scale*326;
            openedAt=SystemClock.uptimeMillis();
            console.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            register.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            postDelayed(finishReveal,580);
            postInvalidateOnAnimation();
        }
    }
    private void settleReveal(){
        removeCallbacks(finishReveal);
        openedAt=-1;
        if(screen==HOME){
            console.setVisibility(GONE);
            register.setVisibility(GONE);
        }
        console.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        register.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        invalidate();
    }
    @Override protected boolean drawChild(Canvas canvas,View child,long time){
        if(child!=dashboard||openedAt<0||!ValueAnimator.areAnimatorsEnabled())
            return super.drawChild(canvas,child,time);
        float t=Math.min(1f,Math.max(0,(SystemClock.uptimeMillis()-openedAt)/560f));
        float s=t*t*(3-2*t);
        float x=startX+(getWidth()/2f-startX)*s;
        float y=startY+(getHeight()*.329f-startY)*s;
        float radius=(float)Math.hypot(getWidth()*.51f,getHeight()*.70f)*s;
        if(t<1){
            rim.setColor(0xffff6619);
            canvas.drawCircle(x,y,radius+getWidth()*.012f*(1-t),rim);
        }
        aperture.reset();
        aperture.addCircle(x,y,Math.max(.01f,radius),Path.Direction.CW);
        canvas.save();
        canvas.clipPath(aperture);
        boolean more=super.drawChild(canvas,child,time);
        canvas.restore();
        if(t<1)postInvalidateOnAnimation();
        return more;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(openedAt>=0 && event.getActionMasked()==MotionEvent.ACTION_DOWN)settleReveal();
        return super.dispatchTouchEvent(event);
    }
    /** Return false when the Activity should handle Back itself. */
    public boolean handleBack(){
        if(openedAt>=0){settleReveal();return true;}
        if(screen==PAPER){finish(true);return true;}
        if(screen==INTRO)return false;
        if(dashboard.active && dashboard.handler==null){
            dashboard.setVoiceState(false,"",0);return true;
        }
        if(!returnToIntro)return false;
        preview(console.channel,false);
        return true;
    }
    /** Only store the sample's navigation and counters. Drawings and drafts stay in memory. */
    public void saveDemoState(Bundle target){
        target.putIntArray("offgrid.prints",new int[]{screen,console.channel,sales,stage,order,
            register.attendance.bits,dashboard.language,register.ready?1:0,returnToIntro?1:0});
    }
    public void restoreDemoState(Bundle state){
        if(state==null)return;
        int[] a=state.getIntArray("offgrid.prints");
        if(a==null||a.length!=9)return;
        sales=a[2];stage=a[3];order=a[4];register.attendance.bits=a[5];
        dashboard.setLanguage(a[6]);returnToIntro=a[8]!=0;
        preview(a[1],false);
        if(a[0]==PAPER)show(a[7]!=0);
        if(a[0]==HOME)finish(true);
    }
    @Override protected void onDetachedFromWindow(){
        settleReveal();
        super.onDetachedFromWindow();
    }


    /** Both sides of the scan read this one in-memory sample. */
    private static final class Attendance {
        static final String[] NAMES={"Asha","Ravi","Meera","Kabir"};
        static final int[] PAY={650,600,500,800};
        private int bits=7;
        void reset(){bits=7;}
        boolean present(int i){return (bits&(1<<i))!=0;}
        void toggle(int i){bits^=1<<i;}
        int count(){return Integer.bitCount(bits);}
        int total(){
            int result=0;
            for(int i=0;i<PAY.length;i++)if(present(i))result+=PAY[i];
            return result;
        }
        static String money(int value){
            return "₹"+(value<1000?String.valueOf(value):value/1000+","+String.valueOf(1000+value%1000).substring(1));
        }
        String summary(){return count()+" present  ·  "+money(total())+" total pay";}
    }

    /** One input, one ticket. Automatic advance is cancelled on the first touch. */
    private static final class Prints extends ViewGroup {
        private static final int ORANGE=0xffff5c17, LED=0xffff8548;
        private static final int[] CAP={R.drawable.og_cap00,R.drawable.og_cap10,R.drawable.og_cap20};
        private static final int[] LIT={R.drawable.og_cap01,R.drawable.og_cap11,R.drawable.og_cap21};
        private static final String[] TITLE={"Voice","Scan","Type"};
        private static final String[] PROMPT={"Speak your idea","Scan a sketch","Type a prompt"};
        private static final String[] NUM={"01 / 03","02 / 03","03 / 03"};
        private static final int PREV=3,NEXT_APP=4,STUDIO=5;
        private static final int[][] AREA={{38,294,106,63},{145,294,106,63},{252,294,106,63},
            {97,636,54,54},{245,636,54,54},{26,702,344,58}};
        private static final int HOLD_MS=1680;
        private final Path shape=new Path();
        private Canvas c;
        private int channel,previous,printed;
        private float scale=1,originX,originY,fraction,retract,swipeX,swipeY;
        private boolean cycling,candidate,swiping;
        private long switchAt=-1;
        private final Runnable advance=this::nextPrint;
        private void nextPrint(){
            if(!cycling||!motion()||host.screen!=INTRO){pause();return;}
            if(channel==2){host.finish(false);return;}
            swap(channel+1);
            postDelayed(advance,HOLD_MS);
        }
        void pause(){cycling=false;removeCallbacks(advance);}
        void start(int initial,boolean tour){
            pause();
            channel=previous=printed=initial;
            switchAt=-1;retract=0;fraction=motion()?0:1;
            candidate=swiping=false;
            cycling=tour&&motion();
            if(cycling)postDelayed(advance,HOLD_MS);
            invalidate();
        }
        private static boolean motion(){return ValueAnimator.areAnimatorsEnabled();}
        private static float ease(float v){
            float x=Math.min(1,Math.max(0,v));return x*x*(3-2*x);
        }
        private void swap(int method){
            previous=printed;retract=fraction;channel=method;
            switchAt=SystemClock.uptimeMillis();
            invalidate();
        }
        private void choose(int key){
            pause();
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if(key==STUDIO){host.finish(false);return;}
            swap(key<3?key:(channel+(key==PREV?2:1))%3);
            announceForAccessibility(NUM[channel]+". "+PROMPT[channel]);
        }
        @Override protected void onDetachedFromWindow(){
            pause();
            super.onDetachedFromWindow();
        }
        private static final Typeface NORMAL=Typeface.create("sans-serif",Typeface.NORMAL);
        private static final Typeface MED=Typeface.create("sans-serif-medium",Typeface.NORMAL);
        private static final Typeface BOLD=Typeface.create("sans-serif",Typeface.BOLD);
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final SparseArray<Bitmap> images=new SparseArray<>();
        private final RectF dst=new RectF();
        private final View[] buttons=new View[AREA.length];
        private final OffGridStudio host;
        Prints(Context context,OffGridStudio owner){
            super(context);host=owner;
            setBackgroundColor(BG);setWillNotDraw(false);
            for(int i=0;i<buttons.length;i++){
                final int key=i;
                View b=new View(context){
                    @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
                    @Override protected void drawableStateChanged(){
                        super.drawableStateChanged();Prints.this.invalidate();
                    }
                };
                buttons[i]=b;
                b.setFocusable(true);
                b.setOnClickListener(v->choose(key));
                b.setOnFocusChangeListener((v,focused)->{if(focused)pause();});
                addView(b);
            }
            String[] labels={"Voice","Scan","Type","Previous print","Next print","Open Studio"};
            for(int i=0;i<labels.length;i++)buttons[i].setContentDescription(labels[i]);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            float x=(e.getX()-originX)/scale,y=(e.getY()-originY)/scale;
            int event=e.getActionMasked();
            if(event==MotionEvent.ACTION_DOWN){
                pause();swipeX=x;swipeY=y;swiping=false;
                candidate=x>40&&x<356&&y>380&&y<630;
            }else if(event==MotionEvent.ACTION_MOVE&&candidate){
                float dx=Math.abs(x-swipeX),dy=Math.abs(y-swipeY);
                if(dx>12&&dx>dy*1.3f)swiping=true;
            }
            return swiping;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int event=e.getActionMasked();
            if(event==MotionEvent.ACTION_UP&&candidate){
                float x=(e.getX()-originX)/scale,y=(e.getY()-originY)/scale;
                float dx=x-swipeX;
                if(Math.abs(dx)>42&&Math.abs(dx)>Math.abs(y-swipeY)*1.3f)choose(dx>0?PREV:NEXT_APP);
            }
            if(event==MotionEvent.ACTION_CANCEL||event==MotionEvent.ACTION_UP)swiping=candidate=false;
            return true;
        }
        @Override protected void onMeasure(int ws,int hs){
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            scale=Math.max(.01f,Math.min(w/396f,h/808f));
            originX=(w-scale*396)/2;originY=(h-scale*808)/2;
            for(int i=0;i<buttons.length;i++){
                int[] a=AREA[i];
                buttons[i].measure(MeasureSpec.makeMeasureSpec(Math.round(scale*a[2]),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.round(scale*a[3]),MeasureSpec.EXACTLY));
            }
        }
        @Override protected void onLayout(boolean change,int l,int t,int r,int b){
            for(int i=0;i<buttons.length;i++){
                View v=buttons[i];int[] a=AREA[i];
                int x=Math.round(originX+scale*a[0]),y=Math.round(originY+scale*a[1]);
                v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());
            }
        }
        private void fill(int color){
            paint.setStyle(Paint.Style.FILL);paint.setColor(color);
        }
        private void rect(float x,float y,float w,float h,float r,int color){
            fill(color);c.drawRoundRect(x,y,x+w,y+h,r,r,paint);
        }
        private void line(float x,float y,float x2,float y2,int color,float w){
            fill(color);paint.setStrokeWidth(w);paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(x,y,x2,y2,paint);
        }
        private void disk(float x,float y,float r,int color){
            fill(color);c.drawCircle(x,y,r,paint);
        }
        private void art(int id,float x,float y,float w,float h){
            Bitmap bmp=images.get(id);
            if(bmp==null){bmp=BitmapFactory.decodeResource(getResources(),id);images.put(id,bmp);}
            dst.set(x-w/2,y-h/2,x+w/2,y+h/2);
            fill(WHITE);c.drawBitmap(bmp,null,dst,paint);
        }
        private float text(String s,float x,float y,float size,Typeface face,int color,float width,boolean center){
            fill(color);paint.setTypeface(face);paint.setTextSize(size);
            paint.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
            paint.setLetterSpacing(size>22?-.037f:-.015f);
            float w=paint.measureText(s);
            if(w>width){paint.setTextSize(size*width/w);w=width;}
            c.drawText(s,x,y-(paint.ascent()+paint.descent())*.5f,paint);return w;
        }
        private void outline(float x,float y,float w,float h,float r,int color,float size){
            fill(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(size);
            c.drawRoundRect(x,y,x+w,y+h,r,r,paint);
        }
        private void glyph(int mode,float x,float y,float scale,int ink){
            c.save();c.translate(x,y);c.scale(scale,scale);
            if(mode==0){
                rect(-3.7f,-10,7.4f,13.5f,4,ink);
                fill(ink);paint.setStrokeWidth(2);paint.setStyle(Paint.Style.STROKE);
                c.drawArc(-7,-7,7,7,0,180,false,paint);
                line(0,7,0,10,ink,2);
            }else if(mode==1){
                for(int j=0;j<4;j++){
                    line(-9,-4,-9,-8,ink,2);line(-9,-8,-4,-8,ink,2);c.rotate(90);
                }
                line(-6,0,6,0,ink,2);
            }else{
                line(-8,7,-5,1,ink,2);line(-5,1,5,-9,ink,2);
                line(5,-9,9,-5,ink,2);line(9,-5,-1,5,ink,2);
                line(-1,5,-8,7,ink,2);line(-4,1,-1,4,ink,2);
                line(1,9,9,9,ink,2);
            }
            c.restore();
        }
        private void display(float age,float t){
            if(channel==0){
                for(int j=0;j<11;j++){
                    float x=94+(j-5)*5.55f;
                    double a=(.5+.5*Math.sin(j*1.27+t*7))*26*(.5+.5*Math.cos((j-5)*.5));
                    float h=(float)(4+a+(.5+.5*Math.cos(j*.51+t*4))*11);
                    rect(x-1.7f,247-h/2,3.4f,h,1.7f,LED);
                }
            }else if(channel==1){
                glyph(1,94,247,2.15f,LED);
                float y=247+12*(float)Math.sin(t*6);
                line(68,y,120,y,WHITE,1.6f);
            }else art(R.drawable.og_keyboard,94,247,50,42);
            line(137,226,137,268,0x44ffffff,1);
            text(PROMPT[channel],155,247,21,MED,0xfffffcf6,178,false);
        }

        private void voicePrint(float age){
            // A moving envelope fills from left to right as the words appear.
            float done=ease((age-.27f)/.81f);
            for(int j=0;j<45;j++){
                float x=79+5.4f*j;
                float env=(float)(.8*Math.exp(-Math.pow((j-9)/5.,2))+
                    Math.exp(-Math.pow((j-23)/4.6,2))+.62*Math.exp(-Math.pow((j-36)/4.8,2)));
                float h=2.8f+env*(21+10*(float)Math.cos(j*1.49-age*8)+5*(float)Math.sin(j*.52+age*6));
                rect(x-1.86f,135-h,3.72f,2*h,1.86f,j<=done*44?ORANGE:0xffe6e3de);
            }
            String phrase=done<.22f?"“Build":done<.4f?"“Build me":done<.65f?"“Build me an":"“Build me an app.”";
            text(phrase,198,205,21.5f,MED,INK,242,true);
        }
        private void sketch(){
            c.save();c.translate(126,156);c.rotate(-5);
            rect(-41,-57,84,116,5,0x0e352514);
            rect(-42,-59,84,115,5,0xfffffcf0);
            outline(-42,-59,84,115,5,0xffd9d2bf,1);
            for(int j=0;j<15;j++)line(-39,-48+j*7,39,-48+j*7,0xffe3e8e4,.65f);
            int pen=0xff3b5070;
            line(-31,-45,-8,-46,pen,2.5f);
            line(21,-46,31,-45,pen,1.35f);line(21,-42,30,-41,pen,1.35f);
            line(-31,-33,30,-34,pen,1.35f);line(30,-34,31,1,pen,1.2f);
            line(31,1,-30,2,pen,1.3f);line(-30,2,-31,-33,pen,1.35f);
            line(-30,1,-12,-18,pen,1.45f);line(-12,-18,0,-6,pen,1.6f);
            line(0,-6,11,-14,pen,1.6f);line(11,-14,30,1,pen,1.6f);
            outline(13,-27,7,7,4,pen,1.3f);
            line(-30,13,23,11,pen,1.65f);line(-30,20,7,19,pen,1.45f);
            outline(-30,31,41,14,4,pen,1.5f);line(-22,38,3,37,pen,1.4f);
            c.restore();
        }
        private void screenMock(){
            rect(-43,-60,86,121,11,INK);
            rect(-40,-57,80,115,8,WHITE);
            rect(-30,-46,24,4,2,INK);
            line(21,-46,30,-46,INK,1.5f);line(21,-42,30,-42,INK,1.5f);
            rect(-31,-33,62,35,3,0xffffdec2);
            disk(18,-23,5.5f,0xffff7328);
            shape.reset();shape.moveTo(-31,0);shape.lineTo(-12,-19);shape.lineTo(0,-7);
            shape.lineTo(10,-15);shape.lineTo(31,0);shape.lineTo(30,2);
            shape.lineTo(-30,2);shape.close();fill(0xfffa6424);c.drawPath(shape,paint);
            rect(-31,11,55,4,2,0xff332f2a);rect(-31,19,39,3,1.5f,0xffb2aea8);
            rect(-31,31,43,14,4,ORANGE);rect(-21,37,22,2,1,WHITE);
        }
        private void scanPrint(float age){
            sketch();
            float progress=ease((age-.34f)/.8f);
            float y=91+131*progress;
            if(progress<1){
                for(int j=11;j>0;j--)rect(75,y-j,104,1,0,(12-j)*0x08000000+0x00ff6a15);
                line(75,y,179,y,0xffff5e10,2.6f);
            }
            line(188,157,207,157,ORANGE,2.35f);line(201,151,207,157,ORANGE,2.35f);
            line(201,163,207,157,ORANGE,2.35f);
            c.save();c.translate(269,157);
            outline(-43,-60,86,121,11,0xffdedbd5,1);
            c.clipRect(-46,-63,46,-62+126*progress);
            screenMock();c.restore();
        }
        private static final String[] KEYS={"QWERTYUIOP","ASDFGHJKL","ZXCVBNM"};
        private void typePrint(float age){
            String prompt="Build my app";
            int count=(int)(prompt.length()*Math.max(0f,Math.min(1f,(age-.29f)/.86f)));
            char active=count>0?Character.toUpperCase(prompt.charAt(count-1)):' ';
            rect(75,91,246,42,11,0xfff8f7f4);
            outline(75,91,246,42,11,0xffdedbd6,1);
            float width=text(prompt.substring(0,count),88,112,18,MED,INK,178,false);
            if(age<1.30f||Math.sin(age*9)>-.2)line(90+width,102,90+width,121,ORANGE,1.8f);
            disk(300,112,14,ORANGE);line(300,118,300,106,WHITE,1.9f);
            line(294,112,300,106,WHITE,1.9f);line(300,106,306,112,WHITE,1.9f);
            for(int j=0;j<3;j++){
                String row=KEYS[j];
                for(int k=0;k<row.length();k++){
                    boolean hit=row.charAt(k)==active&&age<1.34f;
                    float x=198+(k-(row.length()-1)*.5f)*24.4f,y=158+27*j+(hit?1.5f:0);
                    rect(x-10.4f,y-10,20.8f,23,4,hit?0xffcc4711:0xffd7d4ce);
                    rect(x-10.4f,y-10.5f,20.8f,21,4,hit?ORANGE:0xfff4f2ee);
                    text(row.substring(k,k+1),x,y,11.6f,MED,hit?WHITE:0xff393734,17,true);
                }
            }
        }
        private void receipt(int which,float age){
            art(R.drawable.og_slip,198,138,330,276);
            rect(74,27,36,36,11,0xffffede1);
            glyph(which,92,45,1,ORANGE);
            text(TITLE[which],121,45,22,BOLD,INK,118,false);
            text(NUM[which],291,45,12.4f,Typeface.MONOSPACE,GRAY,66,true);
            for(int i=0;i<31;i++)line(75+i*8,77,79+i*8,77,0xffd6d3cd,1);
            if(which==0)voicePrint(age);
            else if(which==1)scanPrint(age);
            else typePrint(age);
        }
        private void controls(){
            for(int j=0;j<2;j++){
                float x=j==0?124:272;
                disk(x,663,19.1f,0xffdcdbd4);
                disk(x,663,18.3f,buttons[j+PREV].isPressed()?0xfff9ded2:0xfffdfcfb);
                float dir=j==0?-1:1;
                line(x-dir*2,658,x+dir*3,663,INK,1.6f);line(x+dir*3,663,x-dir*2,668,INK,1.6f);
            }
            for(int j=0;j<3;j++){
                int x=198+(j-1)*19;
                if(j==channel)rect(x-7,660,14,6,3,ORANGE);
                else disk(x,663,3,0xffb6b6ae);
            }
            rect(26,702,344,58,18,buttons[STUDIO].isPressed()?0xff383834:INK);
            text("Open Studio",198,731,17,MED,WHITE,210,true);
            art(R.drawable.og_open,334,731,23,23);
            for(int i=0;i<buttons.length;i++)if(buttons[i].isFocused()){
                int[] a=AREA[i];rect(a[0],a[1],a[2],a[3],10,0x33ff5424);
            }
        }
        @Override protected void onDraw(Canvas canvas){
            long now=SystemClock.uptimeMillis();
            boolean animate=motion();
            if(!animate)pause();
            if(switchAt<0)switchAt=now;
            float age=animate?(now-switchAt)*.001f:2f;
            boolean old=retract>0 && age<.142f;
            float start=retract>0?.145f:.055f;
            fraction=old?retract*(1-ease(age/.142f)):ease((age-start)/.305f);
            float press=ease(age/.05f)*(1-ease((age-.076f)/.108f));
            c=canvas;c.save();c.translate(originX,originY);c.scale(scale,scale);
            art(R.drawable.og_head,198,35,352,42);
            art(R.drawable.og_slogan,198,111.5f,352,93);
            art(R.drawable.og_shell,198,296,396,278);
            display(age,age);
            for(int i=0;i<3;i++){
                boolean on=channel==i;
                float py=326+(on?2+3*press:0)+(buttons[i].isPressed()?3:0);
                art(on?LIT[i]:CAP[i],91+107*i,py,108,60);
            }
            if(fraction>0){
                c.save();c.clipRect(0,374,396,670);
                c.save();c.translate(0,374-258*(1-fraction));
                printed=old?previous:channel;receipt(printed,old?1.68f:age);c.restore();
                art(R.drawable.og_shade,198,394.5f,292,41);
                c.restore();
            }
            controls();
            c.restore();c=null;
            if(animate&&isShown()&&hasWindowFocus()&&age<2.4f)postInvalidateOnAnimation();
        }
        @Override public void onWindowFocusChanged(boolean focused){
            super.onWindowFocusChanged(focused);
            if(focused)invalidate();
        }
    }

    /**
     * A reversible scanner. Each frame clips the same attendance model at the
     * position of the user's thumb. Positions use the 396 x 808 drawing board.
     */
    private static final class PaperDemo extends ViewGroup {
        private static final int ORANGE=0xffff5424, PEN=0xff173989;
        private static final int SKIP=0, PRIMARY=1, ROW=2, SIGN=6, CLEAR=7, HANDLE=8;
        private static final int[][] REGIONS={{290,6,94,55},{26,702,344,58},
            {30,347,336,54},{30,402,336,54},{30,457,336,54},{30,512,336,54},
            {64,566,239,72},{303,568,48,68},{8,189,380,60}};
        private static final Typeface NORMAL=Typeface.create("sans-serif",Typeface.NORMAL);
        private static final Typeface MED=Typeface.create("sans-serif-medium",Typeface.NORMAL);
        private static final Typeface HEAVY=Typeface.create("sans-serif",Typeface.BOLD);
        private final OffGridStudio host;
        private final Attendance attendance=new Attendance();
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final SparseArray<Bitmap> cache=new SparseArray<>();
        private final RectF box=new RectF();
        private final Path signature=new Path();
        private final View[] hit=new View[9];
        private float x0,y0,unit=1,p,from,to,duration,downY,downP,lastX,lastY;
        private boolean dragging,moved,ink,writing,ready,teasing;
        private long start=-1,animation=-1,payChange=-1;
        private int penSamples,lastBand;
        private float previousTotal;
        private final long[] changes={-1000,-1000,-1000,-1000};
        private Canvas c;

        PaperDemo(Context context,OffGridStudio owner){
            super(context);
            host=owner;setWillNotDraw(false);setBackgroundColor(BG);
            for(int i=0;i<hit.length;i++){
                final int key=i;
                View v=new View(context){
                    @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
                    @Override protected void drawableStateChanged(){
                        super.drawableStateChanged();PaperDemo.this.invalidate();
                    }
                };
                hit[i]=v;
                if(i!=SIGN){
                    v.setFocusable(true);v.setOnClickListener(b->choose(key));
                }
                addView(v);
            }
            hit[SIGN].setOnTouchListener(this::write);
            hit[HANDLE].setOnTouchListener(this::pull);
            hit[SIGN].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            hit[CLEAR].setContentDescription("Erase signature");
            labels();
        }
        private void labels(){
            hit[SKIP].setContentDescription(ready?"Reset sample and erase the drawing":"Skip to Studio");
            hit[HANDLE].setContentDescription(ready?"Return to paper":"Scan the sample page");
            hit[PRIMARY].setContentDescription(ready?"Open Studio":"Scan this page");
            for(int i=0;i<4;i++)hit[ROW+i].setContentDescription(Attendance.NAMES[i]+", "+
                    Attendance.money(Attendance.PAY[i])+", "+(attendance.present(i)?"present":"absent")+". Tap to change.");
            hit[CLEAR].setVisibility(!ready&&ink?VISIBLE:INVISIBLE);
            hit[SIGN].setVisibility(!ready?VISIBLE:INVISIBLE);
        }
        Attendance records(){return attendance;}
        String summary(){return attendance.summary();}
        float position(){return p;}
        void start(boolean digital){
            start=-1;animation=payChange=-1;dragging=writing=false;
            teasing=!digital&&ValueAnimator.areAnimatorsEnabled();
            p=digital?1:0;ready=digital;labels();positionGrip();invalidate();
        }
        void reset(){
            signature.reset();ink=false;penSamples=0;
            attendance.reset();
            for(int i=0;i<changes.length;i++)changes[i]=-1000;
            start(false);
            announceForAccessibility("Sample reset. Drawing erased.");
        }
        void pause(){teasing=dragging=writing=false;animation=-1;}
        private void haptic(){performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}
        private static float limit(float x){return Math.min(1,Math.max(0,x));}
        private static float ease(float x){x=limit(x);return x*x*(3-2*x);}
        private float total(long now){
            if(payChange<0)return attendance.total();
            return previousTotal+(attendance.total()-previousTotal)*ease((now-payChange)/325f);
        }
        private void choose(int key){
            haptic();
            if(key==SKIP){if(ready)reset();else host.finish(true);return;}
            if(key==PRIMARY&&ready){host.finish(false);return;}
            if(key==PRIMARY||key==HANDLE){slide(!ready);return;}
            if(teasing){teasing=false;slide(false);}
            if(key==CLEAR){
                signature.reset();ink=false;penSamples=0;
            }else if(key>=ROW&&key<ROW+4){
                int i=key-ROW;
                long now=SystemClock.uptimeMillis();
                previousTotal=total(now);
                attendance.toggle(i);
                changes[i]=payChange=ValueAnimator.areAnimatorsEnabled()?now:-1000;
                announceForAccessibility(Attendance.NAMES[i]+(attendance.present(i)?" present. ":" absent. ")+summary());
            }
            labels();invalidate();
        }
        private void positionGrip(){
            hit[HANDLE].setTranslationY(unit*p*444);
        }
        private void settle(){
            p=to;ready=p==1;animation=-1;labels();positionGrip();
            if(ready)announceForAccessibility("Attendance example. "+summary()+". Tap a name to update pay.");
            invalidate();
        }
        void slide(boolean digital){
            dragging=teasing=false;from=p;to=digital?1:0;
            duration=230+Math.abs(to-from)*645;
            if(!ValueAnimator.areAnimatorsEnabled()||Math.abs(to-from)<.001f){settle();return;}
            animation=SystemClock.uptimeMillis();
            invalidate();
        }
        private boolean pull(View v,MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    dragging=true;teasing=moved=false;animation=-1;
                    downY=e.getRawY();downP=p;lastBand=(int)(p*6);
                    haptic();break;
                case MotionEvent.ACTION_MOVE:
                    if(!dragging)return true;
                    float dy=(e.getRawY()-downY)/unit;
                    if(Math.abs(dy)>4)moved=true;
                    if(moved){
                        p=limit(downP+dy/444);
                        int band=(int)(p*6);
                        if(lastBand!=band){haptic();lastBand=band;}
                        positionGrip();invalidate();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if(!dragging)return true;
                    dragging=false;
                    if(!moved)v.performClick();
                    else slide(Math.abs(p-downP)>.24f?p>downP:p>.5f);
                    break;
                case MotionEvent.ACTION_CANCEL:slide(ready);break;
            }
            return true;
        }
        private void sample(float x,float y,boolean first){
            if(penSamples>=4096)return;
            x=Math.max(66,Math.min(301,64+x/unit));y=Math.max(569,Math.min(635,566+y/unit));
            if(first){
                signature.moveTo(x,y);signature.lineTo(x+.12f,y);
            }else{
                signature.quadTo(lastX,lastY,(x+lastX)/2,(y+lastY)/2);
            }
            lastX=x;lastY=y;ink=true;penSamples++;
        }
        private boolean write(View v,MotionEvent e){
            int event=e.getActionMasked();
            if(event==MotionEvent.ACTION_DOWN){
                if(dragging||animation>=0)return true;
                if(teasing){teasing=false;slide(false);}
                writing=true;
                sample(e.getX(),e.getY(),true);
            }else if(writing){
                if(event==MotionEvent.ACTION_MOVE||event==MotionEvent.ACTION_UP){
                    for(int j=0;j<e.getHistorySize();j++)sample(e.getHistoricalX(j),e.getHistoricalY(j),false);
                    sample(e.getX(),e.getY(),false);
                }
                if(event==MotionEvent.ACTION_UP||event==MotionEvent.ACTION_CANCEL){
                    signature.lineTo(lastX,lastY);writing=false;
                }
            }
            if(event==MotionEvent.ACTION_DOWN)labels();
            invalidate();return true;
        }
        @Override protected void onMeasure(int ws,int hs){
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            unit=Math.max(.01f,Math.min(w/396f,h/808f));
            x0=(w-unit*396)/2;y0=(h-unit*808)/2;
            for(int i=0;i<hit.length;i++){
                int[] r=REGIONS[i];
                hit[i].measure(MeasureSpec.makeMeasureSpec(Math.round(unit*r[2]),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.round(unit*r[3]),MeasureSpec.EXACTLY));
            }
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            for(int i=0;i<hit.length;i++){
                int[] bounds=REGIONS[i];View v=hit[i];
                int x=Math.round(x0+unit*bounds[0]),y=Math.round(y0+unit*bounds[1]);
                v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());
            }
            positionGrip();
        }
        private void paint(int color){
            brush.setColor(color);brush.setStyle(Paint.Style.FILL);
        }
        private void line(float x,float y,float b,float d,float w,int color){
            paint(color);brush.setStrokeWidth(w);brush.setStrokeCap(Paint.Cap.ROUND);c.drawLine(x,y,b,d,brush);
        }
        private void rect(float x,float y,float w,float h,float r,int col){
            paint(col);c.drawRoundRect(x,y,x+w,y+h,r,r,brush);
        }
        private void label(String s,float x,float y,float size,Typeface font,int color,float spacing,Paint.Align align){
            paint(color);brush.setTextSize(size);brush.setTypeface(font);brush.setTextAlign(align);brush.setLetterSpacing(spacing);
            c.drawText(s,x,y-(brush.ascent()+brush.descent())*.5f,brush);
        }
        private void draw(int id,float x,float y,float w,float h){
            Bitmap img=cache.get(id);
            if(img==null){img=BitmapFactory.decodeResource(getResources(),id);cache.put(id,img);}
            box.set(x-w/2,y-h/2,x+w/2,y+h/2);
            paint(WHITE);c.drawBitmap(img,null,box,brush);
        }
        private void sign(){
            paint(PEN);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(2.25f);
            brush.setStrokeJoin(Paint.Join.ROUND);brush.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(signature,brush);
        }
        private float amount(int i,long now){
            float q=ease((now-changes[i])/215f);
            return attendance.present(i)?q:1-q;
        }
        private void paper(long now){
            draw(R.drawable.og_paper,198,434,396,526);
            for(int i=0;i<4;i++){
                float r=amount(i,now);
                if(r>.001f)draw(R.drawable.og_tick,316,369+i*55,39*r,39*r);
            }
            if(!ink)draw(R.drawable.og_here,199,605,238,56);
            else{
                sign();draw(R.drawable.og_close,326,604,18,18);
            }
        }
        private void app(long now){
            draw(R.drawable.og_card,198,434,396,526);
            for(int i=0;i<4;i++){
                float cy=374+i*55,q=amount(i,now),cx=314+20*q;
                rect(302,cy-12,44,24,12,0xffe0e1de);
                rect(302,cy-12,44,24,12,(Math.round(255*q)<<24)|(INK&0xffffff));
                paint(WHITE);c.drawCircle(cx,cy,9,brush);
                if(q>0){
                    paint((Math.round(255*q)<<24)|(ORANGE&0xffffff));c.drawCircle(cx,cy,9,brush);
                    line(cx-4,cy,cx-1.5f,cy+2.4f,1.65f,WHITE);line(cx-1.5f,cy+2.4f,cx+3.7f,cy-2.6f,1.65f,WHITE);
                }
            }
            label("Day’s pay",57,591,12.5f,MED,0xffd4d4cf,0,Paint.Align.LEFT);
            label(Attendance.money(Math.round(total(now))),57,616,24,HEAVY,WHITE,-.025f,Paint.Align.LEFT);
            line(174,584,174,625,.84f,0xff53534e);
            if(ink){
                rect(191,582,147,44,9,0xfffffcf2);
                c.save();c.translate(191,582);c.scale(.55f,.55f);c.translate(-70,-561);sign();c.restore();
            }else label(attendance.count()+" of 4 present",266,604,16,MED,WHITE,-.02f,Paint.Align.CENTER);
        }
        private void board(long now,float t){
            float y=219+444*p,cut=y-12+p*26;
            if(p>.002f){c.save();c.clipRect(0,168,396,cut);app(now);c.restore();}
            c.save();c.clipRect(0,cut,396,705);paper(now);c.restore();
            if(p==0&&!dragging&&ValueAnimator.areAnimatorsEnabled()&&t<3.15f)y+=Math.sin(t*4)*1.7f;
            draw(R.drawable.og_beam,198,y+9.5f,396,125);
            c.save();c.translate(198,y-1);c.rotate(180*ease((p-.82f)/.18f));
            line(-8,-3,0,3,3.25f,0xff862e0a);line(0,3,8,-3,3.25f,0xff862e0a);
            line(-8,-4,0,2,3.25f,WHITE);line(0,2,8,-4,3.25f,WHITE);
            c.restore();
        }
        @Override protected void onDraw(Canvas canvas){
            long now=SystemClock.uptimeMillis();
            if(start<0)start=now;
            float time=(now-start)/1000f;
            boolean motion=ValueAnimator.areAnimatorsEnabled();
            if(teasing){
                p=motion?.50f*(ease((time-.32f)/.64f)-ease((time-1.18f)/.54f)):0;
                if(time>=1.72f||!motion){teasing=false;p=0;}
                positionGrip();
            }else if(animation>=0){
                float q=ease((now-animation)/duration);
                p=from+(to-from)*q;positionGrip();
                if(q>=1||!motion)settle();
            }
            c=canvas;c.save();c.translate(x0,y0);c.scale(unit,unit);
            draw(R.drawable.og_logo,39,35,32,32);
            label("OffGrid",62,35,24.5f,HEAVY,INK,-.05f,Paint.Align.LEFT);
            label(ready?"Reset":"Skip",337,35,15,MED,GRAY,-.014f,Paint.Align.RIGHT);
            draw(ready?R.drawable.og_replay:R.drawable.og_arrow,353,35,17,17);
            draw(R.drawable.og_title,198,105,354,99);
            String hint=ready&&!dragging?"Tap a name to update the day’s pay.":
                    p>.015f&&!teasing?"Drag the scanner to switch views.":
                    ink?"Now pull the orange grip down.":"Draw a mark, then pull the scanner down.";
            label(hint,198,163,15.6f,NORMAL,0xff50514c,-.014f,Paint.Align.CENTER);
            board(now,time);
            rect(26,702,344,58,18,hit[PRIMARY].isPressed()?0xff393835:INK);
            label(ready?"Open Studio":"Scan this page",198,731,17,MED,WHITE,-.017f,Paint.Align.CENTER);
            draw(ready?R.drawable.og_open:R.drawable.og_build,334,731,23,23);
            for(int i=0;i<hit.length;i++){
                View v=hit[i];
                if(v.isFocused()||(i>=ROW&&i<ROW+4&&v.isPressed())){
                    int[] r=REGIONS[i];rect(r[0],r[1]+(i==HANDLE?444*p:0),r[2],r[3],9,0x28ff5424);
                }
            }
            c.restore();c=null;
            if(motion&&(teasing||animation>=0||time<3.15f||payChange>=0&&now-payChange<350))postInvalidateOnAnimation();
        }
    }

    /** Destination screen. Hosts can supply their own data and action handler. */
    public static final class OffGridHome extends ScrollView {
        public enum Action { START_VOICE, STOP_VOICE, TYPE, SCAN, IDEAS, ALL_APPS, OPEN, MORE }
        public interface Handler { void onAction(Action action, Project project); }
        public enum Icon { PEOPLE, BOX, SCISSORS, CALENDAR, NOTE, WALLET }

        public static final class Project {
            public final String id, title, detail, value, caption;
            public final Icon icon;
            public Project(String id, String title, String detail, String value, String caption, Icon icon) {
                this.id = id;
                this.title = title == null ? "" : title;
                this.detail = detail == null ? "" : detail;
                this.value = value == null ? "" : value;
                this.caption = caption == null ? "" : caption;
                this.icon = icon == null ? Icon.NOTE : icon;
            }
        }

        private static final int INK=0xff161511, GRAY=0xff6a6762, ACCENT=0xffff570f;
        private static final int BASE=0xfffffaf3, WHITE=0xffffffff, LINE=0xffeae7e2;
        private static final int[] TINT={0xffffefe1,0xffe3f7e5,0xfff2e6fc,0xffe3edfc,0xfffff0ce,0xffe0f1f3};
        private static final int[] COLOR={0xffe9510d,0xff117344,0xff70279b,0xff3568b4,0xff93611e,0xff23757b};
        private static final Typeface REG=Typeface.create("sans-serif",Typeface.NORMAL);
        private static final Typeface MED=Typeface.create("sans-serif-medium",Typeface.NORMAL);
        private static final Typeface BOLD=Typeface.create("sans-serif",Typeface.BOLD);
        private static final int LANG=0,MORE=1,MIC=2,TYPE=3,SCAN=4,IDEAS=5,ALL=6,FIRST=7;
        private static final String[] CODES={"EN","हि","ಕ"}, LANGUAGES={"English","हिन्दी","ಕನ್ನಡ"};
        private final List<Project> projects=new ArrayList<>();
        private final HomeBoard board;
        private Handler handler;
        private OffGridStudio owner;
        private boolean externalData;
        private int language;
        private boolean active;
        private float volume;
        private String transcript="", draft="";
        private AlertDialog dialog;
        private final Runnable endExample=()->setVoiceState(false,"",0);

        public OffGridHome(Context context){this(context,null);}
        public OffGridHome(Context context, AttributeSet attrs){
            super(context,attrs);
            setFillViewport(true);
            setVerticalScrollBarEnabled(false);
            setBackgroundColor(BASE);
            board=new HomeBoard(context);
            addView(board,new ScrollView.LayoutParams(-1,-2));
            samples();
            refresh();
        }

        // Public integration surface. Call from the main thread.
        public void setActionHandler(Handler listener){
            setVoiceState(false,"",0);
            handler=listener;
        }
        public void setProjects(List<Project> incoming){
            externalData=true;
            projects.clear();
            if(incoming!=null)projects.addAll(incoming);
            refresh();
        }
        public void setLanguage(int index){
            language=index>=0 && index<LANGUAGES.length?index:0;
            if(handler==null)setVoiceState(false,"",0);
            refresh();
        }
        public int getLanguage(){return language;}
        /** Level is a normalized amplitude in the range 0 to 1. */
        public void setVoiceState(boolean listening, String text, float level){
            boolean changed=active!=listening;
            if(changed)board.setPulse(listening);
            active=listening;
            transcript=text==null?"":text;
            volume=Float.isNaN(level)?0:Math.max(0,Math.min(1,level));
            if(!listening)removeCallbacks(endExample);
            if(changed)refresh();else board.invalidate();
        }
        public void replayEntrance(){board.landing=-1;board.entered=-1;board.invalidate();}

        private void samples(){
            projects.add(new Project("attendance","Attendance","3 present","₹1,750","Total pay",Icon.PEOPLE));
            projects.add(new Project("stock","Stock & Profit","17 in stock","₹1,320","Profit",Icon.BOX));
            projects.add(new Project("tailor","Tailor Orders","Nisha Rao","Ready","",Icon.SCISSORS));
            projects.add(new Project("gym","Gym Fees","Memberships","","",Icon.PEOPLE));
            projects.add(new Project("bills","Daily Expenses","Spending log","","",Icon.WALLET));
            projects.add(new Project("shift","Shift Planner","Weekly schedule","","",Icon.CALENDAR));
            projects.add(new Project("orders","Shop Orders","Order book","","",Icon.BOX));
            projects.add(new Project("notes","Client Notes","Customer records","","",Icon.NOTE));
            projects.add(new Project("fees","Fee Register","Payments","","",Icon.WALLET));
        }
        private String tr(String en,String hi,String kn){return language==1?hi:language==2?kn:en;}
        private String prompt(){return tr("What will you build?","आप क्या बनाएँगे?","ಏನು ರಚಿಸುವಿರಿ?");}
        private String offline(){return tr("Works offline on this phone","इस फ़ोन पर ऑफ़लाइन काम करता है","ಈ ಫೋನ್‌ನಲ್ಲಿ ಆಫ್‌ಲೈನ್‌ನಲ್ಲಿ ಕೆಲಸ ಮಾಡುತ್ತದೆ");}
        private String voice(){return active?tr("Tap to stop","रोकने के लिए टैप करें","ನಿಲ್ಲಿಸಲು ಟ್ಯಾಪ್ ಮಾಡಿ"):
            tr("Tap to speak","बोलने के लिए टैप करें","ಮಾತನಾಡಲು ಟ್ಯಾಪ್ ಮಾಡಿ");}
        private String type(){return tr("Type","लिखें","ಬರೆಯಿರಿ");}
        private String scan(){return tr("Scan page","पेज स्कैन करें","ಸ್ಕ್ಯಾನ್ ಮಾಡಿ");}
        private String ideas(){return tr("Ideas","सुझाव","ಐಡಿಯಾ");}
        private String apps(){return tr("Your apps","आपके ऐप","ನಿಮ್ಮ ಆ್ಯಪ್‌ಗಳು");}
        private String all(){return tr("View all","सभी देखें","ಎಲ್ಲವನ್ನೂ ನೋಡಿ");}
        private String more(){return tr("More options","अन्य विकल्प","ಇನ್ನಷ್ಟು ಆಯ್ಕೆಗಳು");}
        private String lang(){return tr("Language","भाषा","ಭಾಷೆ");}
        private String example(){return tr("Track gym members and fees","जिम के सदस्य और फ़ीस दर्ज करें","ಜಿಮ್ ಸದಸ್ಯರ ಶುಲ್ಕ ದಾಖಲಿಸಿ");}
        private String summary(Project p){return p.detail+"  "+p.value+" "+p.caption;}
        private void refresh(){
            String[] titles={lang()+", "+LANGUAGES[language],more(),voice(),type(),scan(),ideas(),all()+", "+apps()+", "+projects.size()};
            for(int i=0;i<FIRST;i++)board.buttons[i].setContentDescription(titles[i]);
            for(int j=0;j<3;j++){
                View v=board.buttons[FIRST+j];
                v.setVisibility(j<projects.size()?VISIBLE:INVISIBLE);
                if(j<projects.size()){
                    Project p=projects.get(j);
                    v.setContentDescription(p.title+", "+summary(p));
                }
            }
            board.invalidate();
        }

        private void choose(int key){
            if(key>=FIRST && key-FIRST>=projects.size())return;
            if(handler==null && key!=MIC && active)setVoiceState(false,"",0);
            if(key==LANG){
                show(popup(lang()).setSingleChoiceItems(LANGUAGES,language,(d,i)->{
                    setLanguage(i);d.dismiss();
                }));
                return;
            }
            Action event;
            switch(key){
                case MORE:event=Action.MORE;break;
                case MIC:event=active?Action.STOP_VOICE:Action.START_VOICE;break;
                case TYPE:event=Action.TYPE;break;
                case SCAN:event=Action.SCAN;break;
                case IDEAS:event=Action.IDEAS;break;
                case ALL:event=Action.ALL_APPS;break;
                default:event=Action.OPEN;
            }
            Project item=key>=FIRST?projects.get(key-FIRST):null;
            if(handler!=null){handler.onAction(event,item);return;}
            preview(event,item);
        }
        private AlertDialog.Builder popup(String title){
            return new AlertDialog.Builder(getContext(),android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle(title).setNegativeButton(android.R.string.cancel,null);
        }
        private void show(AlertDialog.Builder builder){
            if(dialog!=null)dialog.dismiss();
            dialog=builder.show();
        }
        private void edit(String initial){
            EditText input=new EditText(getContext());
            input.setTextColor(INK);input.setHintTextColor(GRAY);
            input.setMinLines(2);input.setHint(example());input.setText(initial);
            input.setSelection(input.length());
            int pad=(int)(20*getResources().getDisplayMetrics().density);
            input.setPadding(pad,pad,pad,pad);
            show(popup(tr("Describe your app","अपना ऐप बताएँ","ನಿಮ್ಮ ಆ್ಯಪ್ ವಿವರಿಸಿ")).setView(input)
                .setPositiveButton(tr("Keep draft","ड्राफ़्ट रखें","ಕರಡು ಉಳಿಸಿ"),(d,i)->draft=input.getText().toString()));
        }
        private void preview(Action event,Project item){
            switch(event){
                case START_VOICE:
                    setVoiceState(true,example(),.74f);
                    announceForAccessibility(example());postDelayed(endExample,3200);break;
                case STOP_VOICE:endExample.run();break;
                case TYPE:edit(draft);break;
                case SCAN:
                    if(owner!=null){owner.show(false);break;}
                    show(popup(scan()).setMessage(tr("Sample page","उदाहरण पेज","ಮಾದರಿ ಪುಟ")+
                        "\n\nAttendance\n\nAsha       ₹650\nRavi        ₹600\nMeera     ₹500")
                        .setPositiveButton(tr("Use example","उदाहरण चुनें","ಮಾದರಿ ಬಳಸಿ"),
                            (d,i)->edit(tr("Track attendance and daily pay","हाज़िरी और वेतन दर्ज करें","ಹಾಜರಾತಿ ಮತ್ತು ವೇತನ ದಾಖಲಿಸಿ"))));
                    break;
                case IDEAS:
                    String[] suggestions={example(),tr("Track sales and profit","बिक्री और मुनाफ़ा दर्ज करें","ಮಾರಾಟ ಮತ್ತು ಲಾಭ ದಾಖಲಿಸಿ"),
                        tr("Manage tailoring orders","सिलाई के ऑर्डर सँभालें","ಹೊಲಿಗೆ ಆದೇಶಗಳನ್ನು ನಿರ್ವಹಿಸಿ")};
                    show(popup(ideas()).setItems(suggestions,(d,i)->edit(suggestions[i])));break;
                case ALL_APPS:
                    List<Project> list=new ArrayList<>(projects);
                    String[] rows=new String[list.size()];
                    for(int i=0;i<rows.length;i++)rows[i]=list.get(i).title;
                    if(rows.length==0)edit(draft);
                    else show(popup(apps()).setItems(rows,(d,i)->preview(Action.OPEN,list.get(i))));
                    break;
                case OPEN:
                    if(owner!=null && owner.openSample(item.id))break;
                    show(popup(item.title).setMessage(summary(item)).setPositiveButton(android.R.string.ok,null));break;
                case MORE:
                    String replay=tr("Replay animation","फिर से चलाएँ","ಮತ್ತೆ ಪ್ಲೇ ಮಾಡಿ");
                    String[] options=owner==null?new String[]{lang(),replay}:
                        new String[]{lang(),tr("Replay opening","शुरुआत फिर से देखें","ಆರಂಭವನ್ನು ಮತ್ತೆ ನೋಡಿ"),replay};
                    show(popup(more()).setItems(options,(d,i)->{if(i==0)choose(LANG);
                        else if(i==1&&owner!=null)owner.replayOpening();
                        else replayEntrance();}));break;
            }
        }
        @Override protected void onDetachedFromWindow(){
            removeCallbacks(endExample);
            if(dialog!=null){dialog.dismiss();dialog=null;}
            if(handler==null)setVoiceState(false,"",0);
            super.onDetachedFromWindow();
        }
        private static float ease(float t,float a,float b){
            float x=Math.max(0,Math.min(1,(t-a)/(b-a)));
            return x*x*(3-2*x);
        }
        private static int withAlpha(int color,float opacity){
            return (color&0x00ffffff)|(Math.round((color>>>24)*Math.max(0,Math.min(1,opacity)))<<24);
        }
        private static int mix(int a,int b,float t){
            int r=Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
            int g=Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
            int z=Math.round((a&255)*(1-t)+(b&255)*t);
            return 0xff000000|(r<<16)|(g<<8)|z;
        }

        /** The accessible targets have the same coordinates as their artwork.
         * The ScrollView keeps the list reachable on short devices. */
        private final class HomeBoard extends ViewGroup {
            private final int[][] bounds={
                {268,9,75,52},{344,9,50,52},{113,174,170,211},
                {20,397,103,65},{123,397,148,65},{271,397,105,65},
                {252,499,128,54},{12,560,372,77},{12,638,372,77},{12,716,372,77}};
            final View[] buttons=new View[bounds.length];
            private float unit=1,margin,height,fit=1;
            private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path=new Path();
            private Canvas c;
            private int landing=-1;
            private long entered=-1,pulse=-10000;
            private float from,to;
            private final GradientSet material=new GradientSet();

            HomeBoard(Context context){
                super(context,null);
                setWillNotDraw(false);
                for(int i=0;i<buttons.length;i++){
                    final int key=i;
                    View cell=new View(context){
                        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
                        @Override protected void drawableStateChanged(){
                            super.drawableStateChanged();HomeBoard.this.invalidate();
                        }
                    };
                    cell.setFocusable(true);
                    cell.setOnClickListener(v->{
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        choose(key);
                    });
                    addView(cell);buttons[i]=cell;
                }
            }
            private float y(float ref){return height*ref/808;}
            private int exact(float size){return MeasureSpec.makeMeasureSpec(Math.round(size),MeasureSpec.EXACTLY);}
            @Override protected void onMeasure(int wSpec,int hSpec){
                int w=MeasureSpec.getSize(wSpec);
                unit=Math.max(.01f,Math.min(w/396f,getResources().getDisplayMetrics().density*1.3f));
                int h=MeasureSpec.getMode(hSpec)==MeasureSpec.EXACTLY?MeasureSpec.getSize(hSpec):Math.round(724*unit);
                height=Math.min(h/unit,900);
                fit=Math.min(1,height/808);margin=(w-unit*396)/2;
                setMeasuredDimension(w,h);
                for(int i=0;i<buttons.length;i++){
                    buttons[i].measure(exact(bounds[i][2]*unit),exact(y(bounds[i][3])*unit));
                }
            }
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                for(int i=0;i<buttons.length;i++){
                    View v=buttons[i];
                    int x=Math.round(margin+bounds[i][0]*unit),top=Math.round(y(bounds[i][1])*unit);
                    v.layout(x,top,x+v.getMeasuredWidth(),top+v.getMeasuredHeight());
                }
            }
            void setPulse(boolean on){
                long time=SystemClock.uptimeMillis();
                from=strength(time);to=on?1:0;pulse=time;invalidate();
            }
            private float strength(long ms){return from+(to-from)*ease(ms-pulse,0,250);}
            private void color(int col){
                p.setShader(null);p.setColor(col);p.setStyle(Paint.Style.FILL);
            }
            private void pen(int col,float w){
                color(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);
                p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            }
            private void line(float x,float y,float a,float b,int col,float w){
                pen(col,w);c.drawLine(x,y,a,b,p);
            }
            private void disk(float x,float y,float r,int col){
                color(col);c.drawCircle(x,y,r,p);
            }
            private void lens(float x,float y,float r,Shader shader){
                color(WHITE);p.setShader(shader);c.drawCircle(x,y,r,p);
            }
            private void box(float x,float y,float w,float h,float rad,int col){
                color(col);c.drawRoundRect(x,y,x+w,y+h,rad,rad,p);
            }
            private float measure(String s,float size,Typeface font,float tracking,float limit){
                p.setTypeface(font);p.setTextSize(size);
                p.setLetterSpacing(language==0?tracking:0);
                float width=p.measureText(s);
                if(width>limit){p.setTextSize(size*limit/width);width=limit;}
                return width;
            }
            private float text(String s,float x,float cy,float size,Typeface font,float tracking,int col,
                               float limit,Paint.Align align){
                float width=measure(s,size,font,tracking,limit);
                color(col);p.setTextAlign(align);
                c.drawText(s,x,cy-(p.ascent()+p.descent())*.5f,p);
                return width;
            }
            private void mid(String s,float x,float cy,float size,Typeface font,int col,float max){
                text(s,x,cy,size,font,-.022f,col,max,Paint.Align.CENTER);
            }
            private void tick(float x,float y,float r,int col,float width){
                line(x-r,y,x-r*.26f,y+r*.7f,col,width);
                line(x-r*.26f,y+r*.7f,x+r,y-r*.72f,col,width);
            }
            private void next(float x,float y,float size,int col){
                line(x-size*.45f,y-size,x+size*.55f,y,col,1.65f);
                line(x+size*.55f,y,x-size*.45f,y+size,col,1.65f);
            }
            private void brand(float t){
                float pos=y(36)-12*(1-ease(t,0,.36f));
                c.save();c.translate(24,pos);
                for(int i=0;i<3;i++){
                    float dy=-11+8.5f*i-5*(2-i)*(1-ease(t,0,.4f));
                    path.reset();path.moveTo(0,dy);path.lineTo(13,dy);path.lineTo(17,dy-3);
                    path.lineTo(29,dy-3);path.lineTo(23,dy+6);path.lineTo(0,dy+6);path.close();
                    color(ACCENT);c.drawPath(path,p);
                }
                float w=text("OffGrid",38,0,23.4f,BOLD,-.055f,INK,86,Paint.Align.LEFT);
                text("Studio",43+w,.35f,21.4f,REG,-.046f,INK,70,Paint.Align.LEFT);
                c.restore();
                box(270,pos-17,74,36,18,0xffe7e6df);
                box(270.8f,pos-16.3f,72.4f,34.2f,17,WHITE);
                pen(INK,1.36f);c.drawCircle(286,pos,7.35f,p);
                c.drawOval(282.95f,pos-7.35f,289.05f,pos+7.35f,p);
                line(279,pos,293,pos,INK,1.26f);
                mid(CODES[language],310,pos,13.3f,MED,INK,22);
                line(326,pos-1.5f,330,pos+2.25f,INK,1.6f);line(330,pos+2.25f,334,pos-1.5f,INK,1.6f);
                for(int i=0;i<3;i++)disk(357+7*i,pos,1.92f,INK);
            }
            private void heading(float t){
                float top=y(106)-8*(1-ease(t,.04f,.42f));
                String title=active?(handler==null?tr("Voice demo","आवाज़ का नमूना","ಧ್ವನಿ ಉದಾಹರಣೆ"):
                    tr("Listening…","सुन रहे हैं…","ಆಲಿಸುತ್ತಿದೆ…")):prompt();
                float width=text(title,198,top,35.4f,BOLD,-.049f,INK,354,Paint.Align.CENTER);
                if(!active && language==0){
                    float end=198+width*.5f-8,span=width*.273f*ease(t,.20f,.65f);
                    path.reset();path.moveTo(end-span,top+22);
                    path.quadTo(end-span*.48f,top+16,end,top+20);
                    path.quadTo(end-span*.43f,top+19,end-span+2,top+25);
                    path.close();color(ACCENT);c.drawPath(path,p);
                }
                float base=y(150);
                if(!active){
                    float w=measure(offline(),14.8f,REG,-.012f,308);
                    float x=186-w/2;
                    path.reset();path.moveTo(x,base-7);path.lineTo(x+6,base-4.5f);path.lineTo(x+6,base);
                    path.quadTo(x+5.5f,base+5,x,base+7.3f);path.quadTo(x-5.5f,base+5,x-6,base);
                    path.lineTo(x-6,base-4.5f);path.close();
                    pen(0xff347759,1.42f);c.drawPath(path,p);tick(x,base,2.7f,0xff347759,1.37f);
                    text(offline(),209,base,14.8f,REG,-.012f,GRAY,308,Paint.Align.CENTER);
                }else{
                    String s=transcript;
                    if(handler==null && language==0 && ValueAnimator.areAnimatorsEnabled()){
                        float sec=(SystemClock.uptimeMillis()-pulse)/1000f;
                        int end=Math.min(s.length(),(int)(sec*21));
                        s=s.substring(0,Math.max(0,end));
                    }
                    if(s.codePointCount(0,s.length())>44)s=s.substring(0,s.offsetByCodePoints(0,43))+"…";
                    mid(s,198,base,17,MED,0xffbb4116,339);
                }
            }

            // All shaders live in button-local coordinates and are reused between frames.
            private final class GradientSet {
                final Shader shadow=new RadialGradient(0,12,85,
                    new int[]{0x844a220a,0x524c290d,0x15472b18,0x00462b12},
                    new float[]{0,.60f,.84f,1},Shader.TileMode.CLAMP);
                final Shader bezel=new LinearGradient(-28,-71,34,69,
                    new int[]{0xffa59b8a,0xfffffdf6,0xffd4cfc5,0xffbdb6ab,0xfffffcf1,0xffc6bcad},
                    new float[]{0,.17f,.43f,.66f,.82f,1},Shader.TileMode.CLAMP);
                final Shader recess=new LinearGradient(0,-60,0,60,
                    new int[]{0xff574132,0xffb19981,0xff452207},null,Shader.TileMode.CLAMP);
                final Shader enamel=new RadialGradient(-16,-22,81,
                    new int[]{0xffffa742,0xffff7a13,0xffff5904,0xffff4d00,0xffcf3900},
                    new float[]{0,.33f,.66f,.9f,1},Shader.TileMode.CLAMP);
                final Shader gloss=new RadialGradient(-19,-31,22,0x67fff9b5,0x00ffffff,Shader.TileMode.CLAMP);
                final Shader lip=new LinearGradient(0,-54,0,54,
                    new int[]{0xaaffd293,0x05ffb378,0x14ff7023,0x97ffac3b},null,Shader.TileMode.CLAMP);
            }
            private void dial(float strength){
                lens(0,8,91,material.shadow);
                disk(0,1,69.8f,0xffb8ae9f);
                lens(0,0,69.6f,material.bezel);
                pen(0x80ffffff,.75f);c.drawCircle(0,-.3f,69,p);
                // Fine machined marks around the aluminium ring.
                c.save();
                for(int i=0;i<144;i++){
                    float end=i%12==0?62.2f:i%3==0?64.5f:66.25f;
                    line(0,-68.5f,0,-end,i%3==0?0x77504438:0x43504438,i%3==0?.75f:.53f);
                    c.rotate(2.5f);
                }
                c.restore();
                lens(0,0,59.6f,material.recess);
                disk(0,1,58.3f,0xff562508);
                boolean pushed=buttons[MIC].isPressed();
                float compression=pushed?.961f:1;
                c.save();c.translate(0,pushed?1.6f:-.9f);c.scale(compression,compression);
                disk(0,1.5f,57.35f,0xffac3100);
                lens(0,0,56.8f,material.enamel);
                lens(-19,-31,22,material.gloss);
                pen(WHITE,2.15f);p.setShader(material.lip);c.drawCircle(0,0,54,p);
                pen(0x42ffebae,1.55f);c.drawArc(-49,-50,49,47,213,49,false,p);
                // Crossfade from microphone to stop without touching the layout.
                int micColor=withAlpha(WHITE,1-strength);
                box(-6.4f,-18.5f,12.8f,23.5f,6.4f,micColor);
                pen(micColor,3.25f);c.drawArc(-12, -9,12,11,0,180,false,p);
                line(-12,-.7f,-12,1,micColor,3.25f);line(12,-.7f,12,1,micColor,3.25f);
                line(0,11,0,18,micColor,3.25f);
                float d=11*strength;
                if(d>0)box(-d,-d,2*d,2*d,4,withAlpha(WHITE,strength));
                c.restore();
            }
            private void voiceArea(float t,float strength){
                float intro=ease(t,.01f,.56f);
                float liveTime=ValueAnimator.areAnimatorsEnabled()?
                    t+strength*Math.max(0,(SystemClock.uptimeMillis()-pulse)*.001f):t;
                float phase=liveTime*2.65f;
                c.save();c.translate(198,y(266));c.scale(1,fit);
                // A quiet dotted field gives the moving bars a fixed reference.
                for(int j=-5;j<=5;j++)for(int i=-11;i<=11;i++){
                    if(i*i+j*j<17)continue;
                    float a=intro*(1-.53f*Math.abs(i)/11f)*(.25f+.75f*strength);
                    disk(i*16.5f,j*16.5f,.81f,withAlpha(0x46dc8d3f,a));
                }
                if(strength>0 && ValueAnimator.areAnimatorsEnabled()){
                    for(int j=0;j<2;j++){
                        float q=(liveTime*.96f+j*.5f)%1;
                        pen(withAlpha(ACCENT,(1-q)*.27f*strength),1.1f);
                        c.drawCircle(0,0,69+q*24,p);
                    }
                }
                for(int s=-1;s<=1;s+=2){
                    for(int i=0;i<15;i++){
                        float x=s*(76+i*8.25f);
                        float distance=i-3.6f-1.55f*(float)Math.sin(phase*.68f+s*.21f);
                        float peak=(float)Math.exp(-distance*distance/10f);
                        float smallPeak=(float)Math.exp(-Math.pow(i-9.7,2)/8);
                        float wobble=(float)Math.cos(phase*1.74f-i*.82f+s*.33f);
                        float level=handler==null?.65f+.32f*(float)Math.sin(phase*2.6f):volume;
                        float amplitude=peak*(27+5*wobble)+smallPeak*(7+3*wobble);
                        // Calm to the dotted line after the entrance. Voice input wakes the bars.
                        float idle=ValueAnimator.areAnimatorsEnabled()?1-ease(t,1.6f,3.5f):0;
                        float height=2.45f+intro*(Math.max(idle,strength)*amplitude+strength*level*(10+11*peak)*(1+.4f*wobble));
                        int col=mix(0xffff5706,0xffffc299,ease(i,3,10));
                        col=mix(col,0xff393630,ease(i,10,11.5f));
                        col=mix(col,ACCENT,strength*.5f);
                        box(x-2.12f,-height,4.24f,2*height,2.12f,col);
                    }
                }
                float size=fit*(.79f+.21f*intro+.048f*(float)Math.sin(intro*Math.PI));
                c.scale(size,size/fit);dial(strength);
                c.restore();
                mid(voice(),198,y(365)+8*(1-intro),18.2f,BOLD,INK,280);
            }
            private void toolIcon(int key,float x,float cy){
                c.save();c.translate(x,cy);
                if(key==TYPE){
                    path.reset();path.moveTo(-9,8);path.lineTo(-7,2);path.lineTo(3,-8);
                    path.quadTo(5,-10,7,-8);path.lineTo(9,-6);path.quadTo(10,-5,8,-3);
                    path.lineTo(-3,7);path.close();pen(INK,1.65f);c.drawPath(path,p);
                    line(1,-6,6,-1,INK,1.5f);line(-7,2,-3,6,INK,1.5f);
                    line(0,8,9,8,ACCENT,1.65f);
                }else if(key==SCAN){
                    c.save();
                    for(int i=0;i<4;i++){
                        path.reset();path.moveTo(-9,-3);path.lineTo(-9,-6);
                        path.quadTo(-9,-9,-6,-9);path.lineTo(-3,-9);
                        pen(INK,1.75f);c.drawPath(path,p);c.rotate(90);
                    }
                    c.restore();line(-4.5f,0,4.5f,0,ACCENT,2);
                }else{
                    path.reset();path.moveTo(-2.6f,5.4f);path.cubicTo(-2.6f,2,-6,2,-6,-2);
                    path.cubicTo(-6,-10,6,-10,6,-2);path.cubicTo(6,2,2.6f,2,2.6f,5.4f);
                    path.close();pen(INK,1.65f);c.drawPath(path,p);
                    line(-2,8.5f,2,8.5f,INK,1.75f);
                    line(0,-12,0,-10,ACCENT,1.5f);line(-9,-9,-7.5f,-7.5f,ACCENT,1.5f);
                    line(9,-9,7.5f,-7.5f,ACCENT,1.5f);
                }
                c.restore();
            }
            private void tools(float t){
                float cy=y(429)+18*(1-ease(t,.09f,.49f)),h=28*fit;
                for(int j=7;j>=1;j--)box(20-j,cy-h+4-j*.6f,356+2*j,2*h+j*1.2f,18+j,0x0359472a);
                box(19,cy-h-.6f,358,2*h+1.2f,18.6f,0x50d9d0bf);
                box(19.6f,cy-h,356.8f,2*h,18,WHITE);
                for(int i=TYPE;i<=IDEAS;i++){
                    int[] region=bounds[i];
                    float center=region[0]+region[2]/2f,max=region[2]-39;
                    if(i!=TYPE)line(region[0],cy-13,region[0],cy+13,0xffe3e1db,1);
                    String s=i==TYPE?type():i==SCAN?scan():ideas();
                    float w=measure(s,15.6f,MED,-.023f,max);
                    toolIcon(i,center-w/2-4.5f,cy);
                    text(s,center+14,cy,15.6f,MED,-.023f,INK,max,Paint.Align.CENTER);
                }
            }

            private void badge(Icon icon,float x,float cy){
                int i=icon.ordinal(),col=COLOR[i];
                c.save();c.translate(x,cy);c.scale(fit,fit);
                box(-22.5f,-22.5f,45,45,13.5f,TINT[i]);
                pen(col,1.67f);
                switch(icon){
                    case PEOPLE:
                        c.drawCircle(-2.5f,-4.5f,3.75f,p);
                        path.reset();path.moveTo(-10,7.5f);path.cubicTo(-10,-1,-4,1,0,1);
                        path.quadTo(5,1,5,7.5f);path.close();c.drawPath(path,p);
                        c.drawArc(1,-8,9,-1,-71,138,false,p);
                        c.drawArc(1,1,10,11,-55,67,false,p);break;
                    case BOX:
                        path.reset();path.moveTo(0,-10);path.lineTo(9,-5);path.lineTo(9,5);
                        path.lineTo(0,10);path.lineTo(-9,5);path.lineTo(-9,-5);path.close();
                        path.moveTo(-9,-5);path.lineTo(0,0);path.lineTo(9,-5);
                        path.moveTo(0,0);path.lineTo(0,10);c.drawPath(path,p);break;
                    case SCISSORS:
                        c.drawCircle(-6,-5.2f,3.35f,p);c.drawCircle(-6,5.2f,3.35f,p);
                        line(-3.5f,3.5f,8.5f,-8.5f,col,1.72f);
                        line(-3.5f,-3.5f,8.5f,8.5f,col,1.72f);break;
                    case WALLET:
                        c.drawRoundRect(-10,-7,10,7,3,3,p);c.drawRoundRect(2,-3,10,3,1,1,p);break;
                    case CALENDAR:
                        c.drawRoundRect(-9,-8,9,9,2,2,p);line(-9,-3,9,-3,col,1.5f);
                        tick(0,3,3,col,1.6f);break;
                    case NOTE:
                        c.drawRoundRect(-8,-10,8,10,2,2,p);
                        line(-4,-4,4,-4,col,1.5f);line(-4,1,2,1,col,1.5f);break;
                }
                c.restore();
            }
            private void project(Project item,float cy){
                badge(item.icon,47,cy);
                float right=item.value.isEmpty()?255:171;
                text(item.title,83,cy-(item.detail.isEmpty()?0:10.4f*fit),17.4f,BOLD,-.029f,INK,right,Paint.Align.LEFT);
                text(item.detail,83,cy+11.6f*fit,14.6f,REG,-.013f,GRAY,right,Paint.Align.LEFT);
                if(!item.value.isEmpty() && item.caption.isEmpty()){
                    float w=measure(item.value,13.4f,MED,-.015f,58);
                    box(343-w-29,cy-12,w+29,24,12,0xffe5f7e8);
                    disk(325-w,cy,3.2f,0xff178640);
                    text(item.value,335,cy,13.4f,MED,-.015f,0xff146d35,58,Paint.Align.RIGHT);
                }else{
                    text(item.value,342,cy-10.4f*fit,17.2f,BOLD,-.024f,INK,85,Paint.Align.RIGHT);
                    text(item.caption,342,cy+11.6f*fit,14.1f,REG,-.015f,GRAY,85,Paint.Align.RIGHT);
                }
                next(365,cy,5,0xff87847e);
            }
            private void tray(float t){
                c.save();c.translate(0,29*(1-ease(t,.1f,.53f)));
                float x=-margin/unit,w=getWidth()/unit,top=y(488);
                box(x,top-1,w,getHeight()/unit-top+60,32,0x09b3a99a);
                box(x,top,w,getHeight()/unit-top+60,32,WHITE);
                float cy=y(528);
                float title=text(apps(),25,cy,22,BOLD,-.039f,INK,174,Paint.Align.LEFT);
                String count=String.valueOf(projects.size());
                float cw=Math.max(23,12+8*count.length());
                box(33+title,cy-11.5f,cw,23,11.5f,0xffefeeeb);
                mid(count,33+title+cw/2,cy,13.8f,MED,0xff56534f,cw-6);
                text(all(),346,cy,14.7f,MED,-.019f,INK,103,Paint.Align.RIGHT);
                line(353,cy,368,cy,INK,1.58f);next(365.5f,cy,5,INK);
                if(projects.isEmpty())mid(tr("Your first app will appear here","आपका पहला ऐप यहाँ दिखेगा","ಮೊದಲ ಆ್ಯಪ್ ಇಲ್ಲಿ ಕಾಣಿಸುತ್ತದೆ"),198,y(655),16,REG,GRAY,338);
                for(int i=0;i<Math.min(3,projects.size());i++){
                    float row=y(598+78*i)+10*(1-ease(t,.17f+.055f*i,.57f+.055f*i));
                    if(i==landing && ValueAnimator.areAnimatorsEnabled()){
                        float a=ease(t,.25f,.55f)*(1-ease(t,.75f,1.65f));
                        if(a>0)box(13,row-y(35),370,y(70),18,withAlpha(TINT[projects.get(i).icon.ordinal()],a*.60f));
                    }
                    project(projects.get(i),row);
                    if(i<2 && i+1<projects.size())line(25,row+y(39),371,row+y(39),LINE,.85f);
                }
                c.restore();
            }
            @Override protected void onDraw(Canvas canvas){
                long now=SystemClock.uptimeMillis();
                if(entered<0)entered=now;
                boolean animate=ValueAnimator.areAnimatorsEnabled();
                float age=(now-entered)*.001f;
                // Let the resting meter settle to avoid a permanent render loop.
                float t=animate?Math.min(age,6f):2.4f;
                float level=animate?strength(now):active?1:0;
                c=canvas;c.save();c.translate(margin,0);c.scale(unit,unit);
                brand(t);heading(t);voiceArea(t,level);tools(t);tray(t);
                for(int i=0;i<buttons.length;i++){
                    View v=buttons[i];
                    if(v.getVisibility()!=VISIBLE)continue;
                    if(v.isFocused() || (v.isPressed() && i!=MIC)){
                        int[] r=bounds[i];
                        box(r[0]+2,y(r[1]+2),r[2]-4,y(r[3]-4),14,0x19ff591c);
                    }
                }
                c.restore();c=null;
                if(animate && isShown() && hasWindowFocus() && (active || age<3.6f || now-pulse<320))
                    postInvalidateOnAnimation();
            }
            @Override public void onWindowFocusChanged(boolean focused){
                super.onWindowFocusChanged(focused);
                if(focused)invalidate();
            }
        }
    }
}
