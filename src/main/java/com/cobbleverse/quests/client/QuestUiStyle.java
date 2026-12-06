package com.cobbleverse.quests.client;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
final class QuestUiStyle {
    private QuestUiStyle() {}
    static int shade(int c,float factor) {return 0xff000000 | (Math.min(255,(int)(((c>>16)&255)*factor))<<16) | (Math.min(255,(int)(((c>>8)&255)*factor))<<8) | Math.min(255,(int)((c&255)*factor));}
    static String fit(TextRenderer font,String s,int width) {if(s==null)return ""; if(font.getWidth(s)<=width)return s;return font.trimToWidth(s,Math.max(0,width-font.getWidth("...")))+"...";}
    static String itemName(String id) {Identifier key=Identifier.tryParse(id);return key!=null && Registries.ITEM.containsId(key)?Registries.ITEM.get(key).getDefaultStack().getName().getString():id;}
    static void button(DrawContext c,TextRenderer font,String label,int x,int y,int w,int h,int fill,boolean enabled) {int f=enabled?fill:0xffd5d8d4;c.fill(x,y,x+w,y+h,shade(f,.65f));c.fill(x+1,y+1,x+w-1,y+h-1,shade(f,1.15f));c.fill(x+3,y+3,x+w-3,y+h-3,f);String t=fit(font,label,w-8);c.drawText(font,t,x+(w-font.getWidth(t))/2,y+(h-8)/2,0xff403d45,false);}
}
