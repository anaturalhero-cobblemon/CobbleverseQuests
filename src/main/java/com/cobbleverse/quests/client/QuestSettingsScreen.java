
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
import net.minecraft.util.Formatting;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class QuestSettingsScreen extends Screen {

    private static final int INK=0xff403d45;
    private static final int CREAM=0xfffff8dc;
    private static final int WHITE=0xffffffff;
    private static final int BLUE=0xff527c91;
    private static final int INNER_BLUE=0xffc5e5f3;
    private static final int LIGHT_BLUE=0xffa6c8d6;
    private static final int GOLD=0xfff7dc89;
    private static final int GREEN=0xff85c36c;
    private static final int RED=0xfff4a59b;
    private static final int GRAY=0xffd5d8d4;

    private static final ZoneId PACIFIC=
        ZoneId.of("America/Los_Angeles");

    private static final DateTimeFormatter PREVIEW_FORMAT=
        DateTimeFormatter.ofPattern(
            "MMM d, uuuu - HH:mm",Locale.US
        );

    private static final int[] PRESETS={
        0,25,50,100,200
    };

    private final QuestAdminScreen parent;
    private final QuestDefinition quest;
    private final String action;
    private final JournalTitles titles;

    private final String[] labels,initial;

    private TextFieldWidget[] fields;

    private int x,y,w,h;

    private boolean pending,locked,discard;
    private boolean immediate,permanent;
    private boolean initialImmediate,initialPermanent;

    private long sent;
    private String status="";

    public QuestSettingsScreen(
        QuestAdminScreen parent,
        QuestDefinition quest,
        String action,
        JournalTitles titles
    ){
        super(Text.literal("Quest settings"));

        this.parent=parent;
        this.quest=quest;
        this.action=action;
        this.titles=titles;

        if(isTitles()){
labels=new String[]{
    "JOURNAL HEADING",
    "DAILY TAB",
    "WEEKLY TAB",
    "EVENT TAB",
    "DAILY QUEST COUNT",
    "WEEKLY QUEST COUNT"
};

initial=new String[]{
    titles.journal(),
    titles.daily(),
    titles.weekly(),
    titles.event(),
    Integer.toString(parent.dailyQuestCount()),
    Integer.toString(parent.weeklyQuestCount())
};

        }else if(isWeight()){
            labels=new String[]{
                "SELECTION WEIGHT"
            };

            initial=new String[]{
                Integer.toString(quest.selectionWeight)
            };

        }else{
            labels=new String[]{
                "START DATE",
                "START TIME",
                "END DATE",
                "END TIME"
            };

            String start=quest.eventStart==null
                ?""
                :quest.eventStart.trim();

            String end=quest.eventEnd==null
                ?""
                :quest.eventEnd.trim();

            immediate=start.isEmpty();
            permanent=end.isEmpty();

            initialImmediate=immediate;
            initialPermanent=permanent;

            String[] s=splitDateTime(start);
            String[] e=splitDateTime(end);

            initial=new String[]{
                s[0],s[1],e[0],e[1]
            };

            locked=quest.enabled;

            if(locked){
                status="Disable the event before editing.";
            }
        }
    }

    private boolean isTitles(){
        return action.equals("save_titles");
    }

    private boolean isWeight(){
        return action.equals("save_weight");
    }

    private boolean isSchedule(){
        return action.equals("save_schedule");
    }

    private boolean editable(){
        return !locked&&!pending;
    }

    private String[] splitDateTime(String raw){
        if(raw.isEmpty()){
            return new String[]{"","00:00"};
        }

        int t=raw.indexOf('T');

        if(t<0){
            return new String[]{raw,"00:00"};
        }

        return new String[]{
            raw.substring(0,t),
            raw.substring(t+1)
        };
    }

    @Override
    protected void init(){
        String[] values=initial.clone();

        if(fields!=null){
            for(int i=0;i<fields.length;i++){
                values[i]=fields[i].getText();
            }
        }

        w=Math.min(420,width-12);

h=isSchedule()?350:isWeight()?250:350;

        x=(width-w)/2;
        y=(height-h)/2;

        fields=new TextFieldWidget[labels.length];

        for(int i=0;i<fields.length;i++){
            int fx=x+16;
            int fy;
            int fw=w-32;
            int max=40;

            if(isSchedule()){
                int dateWidth=(w-44)*2/3;
                int timeWidth=w-44-dateWidth;

                boolean time=i%2==1;

                fx=time
                    ?x+28+dateWidth
                    :x+16;

                fw=time?timeWidth:dateWidth;
                fy=y+(i<2?103:166);

                max=time?18:10;

            }else if(isWeight()){
                fx=x+44;
                fy=y+98;
                fw=w-88;
                max=5;

}else if(isTitles()&&i>=4){

    int half=(w-44)/2;

    int start=i==4
        ?x+16
        :x+28+half;

    fx=start+26;
    fy=y+213;
    fw=half-52;
    max=3;

}else{
    fy=y+55+i*34;
}

            TextFieldWidget field=new TextFieldWidget(
                textRenderer,
                fx,fy,fw,20,
                Text.literal(labels[i])
            );

            field.setMaxLength(max);
            field.setEditableColor(WHITE);

if(isWeight()){
    field.setTextPredicate(
        v->v.matches("[0-9]{0,5}")
    );
}else if(isTitles()&&i>=4){
    field.setTextPredicate(
        v->v.matches("[0-9]{0,3}")
    );
}

            field.setText(values[i]);

            field.setChangedListener(v->{
                discard=false;
            });

            fields[i]=field;
            addDrawableChild(field);
        }

        updateFieldLocks();
    }

    private void updateFieldLocks(){
        for(int i=0;i<fields.length;i++){
            boolean enabled=editable();

            if(isSchedule()){
                if(i<2&&immediate)enabled=false;
                if(i>=2&&permanent)enabled=false;
            }

            fields[i].setEditable(enabled);
        }
    }

    private boolean fieldEditable(int i){
        if(!editable())return false;

        if(isSchedule()){
            return i<2?!immediate:!permanent;
        }

        return true;
    }

    private boolean dirty(){
        if(isSchedule()){
            if(immediate!=initialImmediate
                ||permanent!=initialPermanent){
                return true;
            }
        }

        for(int i=0;i<fields.length;i++){
            if(!initial[i].equals(fields[i].getText())){
                return true;
            }
        }

        return false;
    }

    private void text(
        DrawContext c,String s,int a,int b,int color
    ){
        c.drawText(textRenderer,s,a,b,color,false);
    }

    private String fit(String s,int max){
        return QuestUiStyle.fit(
            textRenderer,s,Math.max(0,max)
        );
    }

    private void bold(
        DrawContext c,String s,int a,int b
    ){
        c.drawText(
            textRenderer,
            Text.literal(s).formatted(Formatting.BOLD),
            a,b,INK,false
        );
    }

    private boolean hit(
        double mx,double my,
        int a,int b,int bw,int bh
    ){
        return mx>=a&&mx<a+bw
            &&my>=b&&my<b+bh;
    }

    private void button(
        DrawContext c,String label,
        int a,int b,int bw,int color,
        boolean enabled,int mx,int my
    ){
        int fill=enabled&&hit(mx,my,a,b,bw,20)
            ?GOLD
            :color;

        QuestUiStyle.button(
            c,textRenderer,label,
            a,b,bw,20,fill,enabled
        );
    }

    private void panel(
        DrawContext c,int a,int b,
        int pw,int ph,int fill
    ){
        QuestUiStyle.borderedPanel(
            c,a,b,pw,ph,
            BLUE,INNER_BLUE,fill
        );
    }

    private void checkbox(
        DrawContext c,String label,
        int a,int b,boolean checked
    ){
        c.fill(a,b,a+12,b+12,BLUE);

        c.fill(
            a+1,b+1,a+11,b+11,
            editable()?WHITE:GRAY
        );

        if(checked){
            c.fill(a+3,b+3,a+9,b+9,GREEN);
        }

        text(c,label,a+18,b+2,INK);
    }

    private void renderFields(
        DrawContext c,int mx,int my,float delta
    ){
        for(int i=0;i<fields.length;i++){
            TextFieldWidget f=fields[i];

bold(
    c,labels[i],
    isTitles()&&i>=4
        ?f.getX()-26
        :f.getX(),
    f.getY()-12
);

            f.render(c,mx,my,delta);

            if(!fieldEditable(i)){
                c.fill(
                    f.getX(),f.getY(),
                    f.getX()+f.getWidth(),
                    f.getY()+20,INK
                );

                c.fill(
                    f.getX()+2,f.getY()+2,
                    f.getX()+f.getWidth()-2,
                    f.getY()+18,GRAY
                );

                text(
                    c,
                    fit(f.getText(),f.getWidth()-8),
                    f.getX()+4,f.getY()+6,INK
                );
            }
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

        c.fill(
            x+2,y+2,x+w-2,y+h-2,CREAM
        );

        String heading=isTitles()
?"QUEST SETTINGS"
            :isWeight()
                ?"EDIT SELECTION WEIGHT"
                :"EDIT EVENT SCHEDULE";

        QuestUiStyle.header(
            c,textRenderer,heading,
            x+4,y+4,w-8
        );

        if(quest!=null){
            QuestUiStyle.periodBanner(
                c,textRenderer,
                quest.title,quest.period,quest.enabled,
                x+12,y+46,w-24
            );
        }

        if(isSchedule()){
            renderSchedule(c);

        }else if(isWeight()){
            renderWeight(c,mx,my);

        }else{
            renderTitles(c,mx,my);
        }

        renderFields(c,mx,my,delta);

        text(
            c,fit(status,w-32),
            x+16,y+h-45,
            locked?0xffb84532:BLUE
        );

        button(
            c,discard?"DISCARD":"BACK",
            x+16,y+h-30,100,
            discard?RED:LIGHT_BLUE,
            !pending,mx,my
        );

        button(
            c,"SAVE",
            x+w-116,y+h-30,100,
            GREEN,
            editable()&&dirty()&&valid(),
            mx,my
        );
    }

    private void renderSchedule(DrawContext c){
        checkbox(
            c,"Start Immediately",
            x+16,y+132,immediate
        );

        checkbox(
            c,"No Expiration",
            x+16,y+195,permanent
        );

        int py=y+218;

        panel(
            c,x+16,py,w-32,76,WHITE
        );

        bold(
            c,"SCHEDULE PREVIEW",
            x+25,py+8
        );

        String zone="Pacific Time";

        text(
            c,zone,
            x+w-25-textRenderer.getWidth(zone),
            py+8,BLUE
        );

        try{
            ZonedDateTime start=immediate
                ?null
                :readDateTime(0);

            ZonedDateTime end=permanent
                ?null
                :readDateTime(2);

            if(start!=null&&end!=null
                &&!end.isAfter(start)){
                throw new IllegalArgumentException(
                    "End must be after start."
                );
            }

            text(
                c,
                fit(
                    "Starts: "+(start==null
                        ?"Immediately"
                        :start.format(PREVIEW_FORMAT)),
                    w-50
                ),
                x+25,py+23,INK
            );

            text(
                c,
                fit(
                    "Ends: "+(end==null
                        ?"No expiration"
                        :end.format(PREVIEW_FORMAT)),
                    w-50
                ),
                x+25,py+35,INK
            );

            String duration;

            if(end==null){
                duration="Unlimited";

            }else if(start==null){
                duration="Until scheduled end";

            }else{
                Duration d=Duration.between(start,end);

                long minutes=d.toMinutes();

                duration=(minutes/1440)+"d "
                    +((minutes%1440)/60)+"h "
                    +(minutes%60)+"m";
            }

            text(
                c,"Duration: "+duration,
                x+25,py+47,INK
            );

            text(
                c,"Date: YYYY-MM-DD | Time: HH:MM",
                x+25,py+60,BLUE
            );

        }catch(RuntimeException e){
            text(
                c,
                fit(
                    e instanceof DateTimeException
                        ?"Enter a valid date and time."
                        :e.getMessage(),
                    w-50
                ),
                x+25,py+27,0xffb84532
            );

            text(
                c,"Date: YYYY-MM-DD | Time: HH:MM",
                x+25,py+45,BLUE
            );
        }
    }

    private ZonedDateTime readDateTime(int index){
        String date=fields[index].getText().trim();
        String time=fields[index+1].getText().trim();

        LocalDate d=LocalDate.parse(date);

        LocalTime t=LocalTime.parse(
            time.isEmpty()?"00:00":time
        );

        LocalDateTime local=LocalDateTime.of(d,t);

        if(PACIFIC.getRules()
            .getValidOffsets(local).isEmpty()){
            throw new IllegalArgumentException(
                "Time does not exist due to daylight saving."
            );
        }

        return local.atZone(PACIFIC);
    }

    private String scheduleValue(int index){
        boolean blank=index==0
            ?immediate
            :permanent;

        if(blank)return "";

        ZonedDateTime value=readDateTime(index);

        return value.toLocalDateTime().toString();
    }

    private int weight(){
        int n=Integer.parseInt(fields[0].getText());

        if(n<0||n>10000){
            throw new IllegalArgumentException();
        }

        return n;
    }

    private void renderWeight(
        DrawContext c,int mx,int my
    ){
        button(
            c,"-",x+16,y+98,22,
            LIGHT_BLUE,editable(),mx,my
        );

        button(
            c,"+",x+w-38,y+98,22,
            LIGHT_BLUE,editable(),mx,my
        );

        int pw=(w-48)/5;

        for(int i=0;i<PRESETS.length;i++){
            int value=PRESETS[i];

            boolean selected=fields[0]
                .getText()
                .equals(Integer.toString(value));

            button(
                c,Integer.toString(value),
                x+16+i*(pw+4),y+126,pw,
                selected?GOLD:LIGHT_BLUE,
                editable(),mx,my
            );
        }

        panel(
            c,x+16,y+154,w-32,46,WHITE
        );

        bold(
            c,"WEIGHT PREVIEW",
            x+25,y+161
        );

        try{
            int n=weight();

            text(
                c,n==0
                    ?"Manual activation only."
                    :"Selection weight: "+n,
                x+25,y+173,INK
            );

        }catch(RuntimeException e){
            text(
                c,"Enter a weight from 0 to 10000.",
                x+25,y+173,0xffb84532
            );
        }

        text(
            c,"Applies at the next random rotation.",
            x+25,y+185,BLUE
        );
    }


private void renderTitles(
    DrawContext c,int mx,int my
){

    for(int i=4;i<6;i++){

        TextFieldWidget f=fields[i];

        button(
            c,"-",
            f.getX()-26,
            f.getY(),
            22,
            LIGHT_BLUE,
            editable(),mx,my
        );

        button(
            c,"+",
            f.getX()+f.getWidth()+4,
            f.getY(),
            22,
            LIGHT_BLUE,
            editable(),mx,my
        );
    }

    int py=y+238;


        panel(
            c,x+16,py,w-32,66,WHITE
        );

        bold(
            c,"JOURNAL PREVIEW",
            x+25,py+7
        );

        c.fill(
            x+24,py+20,
            x+w-24,py+38,0xffe55a39
        );

        c.drawText(
            textRenderer,
            Text.literal(
                fit(fields[0].getText(),w-60)
            ).formatted(Formatting.BOLD),
            x+30,py+25,WHITE,false
        );

int tw=(w-56)/3;
int tabStart=x+(w-(3*tw+8))/2;

        int[] fills={
            0xff83c56c,
            0xff91c9e6,
            0xfff5ca62
        };

        int[] outer={
            0xff407b42,
            0xff477da2,
            0xffb68038
        };

        int[] inner={
            0xffc1e5ac,
            0xffc7e7f5,
            0xffffe6a1
        };

        for(int i=0;i<3;i++){
            int tx=tabStart+i*(tw+4);

            QuestUiStyle.borderedPanel(
                c,tx,py+42,tw,18,
                outer[i],inner[i],fills[i]
            );

            String full=fields[i+1].getText();
            String label=fit(full,tw-8);

            text(
                c,label,
                tx+(tw-textRenderer.getWidth(label))/2,
                py+47,INK
            );
        }
    }
private int readCount(int index){

    int count=Integer.parseInt(
        fields[index].getText()
    );

    if(count<1||count>100){
        throw new IllegalArgumentException(
            "Quest count must be between 1 and 100."
        );
    }

    return count;
}
    private JournalTitles readTitles(){
        JournalTitles t=new JournalTitles(
            fields[0].getText(),
            fields[1].getText(),
            fields[2].getText(),
            fields[3].getText()
        );

        if(!t.valid()){
            throw new IllegalArgumentException();
        }

        return t;
    }

    private boolean valid(){
        try{
if(isTitles()){
    readTitles();
    readCount(4);
    readCount(5);

            }else if(isWeight()){
                weight();

            }else{
                ZonedDateTime start=immediate
                    ?null
                    :readDateTime(0);

                ZonedDateTime end=permanent
                    ?null
                    :readDateTime(2);

                if(start!=null&&end!=null
                    &&!end.isAfter(start)){
                    return false;
                }
            }

            return true;

        }catch(RuntimeException e){
            return false;
        }
    }
private void adjustCount(int index,int change){

    if(!editable())return;

    int n=1;

    try{
        n=Integer.parseInt(
            fields[index].getText()
        );
    }catch(NumberFormatException ignored){}

    n=Math.max(1,Math.min(100,n+change));

    fields[index].setText(
        Integer.toString(n)
    );

    discard=false;
}
    private void adjustWeight(int change){
        if(!editable())return;

        int n=0;

        try{
            n=Integer.parseInt(fields[0].getText());
        }catch(NumberFormatException ignored){}

        n=Math.max(0,Math.min(10000,n+change));

        fields[0].setText(Integer.toString(n));
        discard=false;
    }

    @Override
    public boolean mouseClicked(
        double mx,double my,int button
    ){
        if(button!=0){
            return super.mouseClicked(mx,my,button);
        }

        if(hit(
            mx,my,x+16,y+h-30,100,20
        )){
            close();
            return true;
        }

        if(hit(
            mx,my,x+w-116,y+h-30,100,20
        )){
            if(editable()&&dirty()&&valid()){
                save();
            }

            return true;
        }

        if(isTitles()){

            for(int i=4;i<6;i++){

                TextFieldWidget f=fields[i];

                if(hit(
                    mx,my,
                    f.getX()-26,
                    f.getY(),22,20
                )){
                    adjustCount(i,-1);
                    return true;
                }

                if(hit(
                    mx,my,
                    f.getX()+f.getWidth()+4,
                    f.getY(),22,20
                )){
                    adjustCount(i,1);
                    return true;
                }
            }
        }


        if(isSchedule()){
            if(hit(mx,my,x+16,y+132,w-32,14)){
                if(editable()){
                    immediate=!immediate;
                    discard=false;
                    updateFieldLocks();
                }

                return true;
            }

            if(hit(mx,my,x+16,y+195,w-32,14)){
                if(editable()){
                    permanent=!permanent;
                    discard=false;
                    updateFieldLocks();
                }

                return true;
            }

        }else if(isWeight()){
            if(hit(mx,my,x+16,y+98,22,20)){
                adjustWeight(-1);
                return true;
            }

            if(hit(mx,my,x+w-38,y+98,22,20)){
                adjustWeight(1);
                return true;
            }

            int pw=(w-48)/5;

            for(int i=0;i<PRESETS.length;i++){
                if(hit(
                    mx,my,
                    x+16+i*(pw+4),
                    y+126,pw,20
                )){
                    if(editable()){
                        fields[0].setText(
                            Integer.toString(PRESETS[i])
                        );
                    }

                    return true;
                }
            }
        }

        return super.mouseClicked(mx,my,button);
    }

    private void save(){
        if(!editable()||!valid())return;

        if(!ClientPlayNetworking.canSend(
            QuestAdminNetworking.AdminEditPayload.ID
        )){
            status="Admin networking unavailable.";
            return;
        }

        SettingsEdit edit;

        try{
            if(isTitles()){
edit=new SettingsEdit(
    "","",0,
    readTitles(),
    readCount(4),
    readCount(5)
);

            }else if(isWeight()){
                edit=new SettingsEdit(
                    "","",weight(),null
                );

            }else{
                edit=new SettingsEdit(
                    scheduleValue(0),
                    scheduleValue(2),
                    0,null
                );
            }

        }catch(RuntimeException e){
            status="Invalid settings.";
            return;
        }


AdminEditRequest r=new AdminEditRequest(
    isTitles()?"save_tab_settings":action,
    quest==null?"":quest.id,
    quest==null?"":quest.period,
    quest==null
        ?QuestAdminNetworking.tabSettingsRevision(
            titles,
            Integer.parseInt(initial[4]),
            Integer.parseInt(initial[5])
        )
        :QuestAdminNetworking.revision(quest),
    null,null,null,edit
);


        if(!QuestAdminNetworking.fitsEditPacket(r)){
            status="Request too large.";
            return;
        }

        pending=true;
        sent=System.nanoTime();
        status="Saving...";

        updateFieldLocks();

        ClientPlayNetworking.send(
            QuestAdminNetworking.editPayload(r)
        );
    }

    public void applyAdminData(AdminData data){
        parent.applyAdminData(data);

        if(
            pending
            &&data.success()
            &&(quest==null
  ?"Quest tab settings saved."
                :"Quest settings saved."
            ).equals(data.message())
            &&(quest==null
                ||quest.id.equals(data.selectedQuestId()))
        ){
            pending=false;

            if(client!=null){
                client.setScreen(parent);
            }

            return;
        }

        pending=false;
        locked=true;

        status=data.message()==null
            ?"Refresh required."
            :data.message();

        updateFieldLocks();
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

            updateFieldLocks();
        }
    }

    @Override
    public void close(){
        if(pending)return;

        if(dirty()&&!discard){
            discard=true;
            status="Unsaved changes. Press Discard to leave.";
            return;
        }

        if(client!=null){
            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause(){
        return false;
    }
}
