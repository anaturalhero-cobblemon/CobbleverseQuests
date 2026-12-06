
package com.cobbleverse.quests.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import java.util.Locale;

final class QuestUiStyle {
    private QuestUiStyle() {}

    static int shade(int c,float factor) {
        return 0xff000000
            | (Math.min(255,(int)(((c>>16)&255)*factor))<<16)
            | (Math.min(255,(int)(((c>>8)&255)*factor))<<8)
            | Math.min(255,(int)((c&255)*factor));
    }

    static String fit(TextRenderer font,String s,int width) {
        if(s==null)return "";
        if(font.getWidth(s)<=width)return s;
        return font.trimToWidth(
            s,Math.max(0,width-font.getWidth("..."))
        )+"...";
    }

    static String itemName(String id) {
        Identifier key=Identifier.tryParse(id);
        return key!=null && Registries.ITEM.containsId(key)
            ? Registries.ITEM.get(key).getDefaultStack().getName().getString()
            : id;
    }

    static void button(
        DrawContext c,TextRenderer font,String label,
        int x,int y,int w,int h,int fill,boolean enabled
    ) {
        int f=enabled?fill:0xffd5d8d4;
        c.fill(x,y,x+w,y+h,shade(f,.65f));
        c.fill(x+1,y+1,x+w-1,y+h-1,shade(f,1.15f));
        c.fill(x+3,y+3,x+w-3,y+h-3,f);

        String t=fit(font,label,w-8);
        c.drawText(
            font,t,x+(w-font.getWidth(t))/2,
            y+(h-8)/2,0xff403d45,false
        );
    }

    static void borderedPanel(
        DrawContext c,int x,int y,int w,int h,
        int outer,int inner,int fill
    ) {
        c.fill(x,y,x+w,y+h,outer);
        c.fill(x+1,y+1,x+w-1,y+h-1,inner);
        c.fill(x+3,y+3,x+w-3,y+h-3,fill);
    }

    static void header(
        DrawContext c,TextRenderer font,
        String title,int x,int y,int w
    ) {
        c.fill(x,y,x+w,y+38,0xffe55a39);

        for(int yy=y;yy<y+38;yy+=7){
            c.fill(
                x,yy,x+w,Math.min(yy+2,y+38),
                0xfff16e45
            );
        }

        int px=x+6,py=y+10;

        c.fill(px+4,py,px+14,py+18,0xff403d45);
        c.fill(px+2,py+2,px+16,py+16,0xff403d45);
        c.fill(px,py+4,px+18,py+14,0xff403d45);

        c.fill(px+4,py+2,px+14,py+8,0xffe55a39);
        c.fill(px+2,py+4,px+16,py+8,0xffe55a39);

        c.fill(px+2,py+10,px+16,py+14,0xffffffff);
        c.fill(px+4,py+14,px+14,py+16,0xffffffff);

        c.fill(px+6,py+6,px+12,py+12,0xff403d45);
        c.fill(px+8,py+8,px+10,py+10,0xffffffff);

        c.drawText(
            font,
            Text.literal(fit(font,title,w-38))
                .formatted(Formatting.BOLD),
            x+30,y+15,0xffffffff,false
        );
    }

    static void periodBanner(
        DrawContext c,TextRenderer font,
        String title,String period,boolean enabled,
        int x,int y,int w
    ) {
        String key=period==null
            ? ""
            : period.toLowerCase(Locale.ROOT);

        int fill=switch(key){
            case "daily" -> 0xff83c56c;
            case "weekly" -> 0xff91c9e6;
            case "event" -> 0xfff5ca62;
            default -> 0xffa6c8d6;
        };

        int outer=switch(key){
            case "daily" -> 0xff407b42;
            case "weekly" -> 0xff477da2;
            case "event" -> 0xffb68038;
            default -> 0xff527c91;
        };

        int inner=switch(key){
            case "daily" -> 0xffc1e5ac;
            case "weekly" -> 0xffc7e7f5;
            case "event" -> 0xffffe6a1;
            default -> 0xffc5e5f3;
        };

        c.fill(x,y,x+w,y+28,outer);
        c.fill(x+2,y+2,x+w-2,y+26,inner);
        c.fill(x+4,y+4,x+w-4,y+24,fill);

        String state=key.toUpperCase(Locale.ROOT)
            +" | "+(enabled?"ENABLED":"DISABLED");

        int stateWidth=font.getWidth(state);

        c.drawText(
            font,
            Text.literal(fit(font,title,w-stateWidth-28))
                .formatted(Formatting.BOLD),
            x+8,y+11,0xff403d45,false
        );

        c.drawText(
            font,state,x+w-8-stateWidth,
            y+11,0xff403d45,false
        );
    }
}
