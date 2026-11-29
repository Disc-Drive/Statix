package app.modport;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.NumberFormat;
import java.util.*;

/** Full-screen, build-aware game details. Every rendered field follows the selected build. */
final class RecompDetails {
    interface FavoriteState {
        boolean isFavorite();
        void toggle();
    }

    private final MainActivity ui;
    private final RecompDownloads downloads;
    private final RecompLibrary.Game game;
    private final FavoriteState favoriteState;
    private final Set<String> installedPackages;
    private final String sort;
    private JSONObject selectedBuild;
    private Dialog dialog;
    private LinearLayout body;
    private TextView favoriteButton;
    private ImageView backdrop;

    RecompDetails(MainActivity ui,RecompDownloads downloads,RecompLibrary.Game game,
                  FavoriteState favoriteState,Set<String> installedPackages,String sort) {
        this.ui=ui;this.downloads=downloads;this.game=game;
        this.favoriteState=favoriteState;this.installedPackages=installedPackages;this.sort=sort;
        selectedBuild=preferredBuild();
    }

    void show() {
        dialog=new Dialog(ui);
        LinearLayout root=ui.column();root.setBackgroundColor(MainActivity.PAPER);
        LinearLayout toolbar=ui.row();toolbar.setPadding(ui.dpSize(18),ui.dpSize(7),ui.dpSize(14),ui.dpSize(4));
        TextView back=ui.heading("‹",32,MainActivity.INK);back.setGravity(Gravity.CENTER);
        back.setFocusable(true);
        focusControl(back);
        back.setContentDescription("Back to library");
        toolbar.addView(back,new LinearLayout.LayoutParams(ui.dpSize(44),ui.dpSize(46)));
        toolbar.addView(ui.text("",10,MainActivity.MUTED),new LinearLayout.LayoutParams(0,-2,1));
        favoriteButton=ui.heading(favoriteState.isFavorite()?"♥":"♡",28,MainActivity.ORANGE);
        favoriteButton.setGravity(Gravity.CENTER);favoriteButton.setFocusable(true);favoriteButton.setClickable(true);
        favoriteButton.setContentDescription("Toggle favorite");
        focusControl(favoriteButton);
        toolbar.addView(favoriteButton,new LinearLayout.LayoutParams(ui.dpSize(48),ui.dpSize(46)));
        root.addView(toolbar);
        ScrollView scroll=new ScrollView(ui);scroll.setFillViewport(false);
        body=ui.column();body.setPadding(ui.dpSize(22),ui.dpSize(7),ui.dpSize(22),ui.dpSize(28));
        scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        back.setOnClickListener(v->dialog.dismiss());
        favoriteButton.setOnClickListener(v->{
            favoriteState.toggle();favoriteButton.setText(favoriteState.isFavorite()?"♥":"♡");
        });
        renderBuild();
        FrameLayout frame=new FrameLayout(ui);frame.setBackgroundColor(MainActivity.PAPER);
        backdrop=new ImageView(ui);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View dim=new View(ui);dim.setBackgroundColor(ui.isLightAppearance()?
                android.graphics.Color.argb(235,231,234,229):android.graphics.Color.argb(218,12,16,25));
        frame.addView(dim,new FrameLayout.LayoutParams(-1,-1));
        root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        frame.addView(root,new FrameLayout.LayoutParams(-1,-1));updateBackdrop();
        dialog.setContentView(frame);
        dialog.setOnKeyListener((d,key,event)->{
            if(key==KeyEvent.KEYCODE_BACK&&event.getAction()==KeyEvent.ACTION_UP){dialog.dismiss();return true;}
            return false;
        });
        dialog.show();
        if(dialog.getWindow()!=null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(-1,-1);
        }
    }

    private JSONObject preferredBuild() {
        for(JSONObject build:game.builds)
            if(installedPackages.contains(build.optString("package")))return build;
        return game.entry;
    }

    private void renderBuild() {
        body.removeAllViews();
        updateBackdrop();
        int width=(int)(ui.getResources().getDisplayMetrics().widthPixels/ui.getResources().getDisplayMetrics().density);
        boolean wide=width>=720;
        LinearLayout intro=wide?ui.row():ui.column();intro.setGravity(Gravity.TOP);body.addView(intro);
        ImageView cover=new ImageView(ui);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(ui.rounded(MainActivity.LINE,12));cover.setClipToOutline(true);
        int coverW=wide?ui.dpSize(210):-1,coverH=ui.dpSize(wide?280:260);
        LinearLayout.LayoutParams coverParams=wide?new LinearLayout.LayoutParams(coverW,coverH):
                new LinearLayout.LayoutParams(-1,coverH);
        if(wide)coverParams.setMargins(0,0,ui.dpSize(24),0);
        intro.addView(cover,coverParams);Artwork.bind(cover,selectedBuild,"cover");

        LinearLayout identity=ui.column();
        if(wide)intro.addView(identity,new LinearLayout.LayoutParams(0,-2,1));else intro.addView(identity);
        String logoSource=Artwork.source(selectedBuild,"logo");
        if(!logoSource.isEmpty()) {
            ImageView logo=new ImageView(ui);logo.setScaleType(ImageView.ScaleType.FIT_START);
            if(ui.isLightAppearance()){logo.setBackground(ui.rounded(MainActivity.NAVY,10));logo.setPadding(ui.dpSize(6),ui.dpSize(6),ui.dpSize(6),ui.dpSize(6));}
            identity.addView(logo,new LinearLayout.LayoutParams(-1,ui.dpSize(78)));
            Artwork.bind(logo,selectedBuild,"logo");
        }
        LinearLayout appIdentity=AppIcons.row(ui,game.name,selectedBuild.optString("package"),22,MainActivity.INK);
        identity.addView(appIdentity);
        identity.addView(ui.text("Original game: "+game.name,12,MainActivity.MUTED));

        LinearLayout pills=ui.row();pills.setPadding(0,ui.dpSize(6),0,ui.dpSize(7));identity.addView(pills);
        tag(pills,selectedBuild.optString("platform"));tag(pills,selectedBuild.optString("type"));
        addBuildSelector(identity);
        addActions(identity);
        for(int i=0;i<identity.getChildCount();i++){
            View child=identity.getChildAt(i);if(!(child instanceof Button))continue;
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,ui.dpSize(46));
            size.setMargins(0,ui.dpSize(5),0,ui.dpSize(5));child.setLayoutParams(size);
            child.setBackground(ui.rounded(MainActivity.ORANGE,24));
            child.setOnFocusChangeListener((view,focused)->{
                android.graphics.drawable.GradientDrawable shape=ui.rounded(MainActivity.ORANGE,24);
                if(focused)shape.setStroke(ui.dpSize(2),MainActivity.NAVY);view.setBackground(shape);
            });
        }
        TextView description=ui.text(selectedBuild.optString("description",""),14,MainActivity.INK);
        description.setPadding(0,ui.dpSize(10),0,ui.dpSize(12));identity.addView(description);

        addRequirements();
        addGameFiles();
        addProject();
    }
    private void updateBackdrop(){
        if(backdrop==null)return;
        if(Artwork.source(selectedBuild,"hero").isEmpty())backdrop.setImageDrawable(null);
        else Artwork.bind(backdrop,selectedBuild,"hero");
    }
    private void focusControl(TextView control){
        control.setBackground(ui.rounded(MainActivity.SURFACE,24));
        control.setOnFocusChangeListener((view,focused)->{
            android.graphics.drawable.GradientDrawable shape=ui.rounded(MainActivity.SURFACE,24);
            if(focused)shape.setStroke(ui.dpSize(2),MainActivity.ORANGE);view.setBackground(shape);
        });
    }

    private void addBuildSelector(LinearLayout parent) {
        if(game.builds.size()<2) {
            parent.addView(ui.text("Build · "+selectedBuild.optString("version","latest"),12,MainActivity.MUTED));
            return;
        }
        TextView choose=ui.text("Build · "+buildLabel(selectedBuild)+"  ▾",13,MainActivity.INK);
        choose.setPadding(ui.dpSize(12),ui.dpSize(10),ui.dpSize(12),ui.dpSize(10));
        choose.setBackground(ui.rounded(MainActivity.SURFACE,10));choose.setFocusable(true);choose.setClickable(true);
        choose.setContentDescription("Select build. Current "+buildLabel(selectedBuild));
        parent.addView(choose);
        choose.setOnClickListener(v->{
            String[] labels=new String[game.builds.size()];int selected=0;
            for(int i=0;i<labels.length;i++) {
                JSONObject build=game.builds.get(i);labels[i]=buildLabel(build);
                if(build==selectedBuild)selected=i;
            }
            new AlertDialog.Builder(ui).setTitle("Choose build")
                    .setSingleChoiceItems(labels,selected,(selection,which)->{
                        selectedBuild=game.builds.get(which);selection.dismiss();renderBuild();
                    }).setNegativeButton("Cancel",null).show();
        });
    }

    private String buildLabel(JSONObject build) {
        String version=build.optString("version","Build");
        String platform=build.optString("platform","");
        String type=build.optString("type","");
        String suffix=type.isEmpty()?platform:type;
        return version+(suffix.isEmpty()?"":" · "+suffix);
    }

    private void addActions(LinearLayout parent) {
        String packageName=selectedBuild.optString("package");
        boolean installed=installedPackages.contains(packageName);
        String compatibility=RecompBrowse.compatibility(selectedBuild,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
        JSONObject existing=downloads.existing(selectedBuild);
        if(existing!=null) {
            parent.addView(ui.button("In Downloads · open downloads",true,()->{
                dialog.dismiss();ui.navigate("Downloads");
            }));
        } else if(!"Not compatible".equals(compatibility)) {
            String label=(installed?"Reinstall":"Install")+" · "+size(selectedBuild.optLong("size",-1));
            parent.addView(ui.button(label,true,()->{
                JSONObject exactRecord=selectedBuild;
                dialog.dismiss();
                ui.work("Starting download",()->{
                    downloads.enqueue(exactRecord);ui.setTab("Downloads");return "Download started";
                });
            }));
        } else parent.addView(ui.text("This build does not meet the device requirements.",12,MainActivity.MUTED));

        if(installed)parent.addView(ui.button("Open installed build",false,()->{
            try {
                Intent launch=ui.getPackageManager().getLaunchIntentForPackage(packageName);
                if(launch==null){ui.showError("The installed build has no launch activity.");return;}
                ui.startActivity(launch);
            }catch(Exception error){ui.showError("Could not open this build: "+error.getMessage());}
        }));
    }

    private void addRequirements() {
        LinearLayout section=section("Requirements");
        String compatibility=RecompBrowse.compatibility(selectedBuild,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS);
        section.addView(ui.text("Device check: "+compatibility+
                " · Android and CPU architecture only; not a performance rating.",13,compatibilityColor(compatibility)));
        JSONObject requirements=selectedBuild.optJSONObject("requirements");
        if(requirements==null) {
            section.addView(ui.text("No device requirements supplied by this project.",13,MainActivity.MUTED));return;
        }
        if(requirements.optInt("min_sdk")>0)
            section.addView(ui.text("Android "+requirements.optInt("min_sdk")+" or later",13,MainActivity.INK));
        JSONArray abi=requirements.optJSONArray("abi");
        if(abi!=null&&abi.length()>0) {
            ArrayList<String> values=new ArrayList<>();
            for(int i=0;i<abi.length();i++)values.add(abi.optString(i));
            section.addView(ui.text("Architecture: "+android.text.TextUtils.join(", ",values),13,MainActivity.INK));
        }
        String extra=requirements.optString("description","");
        if(!extra.isEmpty())section.addView(ui.text(extra,13,MainActivity.MUTED));
    }

    private void addGameFiles() {
        JSONArray assets=selectedBuild.optJSONArray("assets");
        if(assets==null||assets.length()==0)return;
        LinearLayout section=section("Game files");
        section.addView(ui.text("This port requires an original game copy. Modport does not include game data.",13,MainActivity.MUTED));
        for(int i=0;i<Math.min(assets.length(),12);i++) {
            JSONObject asset=assets.optJSONObject(i);if(asset==null)continue;
            String label=asset.optString("label",asset.optString("id","Game data"));
            String instructions=asset.optString("instructions_md","");
            section.addView(ui.text(label+(instructions.isEmpty()?"":"\n"+instructions),13,MainActivity.INK));
        }
    }

    private void addProject() {
        LinearLayout section=section("Project");
        NumberFormat numbers=NumberFormat.getIntegerInstance();
        long downloadsCount=selectedBuild.optLong("downloads",-1);
        if(downloadsCount>=0)section.addView(ui.text(numbers.format(downloadsCount)+
                (downloadsCount==1?" download":" downloads"),12,MainActivity.MUTED));
        double rating=selectedBuild.optDouble("rating",-1);int ratingCount=selectedBuild.optInt("ratingCount");
        if(rating>=0&&rating<=5&&ratingCount>0)
            section.addView(ui.text(String.format(Locale.getDefault(),"%.1f / 5 · %s %s",rating,
                    numbers.format(ratingCount),ratingCount==1?"rating":"ratings"),12,MainActivity.MUTED));
        String stats=RecompBrowse.stats(selectedBuild,"Recently updated");
        if(!stats.isEmpty()&&!stats.equals("Update date unavailable"))section.addView(ui.text(stats,12,MainActivity.MUTED));
        String repo=selectedBuild.optString("repo","");
        if(!repo.isEmpty())section.addView(ui.text(repo,13,MainActivity.INK));
        section.addView(ui.button("Project page",false,()->openProject(repo)));
    }

    private LinearLayout section(String title) {
        LinearLayout box=ui.column();box.setPadding(ui.dpSize(16),ui.dpSize(14),ui.dpSize(16),ui.dpSize(14));
        box.setBackground(ui.rounded(MainActivity.SURFACE,14));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.setMargins(0,ui.dpSize(10),0,ui.dpSize(3));body.addView(box,params);
        box.addView(ui.heading(title,17,MainActivity.INK));return box;
    }
    private void tag(LinearLayout parent,String label) {
        if(label==null||label.trim().isEmpty())return;
        TextView pill=ui.text(label,10,MainActivity.INK);
        pill.setPadding(ui.dpSize(9),ui.dpSize(3),ui.dpSize(9),ui.dpSize(3));
        pill.setBackground(ui.rounded(MainActivity.LINE,16));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
        params.setMargins(0,0,ui.dpSize(6),0);parent.addView(pill,params);
    }
    private int compatibilityColor(String value) {
        if("Meets requirements".equals(value))return MainActivity.LIME;
        if("Not compatible".equals(value))return MainActivity.ORANGE;return MainActivity.MUTED;
    }
    private void openProject(String repo) {
        if(repo==null||repo.trim().isEmpty()){ui.showError("Project link is not available.");return;}
        try {
            String url=repo.startsWith("http://")||repo.startsWith("https://")?repo:"https://github.com/"+repo;
            ui.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));
        }catch(ActivityNotFoundException error){ui.showError("No browser installed");}
    }
    private static String size(long bytes) {
        return bytes<0?"Size unknown":String.format(Locale.ROOT,"%.1f MiB",bytes/(1024.0*1024.0));
    }
}
