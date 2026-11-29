package app.modport;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Baseline-independent toolbar symbols drawn in a centered 24-unit square. */
final class ToolbarIconDrawable extends Drawable {
    enum Kind { SEARCH,REFRESH,SORT,MORE,UP,DOWN }
    private final Kind kind;
    private final int size;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    ToolbarIconDrawable(Kind kind,int color,int size){
        this.kind=kind;this.size=size;paint.setColor(color);
        paint.setStrokeWidth(2);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
    }
    @Override public void draw(Canvas canvas){
        Rect bounds=getBounds();float scale=Math.min(bounds.width(),bounds.height())/24f;
        int saved=canvas.save();canvas.translate(bounds.exactCenterX(),bounds.exactCenterY());
        canvas.scale(scale,scale);canvas.translate(-12,-12);paint.setStyle(Paint.Style.STROKE);path.reset();
        switch(kind){
            case SEARCH:
                canvas.drawCircle(10,10,6,paint);canvas.drawLine(14.5f,14.5f,20,20,paint);break;
            case REFRESH:
                canvas.drawArc(new RectF(4,4,20,20),40,280,false,paint);
                path.moveTo(20,4);path.lineTo(20,10);path.lineTo(14,10);canvas.drawPath(path,paint);break;
            case SORT:
                canvas.drawLine(8,4,8,20,paint);canvas.drawLine(16,4,16,20,paint);
                path.moveTo(4,8);path.lineTo(8,4);path.lineTo(12,8);
                path.moveTo(12,16);path.lineTo(16,20);path.lineTo(20,16);canvas.drawPath(path,paint);break;
            case MORE:
                paint.setStyle(Paint.Style.FILL);
                for(int x=5;x<=19;x+=7)canvas.drawCircle(x,12,1.5f,paint);break;
            case UP:
            case DOWN:
                boolean up=kind==Kind.UP;
                path.moveTo(6,up?15:9);path.lineTo(12,up?9:15);path.lineTo(18,up?15:9);
                canvas.drawPath(path,paint);break;
        }
        canvas.restoreToCount(saved);
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
