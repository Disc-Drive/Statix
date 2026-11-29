package app.modport;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/** User-selected emulator shortcuts; adding an app does not claim system/core compatibility. */
final class EmulatorsScreen {
    private final MainActivity ui;
    private final ModStore store;
    EmulatorsScreen(MainActivity ui,ModStore store){this.ui=ui;this.store=store;}
    void render(LinearLayout parent) {
        LinearLayout header=ui.row();
        header.addView(ui.heading("Emulators",27,MainActivity.INK),new LinearLayout.LayoutParams(0,-2,1));
        header.addView(ui.button("Add emulator",true,this::add));parent.addView(header);
        Map<String,Emulation.App> installed=new HashMap<>();
        for(Emulation.App app:Emulation.installedApps(ui))installed.put(app.pkg,app);
        if(store.emulators().length()==0){ui.note(parent,"No emulators added","Install an emulator, then add it here.");return;}
        LinearLayout controls=ui.row();
        controls.addView(ui.text(store.emulators().length()+" shortcuts",13,MainActivity.MUTED),new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(ui.button("Manage",false,()->manage(installed)));parent.addView(controls);
        int width=ui.getResources().getConfiguration().screenWidthDp;
        int columns=Math.max(2,Math.min(6,(width-44)/160));
        LinearLayout grid=ui.column();grid.setTag("emulatorGrid");parent.addView(grid);
        LinearLayout row=null;
        for(int i=0;i<store.emulators().length();i++){
            String pkg=store.emulators().optString(i);
            Emulation.App app=installed.get(pkg);
            String name=app==null?pkg:app.name;
            if(i%columns==0){row=ui.row();row.setGravity(Gravity.TOP);grid.addView(row);}
            LinearLayout tile=ui.column();tile.setTag("emulator:"+pkg);tile.setGravity(Gravity.CENTER);
            tile.setPadding(ui.dpSize(10),ui.dpSize(20),ui.dpSize(10),ui.dpSize(16));tile.setMinimumHeight(ui.dpSize(216));
            LinearLayout identity=AppIcons.row(ui,name,pkg,19,MainActivity.INK);
            identity.setOrientation(LinearLayout.VERTICAL);identity.setGravity(Gravity.CENTER);
            identity.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(ui.dpSize(80),ui.dpSize(80)));
            TextView label=(TextView)identity.getChildAt(1);label.setGravity(Gravity.CENTER);label.setMinLines(2);label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,-2);labelParams.topMargin=ui.dpSize(14);label.setLayoutParams(labelParams);
            tile.addView(identity);
            if(app==null){TextView unavailable=ui.text("Not installed",12,MainActivity.MUTED);unavailable.setGravity(Gravity.CENTER);tile.addView(unavailable);}
            tile.setFocusable(true);tile.setClickable(true);tile.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            tile.setContentDescription(app==null?name+", not installed. Manage shortcut":"Open "+name);
            tile.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                    super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
                }
            });
            tile.setOnClickListener(v->{if(!ui.isWorking()){if(app==null)options(pkg,name);else new Emulation(ui,store).launchApp(pkg);}});
            tile.setOnLongClickListener(v->{if(!ui.isWorking())options(pkg,name);return true;});
            paint(tile,false);tile.setOnFocusChangeListener((v,focused)->paint(tile,focused));
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);
            cell.setMargins(ui.dpSize(5),ui.dpSize(6),ui.dpSize(5),ui.dpSize(6));row.addView(tile,cell);
        }
        int remainder=store.emulators().length()%columns;
        if(remainder!=0)for(int i=remainder;i<columns;i++){
            View spacer=new View(ui);spacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,0,1);cell.setMargins(ui.dpSize(5),0,ui.dpSize(5),0);row.addView(spacer,cell);
        }
    }
    private void paint(LinearLayout tile,boolean focused){
        android.graphics.drawable.GradientDrawable background=ui.rounded(MainActivity.SURFACE,14);
        if(focused)background.setStroke(ui.dpSize(2),MainActivity.ORANGE);
        tile.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ff7e3a),
                background,ui.rounded(android.graphics.Color.WHITE,14)));
    }
    private void manage(Map<String,Emulation.App> installed){
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        for(int i=0;i<store.emulators().length();i++){
            String pkg=store.emulators().optString(i);Emulation.App app=installed.get(pkg);
            packages.add(pkg);names.add(app==null?pkg+" · Not installed":app.name);
        }
        new AlertDialog.Builder(ui).setTitle("Manage emulators")
                .setAdapter(AppIcons.adapter(ui,names,packages,MainActivity.WHITE),(dialog,index)->options(packages.get(index),names.get(index)))
                .setNegativeButton("Cancel",null).show();
    }
    private void options(String pkg,String name){
        new AlertDialog.Builder(ui).setTitle(name).setItems(new String[]{"Remove shortcut"},(dialog,index)->remove(pkg))
                .setNegativeButton("Cancel",null).show();
    }
    private void remove(String pkg){
        ui.work("Removing shortcut",()->{
            JSONArray next=new JSONArray();
            for(int j=0;j<store.emulators().length();j++)if(!pkg.equals(store.emulators().optString(j)))next.put(store.emulators().optString(j));
            JSONArray previous=store.emulators();store.state.put("emulators",next);
            try{store.save();}catch(Exception e){store.state.put("emulators",previous);throw e;}
            ui.setTab("Emulators");return "";
        });
    }
    private void add() {
        ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
        Set<String> saved=new HashSet<>();
        for(int i=0;i<store.emulators().length();i++)saved.add(store.emulators().optString(i));
        for(Emulation.App app:Emulation.installedApps(ui))if(!saved.contains(app.pkg)){names.add(app.name);packages.add(app.pkg);}
        if(names.isEmpty()){ui.showError("No more installed apps to add.");return;}
        new AlertDialog.Builder(ui).setTitle("Choose emulator")
                .setAdapter(AppIcons.adapter(ui,names,packages,MainActivity.WHITE),(dialog,index)->ui.work("Adding emulator",()->{
                    JSONArray previous=new JSONArray(store.emulators().toString());
                    store.emulators().put(packages.get(index));
                    try{store.save();}catch(Exception e){store.state.put("emulators",previous);throw e;}
                    ui.setTab("Emulators");return "";
                })).setNegativeButton("Cancel",null).show();
    }
}
