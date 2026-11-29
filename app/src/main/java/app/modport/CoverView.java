package app.modport;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

/** Rounds the complete fitted image itself, including letterboxed box shapes. */
final class CoverView extends ImageView {
    private final Path outline=new Path();
    private final RectF imageBounds=new RectF();
    private final float radius;
    private final Paint badgePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF badgeBounds=new RectF();
    private boolean installed;
    void setInstalled(boolean value){if(installed!=value){installed=value;invalidate();}}
    CoverView(Context context){
        super(context);
        radius=12*context.getResources().getDisplayMetrics().density;
        setScaleType(ScaleType.FIT_CENTER);
    }
    @Override protected void onDraw(Canvas canvas){
        Drawable image=getDrawable();
        if(image==null||image.getIntrinsicWidth()<=0||image.getIntrinsicHeight()<=0){
            super.onDraw(canvas);imageBounds.set(0,0,getWidth(),getHeight());drawInstalledBadge(canvas);return;
        }
        imageBounds.set(0,0,image.getIntrinsicWidth(),image.getIntrinsicHeight());
        getImageMatrix().mapRect(imageBounds);imageBounds.offset(getPaddingLeft(),getPaddingTop());
        outline.reset();outline.addRoundRect(imageBounds,radius,radius,Path.Direction.CW);
        int saved=canvas.save();canvas.clipPath(outline);super.onDraw(canvas);canvas.restoreToCount(saved);
        drawInstalledBadge(canvas);
    }
    private void drawInstalledBadge(Canvas canvas){
        if(!installed)return;
        float density=getResources().getDisplayMetrics().density;
        badgePaint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        badgePaint.setTextSize(12*getResources().getDisplayMetrics().scaledDensity);
        float width=badgePaint.measureText("Installed")+16*density,margin=8*density;
        if(imageBounds.width()<width+2*margin)return;
        badgeBounds.set(imageBounds.right-margin-width,imageBounds.top+margin,
                imageBounds.right-margin,imageBounds.top+margin+24*density);
        badgePaint.setColor(0xf0143527);canvas.drawRoundRect(badgeBounds,10*density,10*density,badgePaint);
        badgePaint.setColor(0xffdbf5df);
        canvas.drawText("Installed",badgeBounds.centerX()-badgePaint.measureText("Installed")/2,
                badgeBounds.centerY()-(badgePaint.ascent()+badgePaint.descent())/2,badgePaint);
    }
}
