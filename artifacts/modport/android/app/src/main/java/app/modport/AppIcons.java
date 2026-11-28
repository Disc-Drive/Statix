package app.modport;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import java.util.List;

/** App identities always use the package's own icon when installed. */
final class AppIcons {
    static LinearLayout row(Context context,String name,String pkg,int size,int color) {
        int gap=dp(context,12),iconSize=dp(context,size>=20?44:32);
        LinearLayout row=new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(context,5),0,dp(context,5));
        Drawable icon;
        try{icon=context.getPackageManager().getApplicationIcon(pkg);}
        catch(Exception unavailable){icon=context.getPackageManager().getDefaultActivityIcon();}
        ImageView image=new ImageView(context);image.setImageDrawable(icon);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams imageParams=new LinearLayout.LayoutParams(iconSize,iconSize);
        imageParams.setMargins(0,0,gap,0);row.addView(image,imageParams);
        TextView label=new TextView(context);label.setText(name);label.setTextSize(size);label.setTextColor(color);
        label.setTypeface(Typeface.DEFAULT,size>=20?Typeface.BOLD:Typeface.NORMAL);
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        return row;
    }
    static ArrayAdapter<String> adapter(Context context,List<String> names,List<String> packages,int textColor) {
        return new ArrayAdapter<String>(context,android.R.layout.simple_spinner_item,names) {
            @Override public View getView(int position,View convertView,ViewGroup parent) {
                return AppIcons.row(context,names.get(position),packages.get(position),15,textColor);
            }
            @Override public View getDropDownView(int position,View convertView,ViewGroup parent) {
                LinearLayout view=AppIcons.row(context,names.get(position),packages.get(position),15,android.graphics.Color.WHITE);
                view.setPadding(dp(context,12),dp(context,6),dp(context,12),dp(context,6));return view;
            }
        };
    }
    private static int dp(Context context,int n){return Math.round(n*context.getResources().getDisplayMetrics().density);}
}
