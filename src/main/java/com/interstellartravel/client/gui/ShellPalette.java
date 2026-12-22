package com.interstellartravel.client.gui;

import com.interstellartravel.ShellMaterials;
import net.minecraft.client.gui.*;
import java.awt.Color;
import java.io.IOException;

public final class ShellPalette extends GuiScreen {
    private final String material;
    private final GuiTextField[] fields=new GuiTextField[3];
    private float hue,saturation,value;
    private int rgb,left,top,drag;
    private boolean valid=true;

    public ShellPalette(String key){
        material=key;
        rgb=ShellMaterials.color(key);
        readColor();
    }
    private void readColor(){
        float[] hsv=Color.RGBtoHSB(rgb>>16,(rgb>>8)&255,rgb&255,null);
        if(hsv[1]>0)hue=hsv[0];
        saturation=hsv[1];
        value=hsv[2];
    }
    public void initGui(){
        left=width/2-112;
        top=height/2-88;
        for(int i=0;i<3;i++){
            fields[i]=new GuiTextField(i,fontRenderer,left+180,top+42+i*23,36,16);
            fields[i].setMaxStringLength(3);
        }
        writeFields();
        buttonList.add(new GuiButton(0,left,top+150,70,20,"保存材料"));
        buttonList.add(new GuiButton(1,left+77,top+150,70,20,"移除材料"));
        buttonList.add(new GuiButton(2,left+154,top+150,70,20,"取消"));
    }
    private void writeFields(){
        valid=true;
        for(int i=0;i<3;i++)fields[i].setText(Integer.toString((rgb>>(16-8*i))&255));
    }
    public void drawScreen(int x,int y,float time){
        drawDefaultBackground();
        drawRect(left-9,top-9,left+233,top+179,0xff192330);
        GuiTypography.shadow(fontRenderer,"火箭外壳材料 · 主色",left,top,0xffffff);
        net.minecraft.client.renderer.GlStateManager.enableBlend();
        net.minecraft.client.renderer.GlStateManager.blendFunc(770,771);
        for(int layer=0;layer<2;layer++){
            int tint=layer==0?rgb:0xffffff;
            net.minecraft.client.renderer.GlStateManager.color((tint>>16)/255f,((tint>>8)&255)/255f,(tint&255)/255f,1);
            String file=layer==0?"rocket_part_body":"rocket_shell_trim";
            mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("interstellar_travel","textures/items/"+file+".png"));
            drawModalRectWithCustomSizedTexture(left+188,top,0,0,32,32,32,32);
        }
        net.minecraft.client.renderer.GlStateManager.color(1,1,1,1);
        net.minecraft.client.renderer.GlStateManager.disableBlend();
        GuiTypography.shadow(fontRenderer,fontRenderer.trimStringToWidth(material,182),left,top+15,0xacc6dc);
        for(int j=0;j<100;j++){
            for(int i=0;i<128;i+=2)
                drawRect(left+i,top+34+j,left+i+2,top+35+j,Color.HSBtoRGB(hue,i/126f,1-j/99f));
            drawRect(left+134,top+34+j,left+148,top+35+j,Color.HSBtoRGB(j/99f,1,1));
        }
        int a=left+Math.round(saturation*127),b=top+34+Math.round((1-value)*99);
        drawRect(a-2,b-2,a+3,b+3,0xff000000);
        drawRect(a-1,b-1,a+2,b+2,0xffffffff);
        int h=top+34+Math.round(hue*99);
        drawRect(left+132,h,left+150,h+1,0xffffffff);
        for(int i=0;i<3;i++){
            GuiTypography.shadow(fontRenderer,"RGB".substring(i,i+1),left+161,top+46+i*23,0xffffff);
            fields[i].drawTextBox();
        }
        drawRect(left+159,top+112,left+221,top+126,0xff000000|rgb);
        GuiTypography.shadow(fontRenderer,valid?String.format("#%06X",rgb):"输入 0–255",left+160,top+130,valid?0xffffff:0xff8877);
        buttonList.get(0).enabled=valid;
        super.drawScreen(x,y,time);
    }
    private void pick(int x,int y){
        float vertical=Math.max(0,Math.min(1,(y-top-34)/99f));
        if(drag==1){
            saturation=Math.max(0,Math.min(1,(x-left)/127f));
            value=1-vertical;
        }else if(drag==2)hue=vertical;
        else return;
        rgb=Color.HSBtoRGB(hue,saturation,value)&0xffffff;
        writeFields();
    }
    protected void mouseClicked(int x,int y,int button)throws IOException{
        super.mouseClicked(x,y,button);
        for(GuiTextField field:fields)field.mouseClicked(x,y,button);
        drag=0;
        if(button==0 && y>=top+34 && y<top+134){
            if(x>=left && x<left+128)drag=1;
            if(x>=left+134 && x<left+148)drag=2;
            pick(x,y);
        }
    }
    protected void mouseClickMove(int x,int y,int button,long elapsed){pick(x,y);}
    protected void mouseReleased(int x,int y,int button){drag=0;}
    protected void keyTyped(char ch,int key)throws IOException{
        if(key==1){mc.displayGuiScreen(null);return;}
        for(GuiTextField field:fields)field.textboxKeyTyped(ch,key);
        int next=0;
        for(GuiTextField field:fields){
            String text=field.getText();
            if(!text.matches("[0-9]{1,3}")||Integer.parseInt(text)>255){valid=false;return;}
            next=next*256+Integer.parseInt(text);
        }
        valid=true;
        rgb=next;
        readColor();
    }
    protected void actionPerformed(GuiButton button){
        if(button.id!=2)mc.player.sendChatMessage("/itshell "+material+" "+(button.id==0?Integer.toString(rgb):"remove"));
        mc.displayGuiScreen(null);
    }
}
