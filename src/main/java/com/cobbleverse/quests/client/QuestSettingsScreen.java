package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.JournalTitles;
import com.cobbleverse.quests.network.QuestAdminNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking.*;
import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public final class QuestSettingsScreen extends Screen {
    private final QuestAdminScreen parent;
    private final QuestDefinition quest;
    private final String action;
    private final JournalTitles titles;
    private final String[] labels, initial;
    private TextFieldWidget[] fields;
    private int x,y,w,h;
    private boolean pending, locked, discard;
    private long sent;
    private String status="";
    public QuestSettingsScreen(QuestAdminScreen parent, QuestDefinition quest, String action, JournalTitles titles) {
        super(Text.literal("Quest settings")); this.parent=parent; this.quest=quest; this.action=action; this.titles=titles;
        if (action.equals("save_titles")) { labels=new String[]{"Journal heading","Daily tab","Weekly tab","Event tab"}; initial=new String[]{titles.journal(),titles.daily(),titles.weekly(),titles.event()}; }
        else if (action.equals("save_weight")) { labels=new String[]{"Selection weight (0 = manual only)"}; initial=new String[]{Integer.toString(quest.selectionWeight)}; }
        else { labels=new String[]{"Start (blank = immediate)","End (blank = permanent)"}; initial=new String[]{quest.eventStart==null?"":quest.eventStart,quest.eventEnd==null?"":quest.eventEnd}; locked=quest.enabled; if(locked)status="Disable the event before editing."; }
    }
    @Override protected void init() {
        String[] values=initial.clone(); if(fields!=null)for(int i=0;i<fields.length;i++)values[i]=fields[i].getText();
        w=Math.min(400,width-12); h=104+labels.length*34; x=(width-w)/2; y=(height-h)/2;
        fields=new TextFieldWidget[labels.length];
        for(int i=0;i<fields.length;i++){ fields[i]=new TextFieldWidget(textRenderer,x+12,y+43+i*34,w-24,18,Text.literal(labels[i])); fields[i].setMaxLength(action.equals("save_titles")?40:32); fields[i].setText(values[i]); fields[i].setEditable(!locked&&!pending); addDrawableChild(fields[i]); }
    }
    private void text(DrawContext c,String s,int a,int b){c.drawText(textRenderer,textRenderer.trimToWidth(s,w-24),a,b,0xff403d45,false);}
    private void button(DrawContext c,String s,int a,int b){QuestUiStyle.button(c,textRenderer,s,a,b,100,20,s.equals("SAVE")?0xff85c36c:0xfff7dc89,!pending && (!s.equals("SAVE") || (!locked && dirty())));}
    @Override public void renderBackground(DrawContext c,int mx,int my,float delta){}
    @Override public void render(DrawContext c,int mx,int my,float delta){
        c.fill(x,y,x+w,y+h,0xff403d45);c.fill(x+2,y+2,x+w-2,y+h-2,0xfffff8dc);c.fill(x+4,y+4,x+w-4,y+26,0xffe55a39);
        c.drawText(textRenderer,action.equals("save_titles")?"JOURNAL TITLES":action.equals("save_weight")?"SELECTION WEIGHT":"EVENT SCHEDULE",x+12,y+10,0xffffffff,false);
        for(int i=0;i<fields.length;i++){text(c,labels[i],x+12,y+31+i*34);fields[i].render(c,mx,my,delta);}
        text(c,action.equals("save_schedule")?"Pacific Time: YYYY-MM-DD or YYYY-MM-DDTHH:MM":action.equals("save_weight")?"Applies at the next random rotation.":"Titles apply to all players.",x+12,y+h-61);
        text(c,status,x+12,y+h-45);button(c,discard?"DISCARD":"BACK",x+12,y+h-26);button(c,"SAVE",x+w-112,y+h-26);
    }
    private boolean dirty(){for(int i=0;i<fields.length;i++)if(!initial[i].equals(fields[i].getText()))return true;return false;}
    private boolean hit(double mx,double my,int a,int b){return mx>=a&&mx<a+100&&my>=b&&my<b+20;}
    @Override public boolean mouseClicked(double mx,double my,int button){if(button==0&&hit(mx,my,x+12,y+h-26)){close();return true;}if(button==0&&hit(mx,my,x+w-112,y+h-26)){if(!locked&&!pending&&dirty())save();return true;}return super.mouseClicked(mx,my,button);}
    private void save(){
        if(!ClientPlayNetworking.canSend(QuestAdminNetworking.AdminEditPayload.ID)){status="Admin networking unavailable.";return;}
        SettingsEdit edit;
        try { if(action.equals("save_titles")){JournalTitles t=new JournalTitles(fields[0].getText(),fields[1].getText(),fields[2].getText(),fields[3].getText());if(!t.valid())throw new IllegalArgumentException();edit=new SettingsEdit("","",0,t);}else if(action.equals("save_weight")){int n=Integer.parseInt(fields[0].getText());if(n<0||n>10000)throw new IllegalArgumentException();edit=new SettingsEdit("","",n,null);}else edit=new SettingsEdit(fields[0].getText(),fields[1].getText(),0,null); }
        catch(RuntimeException e){status="Invalid settings.";return;}
        AdminEditRequest r=new AdminEditRequest(action,quest==null?"":quest.id,quest==null?"":quest.period,quest==null?new Gson().toJson(titles):QuestAdminNetworking.revision(quest),null,null,null,edit);
        if(!QuestAdminNetworking.fitsEditPacket(r)){status="Request too large.";return;}
        pending=true;sent=System.nanoTime();status="Saving...";for(TextFieldWidget f:fields)f.setEditable(false);ClientPlayNetworking.send(QuestAdminNetworking.editPayload(r));
    }
    public void applyAdminData(AdminData data){parent.applyAdminData(data);if(pending&&data.success()&&(quest==null?"Journal titles saved.":"Quest settings saved.").equals(data.message())&&(quest==null||quest.id.equals(data.selectedQuestId()))){pending=false;if(client!=null)client.setScreen(parent);return;}pending=false;locked=true;status=data.message()==null?"Refresh required.":data.message();for(TextFieldWidget f:fields)f.setEditable(false);}
    @Override public void tick(){if(pending&&System.nanoTime()-sent>5_000_000_000L){pending=false;locked=true;parent.requireRefresh();status="Save timed out. Return and refresh.";}}
    @Override public void close(){if(pending)return;if(dirty()&&!discard){discard=true;status="Unsaved changes. Press Discard to leave.";return;}if(client!=null)client.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
}
