package app.modport;

import android.graphics.Color;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONObject;

/** One horizontal row; RecyclerView creates covers only around the visible window. */
final class HorizontalGameShelf extends RecyclerView {
    static final class Item {
        final String id,name,pkg,subtitle;
        final JSONObject artwork;
        final boolean installed;
        Item(String id,String name,String pkg,String subtitle,JSONObject artwork){
            this(id,name,pkg,subtitle,artwork,false);
        }
        Item(String id,String name,String pkg,String subtitle,JSONObject artwork,boolean installed){
            this.id=id;this.name=name;this.pkg=pkg;this.subtitle=subtitle;this.artwork=artwork;
            this.installed=installed;
        }
    }
    private final MainActivity ui;
    private final boolean covers;
    private final Consumer<Item> selected,activate;
    private final LinearLayoutManager layout;
    private final ShelfAdapter adapter=new ShelfAdapter();
    private final Map<String,Long> stableIds=new HashMap<>();
    private List<Item> items=Collections.emptyList();
    private long nextId;
    private int cursor,pending=-1,cardWidth;
    private String lastSelected="";
    private String itemTagPrefix;
    private Consumer<Item> secondaryAction;
    private boolean touchBrowsing;

    HorizontalGameShelf(MainActivity ui,boolean covers,List<Item> items,Consumer<Item> selected,Consumer<Item> activate){
        super(ui);this.ui=ui;this.covers=covers;this.selected=selected;this.activate=activate;
        itemTagPrefix=covers?"recomp:":"installed:";
        cardWidth=ui.dpSize(covers?166:246);
        layout=new LinearLayoutManager(ui,LinearLayoutManager.HORIZONTAL,false);
        layout.setInitialPrefetchItemCount(2);setLayoutManager(layout);
        setItemAnimator(null);setHasFixedSize(true);setItemViewCacheSize(2);
        setPadding(ui.dpSize(4),ui.dpSize(5),ui.dpSize(4),ui.dpSize(9));setClipToPadding(false);
        setHorizontalScrollBarEnabled(true);setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        adapter.setHasStableIds(true);setAdapter(adapter);replace(items);
        addOnScrollListener(new OnScrollListener(){
            @Override public void onScrolled(RecyclerView view,int dx,int dy){finishPendingFocus();}
            @Override public void onScrollStateChanged(RecyclerView view,int state){
                finishPendingFocus();
                if(state==SCROLL_STATE_DRAGGING)touchBrowsing=true;
                if(state==SCROLL_STATE_IDLE&&touchBrowsing){
                    touchBrowsing=false;
                    int index=layout.findFirstCompletelyVisibleItemPosition();
                    if(index<0)index=layout.findFirstVisibleItemPosition();
                    if(index>=0)focusIndex(index);
                }
            }
        });
        addOnChildAttachStateChangeListener(new OnChildAttachStateChangeListener(){
            public void onChildViewAttachedToWindow(View view){post(()->finishPendingFocus());}
            public void onChildViewDetachedFromWindow(View view){}
        });
    }
    void replace(List<Item> next){
        if(isComputingLayout()){post(()->replace(next));return;}
        boolean same=next.size()==items.size();
        if(same)for(int i=0;i<next.size();i++)if(!sameContent(next.get(i),items.get(i))){same=false;break;}
        if(same)return;
        String focused=items.isEmpty()?"":items.get(Math.min(cursor,items.size()-1)).id;
        List<Item> previous=items;List<Item> copy=new ArrayList<>(next);
        DiffUtil.DiffResult difference=DiffUtil.calculateDiff(new DiffUtil.Callback(){
            public int getOldListSize(){return previous.size();}
            public int getNewListSize(){return copy.size();}
            public boolean areItemsTheSame(int a,int b){return previous.get(a).id.equals(copy.get(b).id);}
            public boolean areContentsTheSame(int a,int b){return sameContent(previous.get(a),copy.get(b));}
        });
        items=copy;for(Item item:items)stableIds.computeIfAbsent(item.id,key->nextId++);
        cursor=Math.min(cursor,Math.max(0,items.size()-1));
        int retained=positionOf(focused);if(retained>=0)cursor=retained;
        pending=-1;difference.dispatchUpdatesTo(adapter);emitSelection();
    }
    int itemCount(){return items.size();}
    private boolean sameContent(Item a,Item b){
        return a.id.equals(b.id)&&a.name.equals(b.name)&&a.pkg.equals(b.pkg)&&a.subtitle.equals(b.subtitle)&&a.installed==b.installed;
    }
    void setItemTagPrefix(String prefix){itemTagPrefix=prefix;}
    void setSecondaryAction(Consumer<Item> action){secondaryAction=action;}
    Bundle saveSession(){
        Bundle state=new Bundle();state.putParcelable("layout",layout.onSaveInstanceState());
        state.putInt("cursor",cursor);state.putBoolean("focused",hasFocus());
        if(!items.isEmpty())state.putString("selected",items.get(Math.min(cursor,items.size()-1)).id);
        return state;
    }
    void restoreSession(Bundle state){
        if(state==null||items.isEmpty())return;
        int index=positionOf(state.getString("selected",""));
        cursor=index>=0?index:Math.max(0,Math.min(items.size()-1,state.getInt("cursor",0)));
        if(state.getParcelable("layout")!=null)layout.onRestoreInstanceState(state.getParcelable("layout"));
        if(state.getBoolean("focused")){pending=cursor;post(this::finishPendingFocus);}
        emitSelection();
    }
    int positionOf(String id){for(int i=0;i<items.size();i++)if(items.get(i).id.equals(id))return i;return -1;}
    int selectedIndex(){return cursor;}
    void focusIndex(int position){
        if(items.isEmpty())return;
        touchBrowsing=false;
        cursor=Math.max(0,Math.min(items.size()-1,position));pending=cursor;
        emitSelection();
        ViewHolder holder=findViewHolderForAdapterPosition(cursor);
        if(holder!=null){pending=-1;holder.itemView.requestFocus();}
        else {smoothScrollToPosition(cursor);post(()->finishPendingFocus());}
    }
    private void finishPendingFocus(){
        if(pending<0)return;
        ViewHolder holder=findViewHolderForAdapterPosition(pending);
        if(holder!=null){pending=-1;holder.itemView.requestFocus();}
    }
    private void emitSelection(){
        if(items.isEmpty())return;Item item=items.get(cursor);
        if(!item.id.equals(lastSelected)){lastSelected=item.id;if(selected!=null)selected.accept(item);}
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        if(!covers){
            int inset=Math.max(ui.dpSize(4),(w-items.size()*(cardWidth+ui.dpSize(10)))/2);
            setPadding(inset,ui.dpSize(5),inset,ui.dpSize(9));return;
        }
        if(!covers||h<=0)return;
        int maximum=Math.min(ui.dpSize(420),Math.max(ui.dpSize(108),w-ui.dpSize(24)));
        int width=Math.min(maximum,Math.max(ui.dpSize(148),Math.round((h-ui.dpSize(31))*2f/3f)+ui.dpSize(16)));
        if(width!=cardWidth){cardWidth=width;post(()->{if(!isComputingLayout())adapter.notifyDataSetChanged();});}
    }
    private void paint(View tile,boolean focus){
        android.graphics.drawable.GradientDrawable background=ui.rounded(covers?Color.TRANSPARENT:MainActivity.SURFACE,12);
        if(focus)background.setStroke(ui.dpSize(2),MainActivity.ORANGE);
        tile.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ff7e3a),
                background,ui.rounded(Color.WHITE,12)));
    }
    private final class Card extends ViewHolder {
        final LinearLayout tile;
        final ImageView image;
        final LinearLayout identity;
        final TextView title,subtitle;
        Card(){
            super(ui.column());tile=(LinearLayout)itemView;tile.setGravity(Gravity.CENTER);
            tile.setPadding(ui.dpSize(8),ui.dpSize(covers?7:18),ui.dpSize(8),ui.dpSize(10));
            image=covers?new CoverView(ui):new ImageView(ui);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(image,new LinearLayout.LayoutParams(covers?-1:ui.dpSize(76),covers?0:ui.dpSize(76),covers?1:0));
            if(covers){
                identity=null;title=null;subtitle=null;
            }else{
                identity=AppIcons.row(ui,"","",22,MainActivity.INK);
                title=(TextView)identity.getChildAt(1);title.setMaxLines(2);title.setMinLines(2);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                identity.removeViewAt(0);title.setGravity(Gravity.CENTER);identity.setPadding(0,ui.dpSize(12),0,0);
                tile.addView(identity,new LinearLayout.LayoutParams(-1,-2));
                subtitle=ui.text("",11,MainActivity.MUTED);subtitle.setSingleLine(true);
                subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(subtitle);
            }
            tile.setFocusable(true);tile.setFocusableInTouchMode(true);tile.setClickable(true);tile.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            tile.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                    super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
                }
            });
            tile.setOnClickListener(v->{int index=getBindingAdapterPosition();if(index>=0&&!ui.isWorking()){cursor=index;emitSelection();activate.accept(items.get(index));}});
            tile.setOnLongClickListener(v->{
                int index=getBindingAdapterPosition();
                if(index<0||secondaryAction==null||ui.isWorking())return false;
                secondaryAction.accept(items.get(index));return true;
            });
            tile.setOnFocusChangeListener((v,focus)->{
                paint(tile,focus);int index=getBindingAdapterPosition();
                if(focus&&index>=0){cursor=index;emitSelection();}
            });
            tile.setOnKeyListener((v,key,event)->{
                if(key==KeyEvent.KEYCODE_BUTTON_Y&&secondaryAction!=null){
                    if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)tile.performLongClick();
                    return true;
                }
                if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
                if(event.getAction()==KeyEvent.ACTION_DOWN)focusIndex(cursor+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1));
                return true;
            });
        }
    }
    private final class ShelfAdapter extends Adapter<Card>{
        public int getItemCount(){return items.size();}
        @Override public long getItemId(int position){return stableIds.get(items.get(position).id);}
        public Card onCreateViewHolder(ViewGroup parent,int type){return new Card();}
        public void onBindViewHolder(Card card,int position){
            Item item=items.get(position);
            LayoutParams size=new LayoutParams(cardWidth,covers?LayoutParams.MATCH_PARENT:ui.dpSize(202));
            size.setMargins(0,0,ui.dpSize(10),0);card.tile.setLayoutParams(size);
            card.tile.setTag(itemTagPrefix+item.id);
            if(!covers){
                card.title.setText(item.name);card.subtitle.setText(item.subtitle);
                card.subtitle.setVisibility(item.subtitle.isEmpty()?View.GONE:View.VISIBLE);
            }
            card.tile.setContentDescription((covers?"":"Open ")+item.name+(item.subtitle.isEmpty()?"":", "+item.subtitle)+
                    (covers&&item.installed?", installed":"")+(covers?", details":""));
            if("emulator:".equals(itemTagPrefix)&&"Not installed".equals(item.subtitle))
                card.tile.setContentDescription(item.name+", not installed. Manage shortcut");
            card.tile.setLongClickable(secondaryAction!=null);
            if(covers){
                Artwork.bind(card.image,item.artwork,"cover");
                ((CoverView)card.image).setInstalled(item.installed);
            }else{
                card.image.setImageDrawable(null);
                try{card.image.setImageDrawable(ui.getPackageManager().getApplicationIcon(item.pkg));}
                catch(Exception unavailable){card.image.setImageResource(R.drawable.ic_statix);}
            }
            paint(card.tile,card.tile.hasFocus());
        }
    }
}
