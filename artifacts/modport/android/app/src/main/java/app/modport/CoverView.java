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
    CoverView(Context context){
        super(context);
        radius=12*context.getResources().getDisplayMetrics().density;
        setScaleType(ScaleType.FIT_CENTER);
    }
    @Override protected void onDraw(Canvas canvas){
        Drawable image=getDrawable();
        if(image==null||image.getIntrinsicWidth()<=0||image.getIntrinsicHeight()<=0){super.onDraw(canvas);return;}
        imageBounds.set(0,0,image.getIntrinsicWidth(),image.getIntrinsicHeight());
        getImageMatrix().mapRect(imageBounds);imageBounds.offset(getPaddingLeft(),getPaddingTop());
        outline.reset();outline.addRoundRect(imageBounds,radius,radius,Path.Direction.CW);
        int saved=canvas.save();canvas.clipPath(outline);super.onDraw(canvas);canvas.restoreToCount(saved);
    }
}
