package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.ItemRequirement;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.network.QuestAdminNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminData;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditRequest;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.util.*;

/** Shared item picker and draft editor. The server validates every submitted item. */
public final class QuestItemEditor extends Screen {
    private static final int INK=0xff403d45, CREAM=0xfffff8dc, RED=0xffe55a39, ROW=0xffe8dfc1, GOLD=0xfff7dc89;
    private final QuestAdminScreen parent;
    private final QuestDefinition quest;
    private final boolean rewards;
    private final List<ItemRequirement> draft=new ArrayList<>();
    private record Entry(String id,String name) {}
    private List<Entry> catalog=List.of(), filtered=List.of();
    private TextFieldWidget search, amount;
    private int x,y,w,h, rows, leftScroll,rightScroll, selected=-1;
    private String chosen="", status="Select an item, enter quantity, then Add / Update.";
    private boolean locked, pending, dirty, discard;
    private long sent;
    public QuestItemEditor(QuestAdminScreen parent, QuestDefinition quest, boolean rewards) {
        super(Text.literal(rewards?"Edit Rewards":"Edit Items"));
        this.parent=parent; this.quest=quest; this.rewards=rewards; locked=quest.enabled;
        if (rewards) {
            if (quest.rewardCommands!=null) for(String raw:quest.rewardCommands) {
                if(!QuestAdminNetworking.isSimpleItemReward(raw)){locked=true;status="Custom rewards: edit quests.json instead.";continue;}
                String[] p=raw.trim().replaceFirst("^/", "").split("\\s+");
                draft.add(new ItemRequirement(Identifier.tryParse(p[2]).toString(),p.length==4?Integer.parseInt(p[3]):1));
            }
        } else if(quest.itemRequirements!=null) for(ItemRequirement r:quest.itemRequirements) if(r!=null) draft.add(new ItemRequirement(r.itemId,r.amount));
        if(quest.enabled) status="Disable the quest before editing.";
    }
    @Override protected void init(){
        String oldSearch=search==null?"":search.getText(), oldAmount=amount==null?"1":amount.getText();
        w=Math.min(460,width-12); h=Math.min(320,height-12); x=(width-w)/2; y=(height-h)/2;
        rows=Math.max(1,(h-145)/22);
        if(catalog.isEmpty()) catalog=Registries.ITEM.getIds().stream().filter(id->Registries.ITEM.get(id)!=Items.AIR).map(id->new Entry(id.toString(),Registries.ITEM.get(id).getDefaultStack().getName().getString())).sorted(Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id)).toList();
        search=new TextFieldWidget(textRenderer,x+10,y+43,w/2-18,18,Text.literal("Search items"));
        search.setMaxLength(96);search.setText(oldSearch);search.setChangedListener(v->filter());addDrawableChild(search);
        amount=new TextFieldWidget(textRenderer,x+10,y+h-63,65,18,Text.literal("Quantity"));
        amount.setMaxLength(4);amount.setTextPredicate(v->v.matches("[0-9]{0,4}"));amount.setText(oldAmount);addDrawableChild(amount);filter();
    }
    private void filter(){String q=search.getText().toLowerCase(Locale.ROOT);filtered=catalog.stream().filter(e->e.id.toLowerCase(Locale.ROOT).contains(q)||e.name.toLowerCase(Locale.ROOT).contains(q)).toList();leftScroll=0;}
    private void txt(DrawContext c,String t,int a,int b,int color){c.drawText(textRenderer,t,a,b,color,false);}
    private String trim(String t,int max){return textRenderer.trimToWidth(t,Math.max(0,max));}
    private void button(DrawContext c,String t,int a,int b,int bw,boolean enabled){QuestUiStyle.button(c,textRenderer,t,a,b,bw,20,t.equals("REMOVE")?0xfff4a59b:t.equals("SAVE")?0xff85c36c:GOLD,enabled);}
    private boolean hit(double mx,double my,int a,int b,int bw,int bh){return mx>=a&&mx<a+bw&&my>=b&&my<b+bh;}
    private boolean editable(){return !locked&&!pending;}
    @Override public void renderBackground(DrawContext c,int mx,int my,float delta){}
    @Override public void render(DrawContext c,int mx,int my,float delta){
        c.fill(x,y,x+w,y+h,INK);c.fill(x+2,y+2,x+w-2,y+h-2,CREAM);c.fill(x+4,y+4,x+w-4,y+27,RED);
        txt(c,rewards?"EDIT QUEST REWARDS":"EDIT ITEM REQUIREMENTS",x+10,y+11,0xffffffff);
        txt(c,"Search item name or ID",x+10,y+32,INK);txt(c,"Selected items ("+draft.size()+"/16)",x+w/2+5,y+32,INK);
        int split=x+w/2, top=y+65;
        for(int i=0;i<rows;i++){
            int a=leftScroll+i,b=rightScroll+i,yy=top+i*22;
            if(a<filtered.size()){Entry e=filtered.get(a);c.fill(x+8,yy,split-4,yy+21,e.id.equals(chosen)?GOLD:ROW);icon(c,e.id,x+10,yy+2);txt(c,trim(e.name,w/2-38),x+29,yy+2,INK);txt(c,trim(e.id,w/2-38),x+29,yy+12,INK);}
            if(b<draft.size()){ItemRequirement r=draft.get(b);c.fill(split+3,yy,x+w-8,yy+21,b==selected?GOLD:ROW);icon(c,r.itemId,split+5,yy+2);txt(c,trim(QuestUiStyle.itemName(r.itemId),w/2-36),split+24,yy+2,INK);txt(c,"x"+r.amount,split+24,yy+12,INK);}
        }
        txt(c,trim(chosen.isEmpty()?"No item selected":chosen,w-20),x+10,y+h-76,INK);
        button(c,"ADD / UPDATE",x+80,y+h-64,100,editable());button(c,"REMOVE",x+184,y+h-64,65,editable()&&selected>=0);
        txt(c,trim(status,w-20),x+10,y+h-40,INK);
        button(c,discard?"DISCARD":"BACK",x+10,y+h-25,90,!pending);button(c,"SAVE",x+w-90,y+h-25,80,editable()&&dirty);
        search.render(c,mx,my,delta);amount.render(c,mx,my,delta);
    }
    private void icon(DrawContext c,String id,int a,int b){Identifier key=Identifier.tryParse(id);if(key!=null&&Registries.ITEM.containsId(key))c.drawItem(new ItemStack(Registries.ITEM.get(key)),a,b);}
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button!=0)return super.mouseClicked(mx,my,button);
        int top=y+65,split=x+w/2;
        if(hit(mx,my,x+8,top,w/2-12,rows*22)){int i=leftScroll+(int)(my-top)/22;if(i<filtered.size()){chosen=filtered.get(i).id;selected=-1;discard=false;}return true;}
        if(hit(mx,my,split+3,top,w/2-11,rows*22)){int i=rightScroll+(int)(my-top)/22;if(i<draft.size()){selected=i;chosen=draft.get(i).itemId;amount.setText(Integer.toString(draft.get(i).amount));discard=false;}return true;}
        if(hit(mx,my,x+80,y+h-64,100,20)){if(editable())add();return true;}
        if(hit(mx,my,x+184,y+h-64,65,20)){if(editable()&&selected>=0){draft.remove(selected);selected=-1;dirty=true;discard=false;rightScroll=Math.min(rightScroll,Math.max(0,draft.size()-rows));}return true;}
        if(hit(mx,my,x+10,y+h-25,90,20)){close();return true;}
        if(hit(mx,my,x+w-90,y+h-25,80,20)){if(editable()&&dirty)save();return true;}
        return super.mouseClicked(mx,my,button);
    }
    private void add(){try{int n=Integer.parseInt(amount.getText());if(chosen.isEmpty()||n<1||n>9999)throw new IllegalArgumentException();int i=selected;for(int j=0;j<draft.size();j++)if(draft.get(j).itemId.equals(chosen)){if(i>=0&&i!=j){status="Duplicate item.";return;}i=j;}if(i<0&&draft.size()>=16){status="Maximum 16 items.";return;}ItemRequirement r=new ItemRequirement(chosen,n);if(i<0){draft.add(r);selected=draft.size()-1;}else{draft.set(i,r);selected=i;}dirty=true;discard=false;rightScroll=Math.max(0,selected-rows+1);status="Draft updated.";}catch(RuntimeException e){status="Choose an item and quantity 1-9999.";}}
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){int step=vertical>0?-1:1;if(mx<x+w/2)leftScroll=Math.max(0,Math.min(Math.max(0,filtered.size()-rows),leftScroll+step));else rightScroll=Math.max(0,Math.min(Math.max(0,draft.size()-rows),rightScroll+step));return true;}
    private void save(){if(!ClientPlayNetworking.canSend(QuestAdminNetworking.AdminEditPayload.ID)){status="Admin networking unavailable.";return;}AdminEditRequest r=new AdminEditRequest(rewards?"save_rewards":"save_items",quest.id,quest.period,QuestAdminNetworking.revision(quest),null,null,List.copyOf(draft));if(!QuestAdminNetworking.fitsEditPacket(r)){status="Item list too large.";return;}pending=true;sent=System.nanoTime();status="Saving...";ClientPlayNetworking.send(QuestAdminNetworking.editPayload(r));}
    public void applyAdminData(AdminData data){parent.applyAdminData(data);if(pending&&data.success()&&quest.id.equals(data.selectedQuestId())&&(rewards?"Quest rewards saved.":"Quest items saved.").equals(data.message())){pending=false;dirty=false;if(client!=null)client.setScreen(parent);return;}pending=false;locked=true;status=data.message()==null?"Refresh required.":data.message();}
    @Override public void tick(){if(pending&&System.nanoTime()-sent>5_000_000_000L){pending=false;locked=true;parent.requireRefresh();status="Save timed out. Return and refresh.";}}
    @Override public void close(){if(pending)return;if(dirty&&!discard){discard=true;status="Unsaved changes. Press Discard to leave.";return;}if(client!=null)client.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
}
