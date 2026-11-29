package app.modport;

import android.graphics.Color;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Fixed slots survive page changes; only the selection indicator moves. */
final class BottomNavigation extends FrameLayout {
    static final String[] PAGES={"Home","Recomps","ROMs","Emulators","Downloads","Settings"};
    private final MainActivity ui;
    private final View highlight;
    private final Button[] buttons=new Button[PAGES.length];
    private int selected=-1;
    BottomNavigation(MainActivity ui){
        super(ui);this.ui=ui;setTag("mainNavigationBar");setBackgroundColor(MainActivity.NAVY);
        setLayoutParams(new LinearLayout.LayoutParams(-1,ui.dpSize(54)));
        highlight=new View(ui);highlight.setTag("navigationHighlight");addView(highlight,new FrameLayout.LayoutParams(0,ui.dpSize(46)));
        LinearLayout slots=ui.row();slots.setTag("mainNavigation");
        addView(slots,new FrameLayout.LayoutParams(-1,-1));
        for(int i=0;i<PAGES.length;i++){
            final String page=PAGES[i];
            Button button=new Button(ui);buttons[i]=button;
            button.setText(page);button.setAllCaps(false);button.setTextSize(11);
            button.setMinWidth(0);button.setMinimumWidth(0);button.setPadding(0,0,0,0);
            button.setSingleLine(true);button.setBackgroundColor(Color.TRANSPARENT);
            button.setFocusable(true);button.setContentDescription(page);
            button.setOnClickListener(v->{if(!ui.isWorking())ui.navigate(page);});
            button.setOnFocusChangeListener((v,focused)->{
                button.setTextColor(focused||"active".equals(button.getTag())?MainActivity.ORANGE:Color.rgb(189,196,198));
                button.setBackground(focused?ui.rounded(Color.argb(45,255,126,58),8):null);
            });
            slots.addView(button,new LinearLayout.LayoutParams(0,-1,1));
        }
    }
    void select(String page){
        int next=0;for(int i=0;i<PAGES.length;i++)if(PAGES[i].equals(page))next=i;
        boolean animate=selected>=0&&selected!=next;selected=next;
        for(int i=0;i<buttons.length;i++){
            buttons[i].setTag(i==selected?"active":null);
            buttons[i].setTextColor(i==selected?MainActivity.ORANGE:Color.rgb(189,196,198));
        }
        android.graphics.drawable.GradientDrawable bg=ui.rounded(ui.isLightAppearance()?Color.rgb(48,56,64):MainActivity.SURFACE,8);
        bg.setStroke(ui.dpSize(1),MainActivity.ORANGE);highlight.setBackground(bg);
        move(animate);
    }
    private void move(boolean animate){
        if(getWidth()==0||selected<0)return;
        int slot=getWidth()/PAGES.length;
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)highlight.getLayoutParams();
        lp.width=slot-ui.dpSize(6);lp.topMargin=ui.dpSize(4);highlight.setLayoutParams(lp);
        float x=selected*(getWidth()/(float)PAGES.length)+ui.dpSize(3);
        highlight.animate().cancel();
        if(animate)highlight.animate().translationX(x).setDuration(190).setInterpolator(new DecelerateInterpolator()).start();
        else highlight.setTranslationX(x);
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);move(false);}
}
