package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.QuestObjectiveValidator;
import com.cobbleverse.quests.client.QuestObjectiveDraft.*;
import com.cobbleverse.quests.network.QuestAdminNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminData;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Objective editor with server-authoritative persistence. */
public final class QuestObjectiveScreen extends Screen {
    private static final int W=460,H=378;
    private static final int INK=0xFF403D45, CREAM=0xFFFFF8DC, RED=0xFFE55A39,
        DARK_RED=0xFFB84532, GOLD=0xFFF7DC89, BLUE=0xFF527C91,
        LIGHT_BLUE=0xFFA6C8D6, WHITE=0xFFFFFDF1, DISABLED=0xFFD5D8D4,
        MUTED=0xFF777777, ROW=0xFFE8DFC1;
    private static final int LIST_Y=158, ROW_H=32, VISIBLE=3;
    private final QuestAdminScreen parent;
    private boolean saving, stale;
    private long requestStarted;
    private long lastRequest=System.nanoTime();
    private final String questTitle;
    private final QuestObjectiveDraft draft;
    private final String initializationError;
    private float scale=1, offsetX, offsetY;
    private int scroll;
    private boolean finished;
    private TextFieldWidget quantity;
private TextFieldWidget trainerIdField;
private TextFieldWidget trainerNameField;
    private QuestDropdown dropdown;
    private String message="";
    private boolean error;
    private enum Modal { NONE, ADD, REMOVE, DISCARD, PREVIEW }
    private Modal modal=Modal.NONE;
    private int removeIndex=-1, previewScroll;

    public QuestObjectiveScreen(QuestAdminScreen parent, QuestDefinition quest) {
        super(Text.literal("Edit Quest Objective"));
        this.parent=Objects.requireNonNull(parent);
        Objects.requireNonNull(quest);
        questTitle=quest.title==null||quest.title.isBlank()?String.valueOf(quest.id):quest.title;
        QuestObjectiveDraft created=null;
        String failure="";
        try { created=new QuestObjectiveDraft(quest); }
        catch (IllegalArgumentException ex) { failure=Objects.toString(ex.getMessage(),"Invalid objective."); }
        draft=created;
        initializationError=failure;
    }

    @Override protected void init() {
        float ideal=Math.min(width*.90f/W,height*.90f/H);
        double ratio=client==null?1:client.getWindow().getScaleFactor();
        scale=Math.max(.01f,(float)(ideal*ratio>=2?Math.floor(ideal*ratio)/ratio:ideal));
        offsetX=(float)(Math.round((width-W*scale)/2*ratio)/ratio);
        offsetY=(float)(Math.round((height-H*scale)/2*ratio)/ratio);
        clampScroll();
        if(draft==null)return;
// Objective dropdown automatically chooses its opening direction.
dropdown=new QuestDropdown(16,90,316,22,List.of(
    new QuestDropdown.Option("CATCH","Catch Pokemon"),
    new QuestDropdown.Option("BATTLE","Pokemon battles"),
    new QuestDropdown.Option("BATTLE_WILD","Wild Pokemon battles"),
    new QuestDropdown.Option("BATTLE_TRAINER","Trainer battles"),
    new QuestDropdown.Option("WALK","Travel on foot"),
    new QuestDropdown.Option("BREAK","Break blocks")
),option->{
    report(
        draft.setObjective(
            Objective.valueOf(option.value())
        )
    );

    clampScroll();
    syncTrainerFields();
    updateFocus();
});
        if(editable()) {
            quantity=new TextFieldWidget(textRenderer,sx(348),sy(92),size(92),size(18),Text.literal("Required quantity"));
            quantity.setMaxLength(4);
            quantity.setText(draft.getRequiredText());
            quantity.setTextPredicate(v->v.matches("[0-9]{0,4}"));
            quantity.setDrawsBackground(false);
            quantity.setEditableColor(0xFFFFFFFF);
            quantity.setChangedListener(v->report(draft.setRequiredText(v)));
            addDrawableChild(quantity);
        } else quantity=null;

        trainerIdField=null;
        trainerNameField=null;

        if(editable()){

            trainerIdField=new TextFieldWidget(
                textRenderer,
sx(30),sy(209),
size(308),size(18),
Text.literal("Trainer ID")
            );

            trainerIdField.setMaxLength(
                QuestObjectiveValidator.MAX_TRAINER_ID_LENGTH
            );

            trainerIdField.setTextPredicate(
                v->v.matches("[a-zA-Z0-9_./:-]*")
            );

            trainerIdField.setDrawsBackground(false);
            trainerIdField.setEditableColor(0xFFFFFFFF);

            trainerIdField.setText(
                "*".equals(draft.getTrainerTarget())
                    ?""
                    :draft.getTrainerTarget()
            );

            trainerIdField.setChangedListener(v->{
                if(specificTrainer()){
                    report(draft.setTrainerTarget(v));
                }
            });

            addDrawableChild(trainerIdField);

            trainerNameField=new TextFieldWidget(
                textRenderer,
                sx(30),sy(251),
                size(400),size(18),
                Text.literal("Trainer display name")
            );

            trainerNameField.setMaxLength(
                QuestObjectiveValidator.MAX_TRAINER_NAME_LENGTH
            );

            trainerNameField.setTextPredicate(
                v->v.chars().noneMatch(
                    ch->Character.isISOControl(ch)
                        ||ch==0x00A7
                )
            );

            trainerNameField.setDrawsBackground(false);
            trainerNameField.setEditableColor(0xFFFFFFFF);

            trainerNameField.setText(
                draft.getTrainerDisplayName()
            );

            trainerNameField.setChangedListener(v->{
                if(specificTrainer()){
                    report(
                        draft.setTrainerDisplayName(v)
                    );
                }
            });

            addDrawableChild(trainerNameField);
        }

        updateFocus();
    }
    private int sx(int x){return Math.round(offsetX+x*scale);}
    private int sy(int y){return Math.round(offsetY+y*scale);}
    private int size(int n){return Math.max(1,Math.round(n*scale));}
    private boolean editable(){return draft!=null&&draft.isEditable()&&!saving&&!stale;}
    private boolean catching(){return draft!=null&&draft.supportsPokemonConditions();}
    private boolean hit(double x,double y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}
    private int maxScroll(){return catching()?Math.max(0,draft.getGroupCount()-VISIBLE):0;}
    private void clampScroll(){scroll=Math.max(0,Math.min(scroll,maxScroll()));}
private boolean specificTrainer(){

    return draft!=null
        &&draft.isTrainerBattle()
        &&!"*".equals(draft.getTrainerTarget());
}

private void syncTrainerFields(){

    if(trainerIdField!=null){

        String target =
            "*".equals(draft.getTrainerTarget())
                ?""
                :draft.getTrainerTarget();

        if(!target.equals(trainerIdField.getText())){
            trainerIdField.setText(target);
        }
    }

    if(trainerNameField!=null){

        String name=draft.getTrainerDisplayName();

        if(!name.equals(trainerNameField.getText())){
            trainerNameField.setText(name);
        }
    }
}

private void clearInputFocus(){

    setFocused(null);

    if(quantity!=null)
        quantity.setFocused(false);

    if(trainerIdField!=null)
        trainerIdField.setFocused(false);

    if(trainerNameField!=null)
        trainerNameField.setFocused(false);
}

private void updateFocus(){

    boolean normal=modal==Modal.NONE;
    boolean unlocked=normal&&editable();

    if(quantity!=null){

        quantity.active=unlocked;
        quantity.setEditable(unlocked);
        quantity.visible=normal;
    }

    boolean showTrainer=normal&&specificTrainer();

    if(trainerIdField!=null){

        trainerIdField.visible=showTrainer;
        trainerIdField.active=showTrainer&&unlocked;
        trainerIdField.setEditable(showTrainer&&unlocked);
    }

    if(trainerNameField!=null){

        trainerNameField.visible=showTrainer;
        trainerNameField.active=showTrainer&&unlocked;
        trainerNameField.setEditable(showTrainer&&unlocked);
    }

    clearInputFocus();
}
    private void show(Modal m){modal=m;if(dropdown!=null)dropdown.close();previewScroll=0;updateFocus();}
    private void report(Result r){error=!r.valid();message=r.valid()?"":r.message();}
    private String safe(String s){return s==null?"":s.replace('\n',' ').replace('\r',' ').replace('\t',' ').replace("§","");}
    private String fit(String s,int w){s=safe(s);return textRenderer.getWidth(s)<=w?s:textRenderer.trimToWidth(s,Math.max(0,w-textRenderer.getWidth("...")))+"...";}
    private void text(DrawContext c,String s,int x,int y,int color){c.drawText(textRenderer,safe(s),x,y,color,false);}
    private void center(DrawContext c,String s,int x,int y,int color){text(c,s,x-textRenderer.getWidth(safe(s))/2,y,color);}
    private void right(DrawContext c,String s,int x,int y,int color){text(c,s,x-textRenderer.getWidth(safe(s)),y,color);}
    private void panel(DrawContext c,int x,int y,int w,int h,int color){
    c.fill(x,y,x+w,y+h,INK);
    c.fill(x+2,y+2,x+w-2,y+h-2,color);
}

private void borderedPanel(DrawContext c,int x,int y,int w,int h,int outer,int inner,int fill){
    c.fill(x,y,x+w,y+h,outer);
    c.fill(x+1,y+1,x+w-1,y+h-1,inner);
    c.fill(x+3,y+3,x+w-3,y+h-3,fill);
}

private void button(DrawContext c,String s,int x,int y,int w,int h,boolean enabled,double mx,double my){
    int fill = switch(s){
        case "SAVE OBJECTIVE", "+ ADD CONDITION GROUP" -> 0xFF85C36C;
        case "X", "REMOVE", "DISCARD" -> 0xFFF4A59B;
        default -> LIGHT_BLUE;
    };

    int buttonFill = !enabled
        ? DISABLED
        : hit(mx,my,x,y,w,h) ? GOLD : fill;

    borderedPanel(
        c,x,y,w,h,
        QuestUiStyle.shade(buttonFill,0.65f),
        QuestUiStyle.shade(buttonFill,1.15f),
        buttonFill
    );

    center(c,fit(s,w-8),x+w/2,y+(h-8)/2,enabled?INK:MUTED);
}

    private void trainerModeButton(
        DrawContext c,
        String label,
        boolean specific,
        int x,
        int y,
        int w,
        int h) {

    boolean selected =
        specific == !"*".equals(
            draft.getTrainerTarget()
        );

    int fill = !editable()
        ? DISABLED
        : selected ? GOLD : LIGHT_BLUE;

    borderedPanel(
        c,x,y,w,h,
        QuestUiStyle.shade(fill,0.65f),
        QuestUiStyle.shade(fill,1.15f),
        fill
    );

    center(
        c,label,x+w/2,y+(h-8)/2,
        editable()?INK:MUTED
    );
}
    private void trainerSourceButton(
        DrawContext c,
        String label,
        String source,
        int x,
        int y,
        int w,
        int h) {

    boolean selected =
        source.equals(draft.getTrainerSource());

    int fill = selected
        ? GOLD
        : editable() ? LIGHT_BLUE : DISABLED;

    borderedPanel(
        c,x,y,w,h,
        QuestUiStyle.shade(fill,0.65f),
        QuestUiStyle.shade(fill,1.15f),
        fill
    );

    center(
        c,label,
        x+w/2,y+(h-8)/2,
        editable() || selected ? INK : MUTED
    );
}
    private void winModeButton(
        DrawContext c,
        String label,
        String value,
        int x,
        int y,
        int w,
        int h) {

    boolean selected =
        value.equals(draft.getWinCondition());

    int fill = !editable()
        ? DISABLED
        : selected ? GOLD : LIGHT_BLUE;

    borderedPanel(
        c,x,y,w,h,
        QuestUiStyle.shade(fill,0.65f),
        QuestUiStyle.shade(fill,1.15f),
        fill
    );

    center(
        c,label,x+w/2,y+(h-8)/2,
        editable()?INK:MUTED
    );
}
    private String label(ConditionKind kind,String id){
        if(kind==ConditionKind.SPECIES){
            if(QuestSpeciesClient.isReady())for(var entry:QuestSpeciesClient.getCatalog())if(id.equals(entry.id()))return entry.name();
            if(!id.startsWith("cobblemon:"))return id;
            id=id.substring(10);
        }
        return id.isEmpty()?id:id.substring(0,1).toUpperCase(Locale.ROOT)+id.substring(1).replace('_',' ');
    }
    private String summary(ConditionGroup g){return String.join(" OR ",g.values().stream().map(v->label(g.kind(),v)).toList());}
    private String preview(){
        if(draft==null)return initializationError;
        String n=draft.getRequired()<1?"?":Integer.toString(draft.getRequired());
        return switch(draft.getObjective()){
            case CATCH -> "Catch "+n+" Pokemon"+(draft.getGroups().isEmpty()?" of any species.":" matching "+String.join(" "+("ALL".equals(draft.getMatchMode())?"AND":"OR")+" ",draft.getGroups().stream().map(g->"("+g.kind().getLabel()+": "+summary(g)+")").toList())+".");

            case BATTLE ->
                "Win "+n
                +("CONSECUTIVE".equals(draft.getWinCondition())
                    ?" consecutive":"")
                +" Pokemon battles.";

            case BATTLE_WILD ->
                "Win "+n
                +("CONSECUTIVE".equals(draft.getWinCondition())
                    ?" consecutive":"")
                +" wild Pokemon battles"
                +(draft.getGroups().isEmpty()
                    ?"."
                    :" matching "+String.join(
                        " "+("ALL".equals(draft.getMatchMode())
                            ?"AND":"OR")+" ",
                        draft.getGroups().stream()
                            .map(g->"("+g.kind().getLabel()
                                +": "+summary(g)+")")
                            .toList()
                    )+".");

case BATTLE_TRAINER ->
    "Win "+n
    +("CONSECUTIVE".equals(draft.getWinCondition())
        ?" consecutive":"")
    +" battles against "
    +("*".equals(draft.getTrainerTarget())
        ?"any trainer"
        :draft.getTrainerTarget().isBlank()
            ?"[trainer ID required]"
            :!draft.getTrainerDisplayName().isBlank()
                ?draft.getTrainerDisplayName().trim()
                :draft.getTrainerTarget())
    +".";

            case WALK -> "Travel "+n+" blocks on foot.";
            case BREAK -> "Break "+n+" blocks.";
            case RETRIEVAL -> "Turn in required items (Items editor).";
        };
    }
    private String status(){
        if(draft==null)return initializationError;
        if(saving)return "Saving objective...";
        if(stale)return message;
        if(!editable())return draft.validate().message();
        if(!message.isEmpty())return message;
        Result r=draft.validate();if(!r.valid())return r.message();
        if(draft.isDirty()){r=draft.validateForSave();return r.valid()?"Draft valid - ready to save.":r.message();}
        return "No unsaved changes.";
    }
    @Override public void render(DrawContext c,int mouseX,int mouseY,float delta){
        double mx=(mouseX-offsetX)/scale,my=(mouseY-offsetY)/scale;
        clampScroll();
        c.getMatrices().push();c.getMatrices().translate(offsetX,offsetY,0);c.getMatrices().scale(scale,scale,1);
panel(c,0,0,W,H,CREAM);

// Striped red header.
c.fill(4,4,456,42,RED);

for(int y=4;y<42;y+=7){
    c.fill(4,y,456,Math.min(y+2,42),0xFFF16E45);
}

// Pixel-style Pokeball.
c.fill(14,14,24,32,INK);
c.fill(10,18,28,28,INK);
c.fill(12,16,26,30,INK);

c.fill(14,16,24,22,RED);
c.fill(12,18,26,22,RED);

c.fill(12,24,26,28,WHITE);
c.fill(14,28,24,30,WHITE);

c.fill(16,20,22,26,INK);
c.fill(18,22,20,24,WHITE);

c.drawText(
    textRenderer,
    Text.literal("EDIT QUEST OBJECTIVE")
        .formatted(net.minecraft.util.Formatting.BOLD),
    34,19,0xFFFFFFFF,false
);

// Quest information panel.
String periodKey = draft == null
    ? ""
    : safe(draft.getPeriod()).toLowerCase(Locale.ROOT);

int periodFill = switch(periodKey){
    case "daily" -> 0xFF83C56C;
    case "weekly" -> 0xFF91C9E6;
    case "event" -> 0xFFF5CA62;
    default -> LIGHT_BLUE;
};

int periodBorder = switch(periodKey){
    case "daily" -> 0xFF407B42;
    case "weekly" -> 0xFF477DA2;
    case "event" -> 0xFFB68038;
    default -> BLUE;
};

int periodLight = switch(periodKey){
    case "daily" -> 0xFFC1E5AC;
    case "weekly" -> 0xFFC7E7F5;
    case "event" -> 0xFFFFE6A1;
    default -> 0xFFC5E5F3;
};

c.fill(12,46,448,74,periodBorder);
c.fill(14,48,446,72,periodLight);
c.fill(16,50,444,70,periodFill);

c.drawText(
    textRenderer,
    Text.literal(fit(questTitle,230))
        .formatted(net.minecraft.util.Formatting.BOLD),
    20,57,INK,false
);

if(draft!=null){
    right(
        c,
        fit(periodKey.toUpperCase(Locale.ROOT)+" | "+
            (draft.wasOriginallyEnabled()?"ENABLED":"DISABLED"),180),
        440,57,INK
    );

    c.drawText(
        textRenderer,
        Text.literal("OBJECTIVE")
            .formatted(net.minecraft.util.Formatting.BOLD),
        16,78,INK,false
    );

    c.drawText(
        textRenderer,
        Text.literal("REQUIRED")
            .formatted(net.minecraft.util.Formatting.BOLD),
        344,78,INK,false
    );

            dropdown.renderButton(c,textRenderer,draft.getObjective().getLabel(),editable(),mx,my);
    
panel(c,344,90,100,22,editable()?0xFF000000:DISABLED);

if(quantity==null)
    text(c,fit(draft.getRequiredText(),84),352,97,INK);

if(draft.isBattle()){

    winModeButton(
        c,"TOTAL WINS","TOTAL",
        16,116,210,16
    );

    winModeButton(
        c,"CONSECUTIVE WINS","CONSECUTIVE",
        234,116,210,16
    );

}else{

    c.drawText(
        textRenderer,
        Text.literal("CONDITION GROUPS")
            .formatted(net.minecraft.util.Formatting.BOLD),
        16,120,INK,false
    );
}

if(catching()){

    if(!draft.isBattle()){
        right(
            c,
            draft.getGroupCount()+"/"
                +QuestObjectiveValidator.MAX_GROUPS
                +" groups | "
                +draft.getTotalValues()+"/"
                +QuestObjectiveValidator.MAX_TOTAL_VALUES
                +" values",
            444,120,BLUE
        );
    }
                match(c,"ANY (OR)",16,"ANY",mx,my);match(c,"ALL (AND)",234,"ALL",mx,my);
                borderedPanel(c,16,LIST_Y,428,100,BLUE,0xFFC5E5F3,0xFFFFFFFF);
                if(draft.getGroupCount()==0){

    if(draft.isWildBattle()){

        center(
            c,
            "Any wild Pokemon qualifies.",
            230,195,BLUE
        );

        center(
            c,
            "Add conditions to restrict eligible opponents.",
            230,211,MUTED
        );

    }else{

        center(
            c,
            "Any Pokemon species qualifies.",
            230,202,BLUE
        );
    }
}
                for(int row=0;row<VISIBLE&&scroll+row<draft.getGroupCount();row++){
                    int i=scroll+row,y=LIST_Y+3+row*ROW_H;ConditionGroup g=draft.getGroup(i);
                    c.fill(20,y,432,y+30,ROW);
                    text(c,"GROUP "+(i+1)+" - "+g.kind().name()+" ("+g.values().size()+")",26,y+4,BLUE);
                    text(c,fit(summary(g),290),26,y+17,INK);
                    button(c,"EDIT",326,y+4,48,22,editable(),mx,my);button(c,"X",380,y+4,46,22,editable(),mx,my);
                }
                c.fill(436,LIST_Y+3,441,LIST_Y+97,DISABLED);
                if(maxScroll()>0){int h=94*VISIBLE/draft.getGroupCount();int y=LIST_Y+3+(94-h)*scroll/maxScroll();c.fill(436,y,441,y+h,BLUE);}
}else if(draft.isTrainerBattle()){

    trainerModeButton(
        c,"ANY TRAINER",false,
        16,134,210,20
    );

    trainerModeButton(
        c,"SPECIFIC TRAINER",true,
        234,134,210,20
    );

    borderedPanel(
        c,16,158,428,126,
        BLUE,0xFFC5E5F3,0xFFFFFFFF
    );

    if("*".equals(draft.getTrainerTarget())){

        center(
            c,
            "ANY TRAINER QUALIFIES",
            230,200,BLUE
        );

        center(
            c,
            "Victories against any NPC trainer count.",
            230,218,INK
        );

}else{

    text(
        c,"TRAINER SOURCE",
        26,164,INK
    );

    trainerSourceButton(
        c,"ANY SOURCE","ANY",
        26,176,132,18
    );

    trainerSourceButton(
        c,"RCT","RCT",
        164,176,132,18
    );

    trainerSourceButton(
        c,"TBCS","TBCS",
        302,176,132,18
    );

    text(
        c,"TRAINER ID",
        26,196,INK
    );

panel(
    c,26,206,316,22,
    editable()?0xFF000000:DISABLED
);

button(
    c,"BROWSE",
    350,206,84,22,
    editable()&&QuestTrainerClient.canRequest()
        ||editable()&&QuestTrainerClient.isReady()
        ||editable()&&QuestTrainerClient.isLoading(),
    mx,my
);

    text(
        c,"DISPLAY NAME (OPTIONAL)",
        26,238,INK
    );

    panel(
        c,26,248,408,22,
        editable()?0xFF000000:DISABLED
    );

    if(trainerIdField==null){

        text(
            c,
            fit(draft.getTrainerTarget(),300),
            30,213,INK
        );
    }

    if(trainerNameField==null){

        text(
            c,
            fit(draft.getTrainerDisplayName(),392),
            30,255,INK
        );
    }

    center(
        c,
        "Trainer ID must match the selected source.",
        230,274,MUTED
    );
}

}else{

    borderedPanel(
        c,16,134,428,124,
        BLUE,0xFFC5E5F3,0xFFFFFFFF
    );

    if(draft.isBattle()){

        boolean consecutive =
            "CONSECUTIVE".equals(
                draft.getWinCondition()
            );

        center(
            c,
            consecutive
                ?"CONSECUTIVE BATTLE WINS"
                :"TOTAL BATTLE WINS",
            230,174,BLUE
        );

        center(
            c,
            consecutive
                ?"Qualifying losses reset your win streak."
                :"Qualifying victories accumulate progress.",
            230,192,INK
        );

        center(
            c,
            "Capturing Pokemon does not count as a win.",
            230,210,MUTED
        );

    }else{

        center(
            c,
            draft.getObjective()==Objective.RETRIEVAL
                ?"EDIT REQUIREMENTS USING ITEMS"
                :"NO POKEMON CONDITIONS REQUIRED",
            230,180,BLUE
        );

        center(
            c,
            "This objective uses a required quantity.",
            230,198,MUTED
        );
    }
}
            
            if(draft.isWildBattle()){

    text(
        c,
        "CONDITION GROUPS",
        16,260,INK
    );

    right(
        c,
        draft.getGroupCount()+"/"
            +QuestObjectiveValidator.MAX_GROUPS
            +" groups | "
            +draft.getTotalValues()+"/"
            +QuestObjectiveValidator.MAX_TOTAL_VALUES
            +" values",
        444,260,BLUE
    );

    button(
        c,"+ ADD CONDITION GROUP",
        16,271,428,16,
        editable()&&draft.canAddGroup(),
        mx,my
    );

}else if(!draft.isTrainerBattle()){

    button(
        c,"+ ADD CONDITION GROUP",
        16,264,428,20,
        editable()&&draft.canAddGroup(),
        mx,my
    );
}
            // Objective preview panel.
borderedPanel(c,16,290,428,36,BLUE,0xFFC5E5F3,0xFFFFFFFF);

c.drawText(
    textRenderer,
    Text.literal("OBJECTIVE PREVIEW")
        .formatted(net.minecraft.util.Formatting.BOLD),
    25,297,INK,false
);

text(c,fit(preview(),410),25,310,INK);
        }else{panel(c,16,90,428,168,WHITE);int y=104;for(var line:textRenderer.wrapLines(Text.literal(safe(initializationError)),396)){if(y>242)break;c.drawText(textRenderer,line,28,y,INK,false);y+=12;}}
text(c,fit(status(),428),16,332,error||!editable()||(draft!=null&&!draft.validate().valid())?DARK_RED:BLUE);

button(c,"BACK",16,346,100,22,!saving,mx,my);
button(c,"FULL PREVIEW",124,346,118,22,draft!=null,mx,my);
button(c,"SAVE OBJECTIVE",314,346,130,22,canSave(),mx,my);
        if(dropdown!=null&&modal==Modal.NONE)dropdown.renderMenu(c,textRenderer,draft.getObjective().name(),mx,my);
        if(modal!=Modal.NONE)renderModal(c,mx,my);
       c.getMatrices().pop();

if (quantity != null && quantity.visible) {
    quantity.render(c, mouseX, mouseY, delta);
}

if(dropdown==null||!dropdown.isExpanded()){

    if(trainerIdField!=null&&trainerIdField.visible){
        trainerIdField.render(c,mouseX,mouseY,delta);
    }

    if(trainerNameField!=null&&trainerNameField.visible){
        trainerNameField.render(c,mouseX,mouseY,delta);
    }
}
    }
private void match(DrawContext c,String title,int x,String mode,double mx,double my){
    boolean selected = mode.equals(draft.getMatchMode());

    int fill = !editable()
        ? DISABLED
        : selected ? GOLD : LIGHT_BLUE;

    borderedPanel(
        c,x,134,210,20,
        QuestUiStyle.shade(fill,0.65f),
        QuestUiStyle.shade(fill,1.15f),
        fill
    );

    center(c,title,x+105,140,editable()?INK:MUTED);
}
    private void renderModal(DrawContext c,double mx,double my){
        c.fill(0,0,W,H,0x99000000);panel(c,42,70,376,210,CREAM);
        String heading=switch(modal){case ADD->"ADD CONDITION GROUP";case REMOVE->"REMOVE CONDITION GROUP?";case DISCARD->"DISCARD UNSAVED CHANGES?";case PREVIEW->"FULL OBJECTIVE PREVIEW";default->"";};
        center(c,heading,230,84,BLUE);
        if(modal==Modal.ADD){
            center(c,"Choose which Pokemon condition to add.",230,112,INK);
            button(c,"POKEMON SPECIES",64,136,332,28,true,mx,my);button(c,"POKEMON TYPES",64,174,332,28,true,mx,my);
        }else if(modal==Modal.PREVIEW){
            var lines=textRenderer.wrapLines(Text.literal(safe(preview())),344);
            previewScroll=Math.max(0,Math.min(previewScroll,Math.max(0,lines.size()-10)));
            for(int i=0;i<10&&i+previewScroll<lines.size();i++)c.drawText(textRenderer,lines.get(i+previewScroll),58,108+i*12,INK,false);
            right(c,"Scroll: "+(previewScroll+1)+"/"+Math.max(1,lines.size()-9),402,232,BLUE);
        }else{
            center(c,modal==Modal.REMOVE?"Remove group "+(removeIndex+1)+" from this draft?":"Your local objective edits will be lost.",230,132,INK);
            button(c,modal==Modal.REMOVE?"REMOVE":"DISCARD",254,244,142,24,true,mx,my);
        }
        button(c,modal==Modal.PREVIEW?"CLOSE":"CANCEL",64,244,142,24,true,mx,my);
    }
    private void openTrainerSelector(){

    if(!editable()
            ||!specificTrainer()
            ||client==null
            ||client.player==null
            ||finished
            ||saving
            ||modal!=Modal.NONE){

        return;
    }

    clearInputFocus();

    client.setScreen(
        new QuestTrainerSelector(
            this,
            draft.getTrainerTarget(),
            draft.getTrainerSource(),
            entry->{

                Result result =
                    draft.selectRegisteredTrainer(
                        entry.id(),
                        entry.source()
                    );

                report(result);
            }
        )
    );
}

private void openSelector(ConditionKind kind,int index){
        if(!editable()||!catching()||client==null)return;
        int limit=index<0?draft.getNewGroupCapacity():draft.getGroupCapacity(index);
        if(limit<1){error=true;message="No remaining condition capacity.";show(Modal.NONE);return;}
        List<String> initial=index<0?List.of():draft.getGroup(index).values();
        show(Modal.NONE);
        java.util.function.Consumer<List<String>> callback=values->{
            Result result=index<0?draft.addGroup(kind,values):draft.replaceGroup(index,kind,values);
            report(result);if(result.valid()&&index<0)scroll=maxScroll();clampScroll();
        };
        try{client.setScreen(kind==ConditionKind.SPECIES?new QuestSpeciesSelector(this,initial,limit,callback):new QuestTypeSelector(this,initial,limit,callback));}
        catch(IllegalArgumentException ex){error=true;message=Objects.toString(ex.getMessage(),"Cannot open selector.");}
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        if(finished)return false;if(saving)return true;double mx=(x-offsetX)/scale,my=(y-offsetY)/scale;
        if(modal!=Modal.NONE){
            if(b!=0)return true;
            if(hit(mx,my,64,244,142,24)){show(Modal.NONE);return true;}
            if(modal==Modal.ADD){if(hit(mx,my,64,136,332,28))openSelector(ConditionKind.SPECIES,-1);else if(hit(mx,my,64,174,332,28))openSelector(ConditionKind.TYPE,-1);}
            else if(hit(mx,my,254,244,142,24)){if(modal==Modal.DISCARD)exit();else if(modal==Modal.REMOVE){report(draft.removeGroup(removeIndex));clampScroll();show(Modal.NONE);}}
            return true;
        }
        if(dropdown!=null&&dropdown.mouseClicked(mx,my,b,editable(),draft.getObjective().name())){clearInputFocus();return true;}
        if(b==0){
if(hit(mx,my,16,346,100,22)){close();return true;}
if(hit(mx,my,314,346,130,22)){saveObjective();return true;}
if(draft!=null&&hit(mx,my,124,346,118,22)){show(Modal.PREVIEW);return true;}
            if(editable()&&draft.isBattle()){

    if(hit(mx,my,16,116,210,16)){
        clearInputFocus();
        report(draft.setWinCondition("TOTAL"));
        return true;
    }

    if(hit(mx,my,234,116,210,16)){
        clearInputFocus();
        report(draft.setWinCondition("CONSECUTIVE"));
        return true;
    }
}
if(editable()&&draft.isTrainerBattle()){
    if(specificTrainer()){

        if(hit(mx,my,350,206,84,22)){

            if(QuestTrainerClient.canRequest()
                    ||QuestTrainerClient.isReady()
                    ||QuestTrainerClient.isLoading()){

                openTrainerSelector();
            }

            return true;
        }

        if(hit(mx,my,26,176,132,18)){

            clearInputFocus();
            report(draft.setTrainerSource("ANY"));
            return true;
        }

        if(hit(mx,my,164,176,132,18)){

            clearInputFocus();
            report(draft.setTrainerSource("RCT"));
            return true;
        }

        if(hit(mx,my,302,176,132,18)){

            clearInputFocus();
            report(draft.setTrainerSource("TBCS"));
            return true;
        }
    }
    if(hit(mx,my,16,134,210,20)){

        report(draft.setTrainerTarget("*"));

        syncTrainerFields();
        updateFocus();

        return true;
    }

    if(hit(mx,my,234,134,210,20)){

        if("*".equals(draft.getTrainerTarget())){
            report(draft.setTrainerTarget(""));
        }

        syncTrainerFields();
        updateFocus();

        return true;
    }
}
            if(editable()&&catching()){
                if(hit(mx,my,16,134,210,20)){clearInputFocus();report(draft.setMatchMode("ANY"));return true;}
                if(hit(mx,my,234,134,210,20)){clearInputFocus();report(draft.setMatchMode("ALL"));return true;}
                int addGroupY =
    draft.isWildBattle()?271:264;

int addGroupHeight =
    draft.isWildBattle()?16:20;

if(
    hit(mx,my,16,addGroupY,428,addGroupHeight)
    &&draft.canAddGroup()
){
    show(Modal.ADD);
    return true;
}
                for(int row=0;row<VISIBLE&&scroll+row<draft.getGroupCount();row++){
                    int i=scroll+row,ry=LIST_Y+3+row*ROW_H;
                    if(hit(mx,my,326,ry+4,48,22)){openSelector(draft.getGroup(i).kind(),i);return true;}
                    if(hit(mx,my,380,ry+4,46,22)){removeIndex=i;show(Modal.REMOVE);return true;}
                }
            }
            boolean quantityHit =
    quantity!=null
    &&hit(mx,my,344,90,100,22);

boolean trainerIdHit =
    trainerIdField!=null
    &&trainerIdField.visible
    &&hit(mx,my,26,206,316,22);

boolean trainerNameHit =
    trainerNameField!=null
    &&trainerNameField.visible
    &&hit(mx,my,26,248,408,22);

if(!quantityHit&&!trainerIdHit&&!trainerNameHit){
    clearInputFocus();
}
        }
        return super.mouseClicked(x,y,b);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(modal!=Modal.NONE){if(modal==Modal.PREVIEW&&vertical!=0)previewScroll=Math.max(0,previewScroll+(vertical>0?-1:1));return true;}
        if(dropdown!=null&&dropdown.mouseScrolled(vertical))return true;
        if(catching()&&hit((x-offsetX)/scale,(y-offsetY)/scale,16,LIST_Y,428,100)&&vertical!=0){scroll+=vertical>0?-1:1;clampScroll();return true;}
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(saving)return true;
        if(modal!=Modal.NONE){if(key==GLFW.GLFW_KEY_ESCAPE)show(Modal.NONE);else if(modal==Modal.PREVIEW){if(key==GLFW.GLFW_KEY_UP)previewScroll=Math.max(0,previewScroll-1);if(key==GLFW.GLFW_KEY_DOWN)previewScroll++;}return true;}
        if(dropdown!=null){

    if(dropdown.keyPressed(key))
        return true;

    if(dropdown.isExpanded())
        return true;
}

if(stale&&key!=GLFW.GLFW_KEY_ESCAPE){
    return true;
}
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean charTyped(char chr,int modifiers){if(saving||stale||modal!=Modal.NONE||(dropdown!=null&&dropdown.isExpanded()))return true;return super.charTyped(chr,modifiers);}
    @Override public void close(){if(finished||saving)return;if(draft!=null&&draft.isDirty())show(Modal.DISCARD);else exit();}
    private void exit(){finished=true;if(client!=null){if(stale)parent.requireRefresh();client.setScreen(parent);}}
    private boolean canSave(){return editable()&&modal==Modal.NONE&&draft.canSave()&&System.nanoTime()-lastRequest>=600_000_000L;}
    private void saveObjective(){
        if(!canSave()||client==null||client.player==null)return;
        if(!ClientPlayNetworking.canSend(AdminEditPayload.ID)){error=true;message="Admin networking unavailable.";return;}
        saving=true;requestStarted=System.nanoTime();lastRequest=requestStarted;
        if(dropdown!=null)dropdown.close();updateFocus();
        try{ClientPlayNetworking.send(QuestAdminNetworking.editPayload(draft.buildSaveRequest()));}
        catch(RuntimeException ex){markStale("Save result unknown. Return and refresh.");}
    }
    private void markStale(String reason){saving=false;stale=true;error=true;message=reason;if(dropdown!=null)dropdown.close();updateFocus();}
    public void applyAdminData(AdminData data){
        if(finished)return;
        boolean pending=saving;saving=false;
        parent.applyAdminData(data);
        if(draft==null)return;
        QuestDefinition latest=data.quests().stream().filter(q->q!=null&&draft.getQuestId().equals(q.id)).findFirst().orElse(null);
        if(pending&&data.success()&&draft.getQuestId().equals(data.selectedQuestId())&&"Quest objective saved.".equals(data.message())&&latest!=null){stale=false;exit();return;}
        if(latest==null||!draft.getExpectedRevision().equals(QuestAdminNetworking.revision(latest))){markStale("Quest changed. Return and refresh.");return;}
        if(pending){markStale(data.message()==null||data.message().isBlank()?"Unexpected save response. Return and refresh.":data.message());return;}
        updateFocus();
    }
    @Override public void tick(){super.tick();if(saving&&System.nanoTime()-requestStarted>=5_000_000_000L)markStale("Save result unknown. Return and refresh.");}
    @Override public boolean shouldPause(){return false;}
}
