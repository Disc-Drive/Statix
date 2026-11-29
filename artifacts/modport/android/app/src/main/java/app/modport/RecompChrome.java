package app.modport;

import android.animation.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Scroll-aware library controls. Only the game-list scroll view drives this. */
final class RecompChrome {
    private final View header,bottom;
    private final int headerLayoutHeight,bottomLayoutHeight;
    private final int hideDistance,showDistance;
    private final BooleanSupplier canHide;
    private final Consumer<Boolean> onChanged;
    private ValueAnimator animation;
    private int headerHeight,bottomHeight,distance,transition;
    private boolean compact,changing;
    private long ignoreUntil;

    RecompChrome(View header,View bottom,int hideDistance,int showDistance,
                 BooleanSupplier canHide,Consumer<Boolean> onChanged){
        this.header=header;this.bottom=bottom;this.hideDistance=hideDistance;
        headerLayoutHeight=header.getLayoutParams().height;
        bottomLayoutHeight=bottom==null?ViewGroup.LayoutParams.WRAP_CONTENT:bottom.getLayoutParams().height;
        this.showDistance=showDistance;this.canHide=canHide;this.onChanged=onChanged;
        header.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){
                transition++;if(animation!=null)animation.cancel();
            }
        });
    }
    void follow(ScrollView scroll){
        scroll.setTag("recompGridScroll");
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{
            // Reflow expands the viewport and can clamp its scroll position. That is
            // not a reverse gesture and must not immediately reopen the controls.
            if(changing||SystemClock.uptimeMillis()<ignoreUntil)return;
            int delta=y-oldY;if(delta==0)return;
            int maximum=scroll.getChildCount()==0?0:Math.max(0,scroll.getChildAt(0).getHeight()
                    -scroll.getHeight()+scroll.getPaddingTop()+scroll.getPaddingBottom());
            if(delta<0&&oldY>maximum&&y==maximum)return;
            if((delta>0)!=(distance>0))distance=0;
            distance+=delta;
            if(compact&&(y==0||distance<=-showDistance))show();
            else if(!compact&&y>=hideDistance&&distance>=hideDistance&&canHide.getAsBoolean())setCompact(true);
        });
    }
    void show(){setCompact(false);}
    void showFromFocus(){if(!changing)show();}
    void toggle(){setCompact(!compact);}
    private void setCompact(boolean next){
        if(compact==next)return;
        if(headerHeight==0||header.getLayoutParams().height==ViewGroup.LayoutParams.WRAP_CONTENT)
            headerHeight=header.getHeight();
        if(bottom!=null&&(bottomHeight==0||bottom.getLayoutParams().height==ViewGroup.LayoutParams.WRAP_CONTENT))
            bottomHeight=bottom.getHeight();
        if(headerHeight==0)return;
        int generation=++transition;
        if(animation!=null)animation.cancel();
        compact=next;changing=true;distance=0;onChanged.accept(compact);
        int startHeader=header.getVisibility()==View.GONE?0:header.getHeight();
        int startBottom=bottom==null||bottom.getVisibility()==View.GONE?0:bottom.getHeight();
        int endHeader=compact?0:headerHeight,endBottom=compact?0:bottomHeight;
        header.setVisibility(View.VISIBLE);
        if(bottom!=null)bottom.setVisibility(View.VISIBLE);
        animation=ValueAnimator.ofFloat(0,1);animation.setDuration(180);
        animation.addUpdateListener(value->{
            float fraction=(float)value.getAnimatedValue();
            resize(header,Math.round(startHeader+(endHeader-startHeader)*fraction));
            if(bottom!=null)resize(bottom,Math.round(startBottom+(endBottom-startBottom)*fraction));
            float opacity=compact?1-fraction:fraction;
            header.setAlpha(opacity);if(bottom!=null)bottom.setAlpha(opacity);
        });
        animation.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator animator){
                if(generation!=transition)return;
                finish(header,compact);if(bottom!=null)finish(bottom,compact);
                changing=false;ignoreUntil=SystemClock.uptimeMillis()+100;
            }
        });
        animation.start();
    }
    private static void resize(View view,int height){
        ViewGroup.LayoutParams params=view.getLayoutParams();params.height=height;view.setLayoutParams(params);
    }
    private void finish(View view,boolean hidden){
        view.setVisibility(hidden?View.GONE:View.VISIBLE);view.setAlpha(1);
        resize(view,hidden?0:view==bottom?bottomLayoutHeight:headerLayoutHeight);
    }
}
