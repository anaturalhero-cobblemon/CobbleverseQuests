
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
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import java.util.*;

public final class QuestItemEditor extends Screen {
    private static final int INK=0xff403d45;
    private static final int CREAM=0xfffff8dc;
    private static final int ROW=0xffe8dfc1;
    private static final int GOLD=0xfff7dc89;
    private static final int BLUE=0xff527c91;
    private static final int LIGHT_BLUE=0xffa6c8d6;
    private static final int INNER_BLUE=0xffc5e5f3;
    private static final int GREEN=0xff85c36c;
    private static final int RED=0xfff4a59b;
    private static final int GRAY=0xffd5d8d4;
    private static final int WHITE=0xffffffff;

    private final QuestAdminScreen parent;
    private final QuestDefinition quest;
    private final boolean rewards;
    private final List<ItemRequirement> draft=new ArrayList<>();

    private record Entry(String id,String name) {}

    private List<Entry> catalog=List.of();
    private List<Entry> filtered=List.of();

    private TextFieldWidget search,amount;

    private int x,y,w,h,rows;
    private int leftScroll,rightScroll,selected=-1;
    private int listTop,listWidth,listHeight;
    private int leftX,rightX,quantityY,footerY;

    private String chosen="";
    private String status="Select an item and enter a quantity.";

    private boolean locked,pending,dirty,discard;
    private long sent;

    public QuestItemEditor(
        QuestAdminScreen parent,
        QuestDefinition quest,
        boolean rewards
    ){
        super(Text.literal(rewards?"Edit Rewards":"Edit Items"));

        this.parent=parent;
        this.quest=quest;
        this.rewards=rewards;
        locked=quest.enabled;

        if(rewards){
            if(quest.rewardCommands!=null){
                for(String raw:quest.rewardCommands){
                    if(!QuestAdminNetworking.isSimpleItemReward(raw)){
                        locked=true;
                        status="Custom rewards: edit quests.json instead.";
                        continue;
                    }

                    String[] p=raw.trim()
                        .replaceFirst("^/","")
                        .split("\\s+");

                    draft.add(new ItemRequirement(
                        Identifier.tryParse(p[2]).toString(),
                        p.length==4?Integer.parseInt(p[3]):1
                    ));
                }
            }
        }else if(quest.itemRequirements!=null){
            for(ItemRequirement r:quest.itemRequirements){
                if(r!=null){
                    draft.add(new ItemRequirement(r.itemId,r.amount));
                }
            }
        }

        if(quest.enabled){
            status="Disable the quest before editing.";
        }
    }

    @Override
    protected void init(){
        String oldSearch=search==null?"":search.getText();
        String oldAmount=amount==null?"1":amount.getText();

        w=Math.min(460,width-12);
        h=Math.min(378,height-12);

        x=(width-w)/2;
        y=(height-h)/2;

        leftX=x+16;
        rightX=x+w/2+4;
        listWidth=w/2-20;
        listTop=y+131;

        quantityY=y+h-72;
        footerY=y+h-32;

        rows=Math.max(1,(h-240)/22);
        listHeight=rows*22+6;

        if(catalog.isEmpty()){
            catalog=Registries.ITEM.getIds().stream()
                .filter(id->Registries.ITEM.get(id)!=Items.AIR)
                .map(id->new Entry(
                    id.toString(),
                    Registries.ITEM.get(id)
                        .getDefaultStack().getName().getString()
                ))
                .sorted(
                    Comparator.comparing(
                        Entry::name,
                        String.CASE_INSENSITIVE_ORDER
                    ).thenComparing(Entry::id)
                )
                .toList();
        }

        search=new TextFieldWidget(
            textRenderer,
            x+16,y+91,w-32,20,
            Text.literal("Search items")
        );

        search.setMaxLength(96);
        search.setEditableColor(WHITE);
        search.setText(oldSearch);
        search.setChangedListener(v->filter());
        addDrawableChild(search);

        amount=new TextFieldWidget(
            textRenderer,
            x+42,quantityY,48,20,
            Text.literal("Quantity")
        );

        amount.setMaxLength(4);
        amount.setTextPredicate(v->v.matches("[0-9]{0,4}"));
        amount.setEditableColor(WHITE);
        amount.setText(oldAmount);
        amount.setEditable(editable());
        addDrawableChild(amount);

        filter();

        rightScroll=Math.min(
            rightScroll,
            Math.max(0,draft.size()-rows)
        );
    }

    private void filter(){
        String q=search.getText().toLowerCase(Locale.ROOT);

        filtered=catalog.stream()
            .filter(e->
                e.id.toLowerCase(Locale.ROOT).contains(q)
                || e.name.toLowerCase(Locale.ROOT).contains(q)
            )
            .toList();

        leftScroll=0;
    }

    private boolean editable(){
        return !locked&&!pending;
    }

    private boolean hit(
        double mx,double my,
        int a,int b,int bw,int bh
    ){
        return mx>=a&&mx<a+bw&&my>=b&&my<b+bh;
    }

    private void txt(
        DrawContext c,String t,int a,int b,int color
    ){
        c.drawText(textRenderer,t,a,b,color,false);
    }

    private void bold(
        DrawContext c,String t,int a,int b
    ){
        c.drawText(
            textRenderer,
            Text.literal(t).formatted(Formatting.BOLD),
            a,b,INK,false
        );
    }

    private String fit(String s,int max){
        return QuestUiStyle.fit(
            textRenderer,s,Math.max(0,max)
        );
    }

    private void button(
        DrawContext c,String t,
        int a,int b,int bw,int color,
        boolean enabled,double mx,double my
    ){
        int fill=enabled&&hit(mx,my,a,b,bw,20)
            ? GOLD
            : color;

        QuestUiStyle.button(
            c,textRenderer,t,a,b,bw,20,fill,enabled
        );
    }

    private void listPanel(
        DrawContext c,int a,int total,int scroll
    ){
        QuestUiStyle.borderedPanel(
            c,a,listTop,listWidth,listHeight,
            BLUE,INNER_BLUE,WHITE
        );

        int sx=a+listWidth-9;
        int sy=listTop+3;
        int sh=listHeight-6;

        c.fill(sx,sy,sx+4,sy+sh,GRAY);

        int thumb=total<=rows
            ? sh
            : Math.max(8,sh*rows/total);

        int maxScroll=Math.max(1,total-rows);
        int offset=(sh-thumb)*scroll/maxScroll;

        c.fill(
            sx,sy+offset,sx+4,sy+offset+thumb,
            BLUE
        );
    }

    private void icon(
        DrawContext c,String id,int a,int b
    ){
        Identifier key=Identifier.tryParse(id);

        if(key!=null&&Registries.ITEM.containsId(key)){
            c.drawItem(
                new ItemStack(Registries.ITEM.get(key)),
                a,b
            );
        }
    }

    @Override
    public void renderBackground(
        DrawContext c,int mx,int my,float delta
    ){}

    @Override
    public void render(
        DrawContext c,int mx,int my,float delta
    ){
        c.fill(x,y,x+w,y+h,INK);
        c.fill(x+2,y+2,x+w-2,y+h-2,CREAM);

        QuestUiStyle.header(
            c,textRenderer,
            rewards?"EDIT QUEST REWARDS":"EDIT ITEM REQUIREMENTS",
            x+4,y+4,w-8
        );

        QuestUiStyle.periodBanner(
            c,textRenderer,
            quest.title,quest.period,quest.enabled,
            x+12,y+46,w-24
        );

        bold(c,"SEARCH ITEMS",x+16,y+79);

        bold(c,"AVAILABLE ITEMS",leftX,y+118);

        bold(
            c,
            fit(
                (rewards?"CURRENT REWARDS":"REQUIRED ITEMS")
                +" ("+draft.size()+"/16)",
                listWidth-4
            ),
            rightX,y+118
        );

        listPanel(c,leftX,filtered.size(),leftScroll);
        listPanel(c,rightX,draft.size(),rightScroll);

        List<Text> tooltip=null;

        for(int i=0;i<rows;i++){
            int a=leftScroll+i;
            int b=rightScroll+i;
            int yy=listTop+3+i*22;

            if(a<filtered.size()){
                Entry e=filtered.get(a);

                c.fill(
                    leftX+3,yy,
                    leftX+listWidth-11,yy+21,
                    e.id.equals(chosen)?GOLD:ROW
                );

                icon(c,e.id,leftX+5,yy+2);

                txt(
                    c,fit(e.name,listWidth-40),
                    leftX+24,yy+2,INK
                );

                txt(
                    c,fit(e.id,listWidth-40),
                    leftX+24,yy+12,0xff777777
                );

                if(hit(
                    mx,my,leftX+3,yy,
                    listWidth-14,21
                )){
                    tooltip=List.of(
                        Text.literal(e.name),
                        Text.literal(e.id)
                            .formatted(Formatting.GRAY)
                    );
                }
            }

            if(b<draft.size()){
                ItemRequirement r=draft.get(b);
                String name=QuestUiStyle.itemName(r.itemId);
                String qty="x"+r.amount;

                c.fill(
                    rightX+3,yy,
                    rightX+listWidth-11,yy+21,
                    b==selected?GOLD:ROW
                );

                icon(c,r.itemId,rightX+5,yy+2);

                int qtyWidth=textRenderer.getWidth(qty);

                txt(
                    c,
                    fit(name,listWidth-44-qtyWidth),
                    rightX+24,yy+2,INK
                );

                txt(
                    c,qty,
                    rightX+listWidth-14-qtyWidth,
                    yy+2,INK
                );

                txt(
                    c,fit(r.itemId,listWidth-40),
                    rightX+24,yy+12,0xff777777
                );

                if(hit(
                    mx,my,rightX+3,yy,
                    listWidth-14,21
                )){
                    tooltip=List.of(
                        Text.literal(name+" "+qty),
                        Text.literal(r.itemId)
                            .formatted(Formatting.GRAY)
                    );
                }
            }
        }

        String selectedName=chosen.isEmpty()
            ? "No item selected"
            : QuestUiStyle.itemName(chosen);

        bold(
            c,
            fit("SELECTED: "+selectedName,w-32),
            x+16,quantityY-28
        );

        bold(c,"QUANTITY",x+16,quantityY-13);

        int addX=x+124;
        int actionWidth=(w-148)/2;
        int removeX=addX+actionWidth+8;

        button(
            c,"-",x+16,quantityY,22,
            LIGHT_BLUE,editable(),mx,my
        );

        button(
            c,"+",x+94,quantityY,22,
            LIGHT_BLUE,editable(),mx,my
        );

        button(
            c,"ADD / UPDATE",addX,quantityY,actionWidth,
            GREEN,editable()&&!chosen.isEmpty(),mx,my
        );

        button(
            c,"REMOVE",removeX,quantityY,actionWidth,
            RED,editable()&&selected>=0,mx,my
        );

        txt(
            c,fit(status,w-32),
            x+16,footerY-14,
            locked?0xffb84532:BLUE
        );

        button(
            c,discard?"DISCARD":"BACK",
            x+16,footerY,100,
            discard?RED:LIGHT_BLUE,!pending,mx,my
        );

        button(
            c,"SAVE",x+w-146,footerY,130,
            GREEN,editable()&&dirty,mx,my
        );

        search.render(c,mx,my,delta);

        amount.setEditable(editable());
        amount.render(c,mx,my,delta);

        if(!editable()){
            c.fill(
                x+42,quantityY,
                x+90,quantityY+20,INK
            );

            c.fill(
                x+44,quantityY+2,
                x+88,quantityY+18,GRAY
            );

            txt(
                c,amount.getText(),
                x+47,quantityY+6,INK
            );
        }

        if(tooltip!=null){
            c.drawTooltip(textRenderer,tooltip,mx,my);
        }
    }

    private void adjustAmount(int change){
        if(!editable())return;

        int n=1;

        try{
            n=Integer.parseInt(amount.getText());
        }catch(NumberFormatException ignored){}

        n=Math.max(1,Math.min(9999,n+change));

        amount.setText(Integer.toString(n));
        discard=false;
    }

    @Override
    public boolean mouseClicked(
        double mx,double my,int button
    ){
        if(button!=0){
            return super.mouseClicked(mx,my,button);
        }

        int top=listTop+3;

        if(hit(
            mx,my,leftX+3,top,
            listWidth-14,rows*22
        )){
            int i=leftScroll+(int)(my-top)/22;

            if(i<filtered.size()){
                chosen=filtered.get(i).id;
                selected=-1;
                discard=false;
            }

            return true;
        }

        if(hit(
            mx,my,rightX+3,top,
            listWidth-14,rows*22
        )){
            int i=rightScroll+(int)(my-top)/22;

            if(i<draft.size()){
                selected=i;
                chosen=draft.get(i).itemId;

                amount.setText(
                    Integer.toString(draft.get(i).amount)
                );

                discard=false;
            }

            return true;
        }

        if(hit(mx,my,x+16,quantityY,22,20)){
            adjustAmount(-1);
            return true;
        }

        if(hit(mx,my,x+94,quantityY,22,20)){
            adjustAmount(1);
            return true;
        }

        int addX=x+124;
        int actionWidth=(w-148)/2;
        int removeX=addX+actionWidth+8;

        if(hit(
            mx,my,addX,quantityY,actionWidth,20
        )){
            if(editable()&&!chosen.isEmpty())add();
            return true;
        }

        if(hit(
            mx,my,removeX,quantityY,actionWidth,20
        )){
            if(editable()&&selected>=0){
                draft.remove(selected);

                selected=-1;
                dirty=true;
                discard=false;

                rightScroll=Math.min(
                    rightScroll,
                    Math.max(0,draft.size()-rows)
                );

                status="Item removed from draft.";
            }

            return true;
        }

        if(hit(mx,my,x+16,footerY,100,20)){
            close();
            return true;
        }

        if(hit(mx,my,x+w-146,footerY,130,20)){
            if(editable()&&dirty)save();
            return true;
        }

        return super.mouseClicked(mx,my,button);
    }

    private void add(){
        try{
            int n=Integer.parseInt(amount.getText());

            if(chosen.isEmpty()||n<1||n>9999){
                throw new IllegalArgumentException();
            }

            int i=selected;

            for(int j=0;j<draft.size();j++){
                if(draft.get(j).itemId.equals(chosen)){
                    if(i>=0&&i!=j){
                        status="Duplicate item.";
                        return;
                    }

                    i=j;
                }
            }

            if(i<0&&draft.size()>=16){
                status="Maximum 16 items.";
                return;
            }

            ItemRequirement r=new ItemRequirement(chosen,n);

            if(i<0){
                draft.add(r);
                selected=draft.size()-1;
            }else{
                draft.set(i,r);
                selected=i;
            }

            dirty=true;
            discard=false;

            rightScroll=Math.max(0,selected-rows+1);

            status="Draft updated.";

        }catch(RuntimeException e){
            status="Choose an item and quantity 1-9999.";
        }
    }

    @Override
    public boolean mouseScrolled(
        double mx,double my,
        double horizontal,double vertical
    ){
        if(vertical==0)return false;

        int step=vertical>0?-1:1;

        if(hit(
            mx,my,leftX,listTop,listWidth,listHeight
        )){
            leftScroll=Math.max(
                0,Math.min(
                    Math.max(0,filtered.size()-rows),
                    leftScroll+step
                )
            );

            return true;
        }

        if(hit(
            mx,my,rightX,listTop,listWidth,listHeight
        )){
            rightScroll=Math.max(
                0,Math.min(
                    Math.max(0,draft.size()-rows),
                    rightScroll+step
                )
            );

            return true;
        }

        return super.mouseScrolled(
            mx,my,horizontal,vertical
        );
    }

    private void save(){
        if(!ClientPlayNetworking.canSend(
            QuestAdminNetworking.AdminEditPayload.ID
        )){
            status="Admin networking unavailable.";
            return;
        }

        AdminEditRequest r=new AdminEditRequest(
            rewards?"save_rewards":"save_items",
            quest.id,
            quest.period,
            QuestAdminNetworking.revision(quest),
            null,null,List.copyOf(draft)
        );

        if(!QuestAdminNetworking.fitsEditPacket(r)){
            status="Item list too large.";
            return;
        }

        pending=true;
        sent=System.nanoTime();
        status="Saving...";

        ClientPlayNetworking.send(
            QuestAdminNetworking.editPayload(r)
        );
    }

    public void applyAdminData(AdminData data){
        parent.applyAdminData(data);

        if(
            pending
            &&data.success()
            &&quest.id.equals(data.selectedQuestId())
            &&(rewards
                ?"Quest rewards saved."
                :"Quest items saved."
            ).equals(data.message())
        ){
            pending=false;
            dirty=false;

            if(client!=null)client.setScreen(parent);
            return;
        }

        pending=false;
        locked=true;

        status=data.message()==null
            ?"Refresh required."
            :data.message();
    }

    @Override
    public void tick(){
        if(
            pending
            &&System.nanoTime()-sent>5_000_000_000L
        ){
            pending=false;
            locked=true;

            parent.requireRefresh();

            status="Save timed out. Return and refresh.";
        }
    }

    @Override
    public void close(){
        if(pending)return;

        if(dirty&&!discard){
            discard=true;
            status="Unsaved changes. Press Discard to leave.";
            return;
        }

        if(client!=null)client.setScreen(parent);
    }

    @Override
    public boolean shouldPause(){
        return false;
    }
}
