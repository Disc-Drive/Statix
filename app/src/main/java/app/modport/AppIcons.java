package app.modport;

import android.content.Context;
import android.graphics.Color;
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
        LinearLayout.LayoutParams imageParams=new LinearLayout.LayoutParams(iconSize,iconSize);
        imageParams.setMargins(0,0,gap,0);
        try {
            Drawable icon=context.getPackageManager().getApplicationIcon(pkg);
            ImageView image=new ImageView(context);image.setImageDrawable(icon);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(image,imageParams);
        } catch(Exception unavailable) {
            TextView fallback=new TextView(context);
            String initials=name==null||name.trim().isEmpty()?"·":name.trim().substring(0,1).toUpperCase(java.util.Locale.ROOT);
            boolean darkSurface=isLight(color);
            fallback.setText(initials);fallback.setTextColor(darkSurface?MainActivity.WHITE:MainActivity.NAVY);
            fallback.setTextSize(Math.max(12,size-2));fallback.setGravity(Gravity.CENTER);
            fallback.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            android.graphics.drawable.GradientDrawable plate=new android.graphics.drawable.GradientDrawable();
            plate.setColor(darkSurface?Color.rgb(48,60,70):Color.rgb(215,220,214));
            plate.setCornerRadius(dp(context,8));fallback.setBackground(plate);
            fallback.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(fallback,imageParams);
        }
        TextView label=new TextView(context);label.setText(name);label.setTextSize(size);label.setTextColor(color);
        label.setTypeface(Typeface.create(size>=20?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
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
    private static boolean isLight(int color){return (Color.red(color)*299+Color.green(color)*587+Color.blue(color)*114)/1000>150;}
}
