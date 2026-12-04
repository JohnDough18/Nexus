package com.skyblockmod.nexus;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Expandable radial navigation and a movable camera. */
public final class NexusScreen extends Screen {
    private static final class Node {
        final String label; final int icon; final double angle; final Node[] children;
        boolean open, clickable; double progress; double wx, wy; int x, y, radius; double fade;
        Node(String label, int icon, double angle, Node... children) {
            this.label=label; this.icon=icon; this.angle=angle; this.children=children;
        }
        boolean leaf() { return children.length==0; }
        void collapse() { open=false; for(Node n:children)n.collapse(); }
        boolean descendantsClosed() { for(Node n:children)if(n.progress>0)return false; return true; }
    }
    private final Node root = new Node("Core",-1,0,
        new Node("Foraging",0,-145,
            new Node("Trackers",3,-175,new Node("Axe Tracker",5,-205),new Node("Pet Tracker",6,-145)),
            new Node("Quality of Life",4,-105,new Node("Tree Detector",7,-155),new Node("Profit Tracker",13,-105),new Node("Gambling",14,-55))),
        new Node("General",1,-35,
            new Node("Quality of Life",4,-80),new Node("Trackers",3,-35),new Node("Notifications",8,10)),
        new Node("Settings",2,90,
            new Node("Appearance",9,35),new Node("HUD Editor",10,72),
            new Node("Controls",11,108),new Node("Data & Profiles",12,145)));
    private final java.util.ArrayList<Node> visible=new java.util.ArrayList<>();
    private double cameraX,cameraY,targetX,targetY,zoom=1;
    private boolean dragging;
    private long lastFrame;
    private Node detail;
    private final AppearanceEditor appearance = new AppearanceEditor();
    private final ModuleEditor moduleEditor = new ModuleEditor();
    private final HudEditor hudEditor=new HudEditor();
    private boolean hudEditing, hudFromModule, alertPreview, giftPreview;
    private boolean safeList;
    private int safeOffset;
    private Node safeDetail;
    private String safeMessage="All modules and settings, without artwork.";
    private final java.util.ArrayList<Node> safeEntries=new java.util.ArrayList<>();
    private void collectLeaves(Node n){if(n.leaf()){safeEntries.add(n);return;}for(Node child:n.children)collectLeaves(child);}
    private void openLeaf(Node n){detail=n;safeList=false;if(inAppearance())appearance.open();else if(inModule())moduleEditor.open(ModuleConfig.Module.byIcon(n.icon));else if(n.icon==10)openHud(false);}
    private void showList(String message){alertPreview=false;giftPreview=false;Gambling.cancelTest();visible.clear();dragging=false;safeDetail=null;detail=null;hudEditing=false;hudFromModule=false;appearance.cancel();moduleEditor.cancel();safeList=true;safeMessage=message;}
    private int safeRows(){return Math.max(0,(height-64)/22);}
    private void safeScroll(int amount){safeOffset=Math.max(0,Math.min(Math.max(0,(safeDetail==null?safeEntries.size():safeKeys().length)-safeRows()),safeOffset+amount));}
    private String[] safeKeys(){var m=ModuleConfig.Module.byIcon(safeDetail.icon);return m==ModuleConfig.Module.AXE?new String[]{"enabled","trackAxeLogs","trackAxeAbsorb","hudEnabled","hudInChat","hudInInventory","noticeEnabled"}:m==ModuleConfig.Module.TREE?new String[]{"enabled","detectHelix","detectFig","detectMangrove"}:m==ModuleConfig.Module.PROFIT?new String[0]:m==ModuleConfig.Module.GAMBLING?new String[]{"enabled","giftEnabled","mangoEnabled"}:new String[]{"enabled","hudEnabled"};}
    private static String safeLabel(String key){return switch(key){case "enabled"->"Enable module";case "trackAxeLogs"->"Logs Cut tracker";case "trackAxeAbsorb"->"Absorb tracker";case "hudEnabled"->"Show HUD";case "hudInChat"->"Show in chat";case "hudInInventory"->"Show in inventory";case "noticeEnabled"->"Notifications";case "giftEnabled"->"Tree Gift animation";case "mangoEnabled"->"Mango Dye animation";case "giftHideChat"->"Hide parsed summaries";case "detectHelix"->"Helix trees";case "detectFig"->"Fig trees";case "detectMangrove"->"Mangrove trees";default->key;};}
    private static boolean safeValue(ModuleConfig.Preferences p,String key){return switch(key){case "enabled"->p.enabled;case "trackAxeLogs"->p.trackAxeLogs;case "trackAxeAbsorb"->p.trackAxeAbsorb;case "hudEnabled"->p.hudEnabled;case "hudInChat"->p.hudInChat;case "hudInInventory"->p.hudInInventory;case "noticeEnabled"->p.noticeEnabled;case "giftEnabled"->p.giftEnabled;case "mangoEnabled"->p.mangoEnabled;case "giftHideChat"->p.giftHideChat;case "detectHelix"->p.detectHelix;case "detectFig"->p.detectFig;case "detectMangrove"->p.detectMangrove;default->false;};}
    private void drawSafeModule(GuiGraphicsExtractor g){
        int mid=width/2;plainButton(g,"< Module list",8,8,mid-2,29);plainButton(g,"Retry full settings",mid+2,8,width-8,29);
        var m=ModuleConfig.Module.byIcon(safeDetail.icon);var p=ModuleConfig.get(m);String[] keys=safeKeys();safeScroll(0);
        plainText(g,m.label+" | Basic settings",8,34,width-16);
        for(int i=0;i<safeRows()&&safeOffset+i<keys.length;i++){String key=keys[safeOffset+i];plainButton(g,safeLabel(key)+": "+(safeValue(p,key)?"ON":"OFF"),8,48+i*22,width-8,68+i*22);}
        if(keys.length==0)plainText(g,"Planned - no gameplay code.",8,50,width-16);
        plainText(g,safeMessage,8,height-12,width-16);
    }
    private void plainButton(GuiGraphicsExtractor g,String text,int l,int top,int r,int b){
        if(r<=l+2||b<=top+2)return;var p=sharedMenuPalette;g.fill(l,top,r,b,p.border());g.fill(l+1,top+1,r-1,b-1,p.panel());
        plainText(g,text,l+4,top+4,r-l-8,p.panel());
    }
    private void plainText(GuiGraphicsExtractor g,String text,int x,int y,int max){plainText(g,text,x,y,max,sharedMenuPalette.background());}
    private void plainText(GuiGraphicsExtractor g,String text,int x,int y,int max,int surface){if(max<=0)return;while(!text.isEmpty()&&font.width(text)>max)text=text.substring(0,text.length()-1);if(!text.isEmpty())g.text(font,text,x,y,MenuPalette.readable(sharedMenuPalette.text(),surface),true);}
    private void drawSafeList(GuiGraphicsExtractor g){
        updatePalette(Nexus.theme());g.fill(0,0,width,height,sharedMenuPalette.background());if(safeDetail!=null){drawSafeModule(g);return;}int mid=width/2;
        plainButton(g,"< Tree / retry art",8,8,mid-2,29);plainButton(g,"Retry drawings",mid+2,8,width-8,29);
        plainText(g,safeMessage,8,34,width-16);safeScroll(0);
        for(int i=0;i<safeRows()&&safeOffset+i<safeEntries.size();i++){
            Node n=safeEntries.get(safeOffset+i);var m=ModuleConfig.Module.byIcon(n.icon);
            String label=m!=null?m.path+" / "+m.label+(m==ModuleConfig.Module.PROFIT?" (Planned)":""):n.label;
            plainButton(g,label,8,48+i*22,width-8,68+i*22);
        }
        plainText(g,"Scroll for more | "+(safeEntries.isEmpty()?0:safeOffset+1)+"-"+Math.min(safeEntries.size(),safeOffset+safeRows())+" / "+safeEntries.size(),8,height-12,width-16);
    }
    private void safeClick(double x,double y){
        if(safeDetail!=null){
            if(y>=8&&y<29){Node n=safeDetail;safeDetail=null;safeOffset=0;if(x>=width/2){DrawGuard.retry();openLeaf(n);}else safeMessage="All modules and settings, without artwork.";return;}
            String[] keys=safeKeys();if(x>=8&&x<width-8&&y>=48&&y<48+safeRows()*22){int i=safeOffset+(int)(y-48)/22;if(i<keys.length){var m=ModuleConfig.Module.byIcon(safeDetail.icon);String key=keys[i];boolean ok=ModuleConfig.save(m,key,!safeValue(ModuleConfig.get(m),key));safeMessage=ok?"Saved | Scroll for more":"Not saved: check modules.json";}}return;
        }
        if(y>=8&&y<29){DrawGuard.retry();if(x<width/2){safeList=false;lastFrame=0;}else safeMessage="Drawing checks reset. Select a module.";return;}
        if(x<8||x>=width-8||y<48||y>=48+safeRows()*22)return;
        int index=safeOffset+(int)(y-48)/22;if(index<safeEntries.size())openLeaf(safeEntries.get(index));
    }
    private void openHud(boolean fromModule){hudFromModule=fromModule;hudEditing=true;hudEditor.open(fromModule?moduleEditor.module:null);}
    private void closeHud(){hudEditor.release();hudEditing=false;if(hudFromModule){moduleEditor.prefs=ModuleConfig.get(moduleEditor.module);}else detail=null;hudFromModule=false;}
    private boolean inModule() { return detail != null && ModuleConfig.Module.byIcon(detail.icon) != null; }
    private final AmbientParticles particles = new AmbientParticles();
    private boolean inAppearance() { return detail != null && detail.icon == 9; }
    private String hover;
    private String toggleNotice;
    private long toggleNoticeUntil;
    private static final Identifier CURSOR_SHADOW=Identifier.fromNamespaceAndPath("skyblockmod","textures/gui/cursor_shadow.png");
    private Node hoverNode;
    private static final Identifier MEDALLIONS=Identifier.fromNamespaceAndPath("skyblockmod","textures/gui/nexus_medallions.png");
    private static final int TILE=128, ATLAS_WIDTH=16*TILE, ATLAS_HEIGHT=12*TILE;
    private Nexus.Theme colorTheme;
    private MenuPalette sharedMenuPalette=MenuPalette.from(new Nexus.Theme());
    private int bg,edge,face,symbol,outer,branch,enabledColor;
    private void updatePalette(Nexus.Theme t) {
        if (colorTheme==t) return;
        bg=Nexus.color(t.background);edge=Nexus.color(t.borderColor);face=Nexus.color(t.coreColor);
        symbol=Nexus.color(t.iconColor);outer=Nexus.color(t.outerColor);branch=Nexus.color(t.branchColor);
        enabledColor=Nexus.color(t.enabledModuleColor);
        sharedMenuPalette=MenuPalette.from(t);
        colorTheme=t;
    }

    public NexusScreen() { super(Component.literal("Nexus")); ModuleConfig.reload(); collectLeaves(root); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta){if(!hudEditing&&!alertPreview)super.extractBackground(g,mouseX,mouseY,delta);}

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Minecraft 26.3 SDL: left=1, middle=2, right=3.
        if(alertPreview){if(event.button()==1){alertPreview=false;giftPreview=false;AxeTracker.cancelTest();Gambling.cancelTest();}return true;}
        if(safeList){if(event.button()==1&&!doubleClick)safeClick(event.x(),event.y());return true;}
        if(event.button()==1&&detail==null&&!hudEditing&&event.x()>=8&&event.x()<112&&event.y()>=8&&event.y()<32){showList("All modules and settings, without artwork.");return true;}
        if(event.button()==3 && detail==null && !hudEditing) {
            if(root.progress>0 && event.x()>=width-78 && event.y()<=28)return true;
            for(int i=visible.size()-1;i>=0;i--){
                Node n=visible.get(i);
                if(!n.clickable||n.fade<.95||!hit(event.x(),event.y(),n.x,n.y,n.radius+rim(n.radius,n.icon)+2))continue;
                var module=ModuleConfig.Module.byIcon(n.icon);
                if(module==ModuleConfig.Module.PROFIT){toggleNotice="Profit Tracker is planned";toggleNoticeUntil=System.nanoTime()+1_800_000_000L;return true;}
                if(module!=null && !doubleClick){
                    boolean ok=ModuleConfig.reload();
                    if(ok)ok=ModuleConfig.save(module,"enabled",!ModuleConfig.enabled(module));
                    toggleNotice=ok?module.label+(ModuleConfig.enabled(module)?" enabled":" disabled"):"Not saved: check modules.json";
                    toggleNoticeUntil=System.nanoTime()+1_800_000_000L;
                }
                return true;
            }
            return true;
        }
        if(event.button()!=1)return super.mouseClicked(event,doubleClick);
        if(hudEditing){hudEditor.click(event.x(),event.y());return true;}
        if(detail!=null) {
            if(event.x()>=8&&event.x()<=112&&event.y()>=8&&event.y()<=32) { appearance.cancel(); moduleEditor.cancel(); detail=null; }
            else if(inAppearance()) appearance.click(event.x(),event.y(),width,height,Nexus.theme());
            else if(inModule()) moduleEditor.click(event.x(),event.y());
            return true;
        }
        if(root.progress>0 && event.x()>=width-78&&event.y()<=28) { targetX=targetY=0; zoom=1; return true; }
        for(int i=visible.size()-1;i>=0;i--) {
            Node n=visible.get(i);
            if(n.clickable&&n.fade>=.95&&hit(event.x(),event.y(),n.x,n.y,n.radius+rim(n.radius,n.icon)+2)) {
                if(!doubleClick) {
                    if(n.leaf()){openLeaf(n);}
                    else if(n.open) { n.collapse(); if(n==root){targetX=targetY=0;zoom=1;} }
                    else n.open=true;
                }
                return true;
            }
        }
        dragging=Nexus.theme().dragPanning&&root.progress>0;
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(alertPreview)return true;
        if(hudEditing&&event.button()==1){hudEditor.drag(event.x(),event.y());return true;}
        if(inModule()&&event.button()==1) { moduleEditor.drag(event.x()); return true; }
        if(inAppearance()&&event.button()==1) { appearance.drag(event.x(),Nexus.theme()); return true; }
        if(dragging&&event.button()==1&&detail==null) {
            targetX= cameraX=clamp(cameraX-dx/zoom,-1800,1800);
            targetY= cameraY=clamp(cameraY-dy/zoom,-1800,1800);return true;
        }return super.mouseDragged(event,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(alertPreview)return true;
        if(event.button()==1){if(hudEditing){hudEditor.release();return true;}if(inAppearance())appearance.release(Nexus.theme());if(inModule())moduleEditor.release();dragging=false;return true;}return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        if(alertPreview)return true;
        if(safeList){safeScroll(vertical<0?1:vertical>0?-1:0);return true;}
        if(hudEditing)return true;
        if(inAppearance()){appearance.scroll(vertical,width,height);return true;}
        if(inModule()){moduleEditor.scroll(vertical);return true;}
        if(detail!=null||root.progress<=0)return true;
        Nexus.Theme t=Nexus.theme();
        double z=clamp(zoom*Math.exp(vertical*t.zoomSpeed),t.zoomMin,t.zoomMax);
        targetX=cameraX=clamp(cameraX+(mx-width/2.0)*(1/zoom-1/z),-1800,1800);
        targetY=cameraY=clamp(cameraY+(my-height/2.0)*(1/zoom-1/z),-1800,1800);
        zoom=z;return true;
    }
    private void animate(Node n,double elapsed,Nexus.Theme t) {
        for(Node child:n.children)animate(child,elapsed,t);
        double step=elapsed*1000/(n==root?t.animationDuration:t.subtreeAnimationDuration);
        if(n.open)n.progress=clamp(n.progress+step,0,1);
        else if(n.descendantsClosed())n.progress=clamp(n.progress-step,0,1);
    }
    private static double edge(double p,double zone) {
        if(p<0||p>1)return 0;
        if(p<zone)return -Math.pow((zone-p)/zone,1.5);
        if(p>1-zone)return Math.pow((p-1+zone)/zone,1.5);
        return 0;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float delta) {
        super.extractRenderState(g,mouseX,mouseY,delta);
        if(safeList){drawSafeList(g);return;}
        // A failure of a full page cannot leave stale hitboxes or trap the user.
        String page=hudEditing?"HUD editor":inAppearance()?"Appearance":inModule()?"Module: "+detail.label:detail!=null?"Detail: "+detail.label:"Navigation";
        if(!DrawGuard.draw(page,()->drawPage(g,mouseX,mouseY))){
            Node failedModule=inModule()?detail:null;
            showList("Drawing failed: "+page+". Choose a module or retry.");
            if(failedModule!=null){safeDetail=failedModule;safeOffset=0;safeMessage="Basic controls available | Scroll for more";}
            drawSafeList(g);
        }
    }
    private void drawPage(GuiGraphicsExtractor g,int mouseX,int mouseY){
        Nexus.Theme t=Nexus.theme();long now=System.nanoTime();
        double elapsed=lastFrame==0?0:Math.min(.05,(now-lastFrame)/1e9);lastFrame=now;
        animate(root,elapsed,t);
        zoom=clamp(zoom,t.zoomMin,t.zoomMax);
        if(detail==null&&root.open&&root.progress>.72&&!dragging&&t.edgePanning) {
            targetX+=edge(mouseX/(double)Math.max(1,width),t.edgeZone)*t.panSpeed*elapsed/zoom;
            targetY+=edge(mouseY/(double)Math.max(1,height),t.edgeZone)*t.panSpeed*elapsed/zoom;
        }
        targetX=clamp(targetX,-1800,1800);targetY=clamp(targetY,-1800,1800);
        double ease=1-Math.exp(-elapsed*t.cameraSmoothing);
        cameraX+=(targetX-cameraX)*ease;cameraY+=(targetY-cameraY)*ease;
        if(root.progress==0&&!root.open){cameraX=cameraY=targetX=targetY=0;zoom=1;}
        updatePalette(t);
        if(hudEditing){hudEditor.render(g);return;}
        if(alertPreview){if(giftPreview?Gambling.testActive():AxeTracker.testActive()){drawAlertPreview(g,t);return;}alertPreview=false;giftPreview=false;AxeTracker.cancelTest();Gambling.cancelTest();}
        int pageBackground=detail!=null?Nexus.color(t.menuBackground):bg;
        g.fill(0,0,width,height,pageBackground);
        if(inAppearance()) { appearance.render(g,width,height,t,elapsed); return; }
        DrawGuard.draw("menu particles",()->particles.render(g,0,0,width,height,t,pageBackground,elapsed));
        if(inModule()){moduleEditor.render(g,t,mouseX,mouseY);return;}
        if(detail!=null){var p=MenuPalette.from(t);drawDetail(g,p.background(),p.border(),p.panel(),MenuPalette.readable(p.text(),p.background()));return;}
        DrawGuard.draw("cursor shadow",()->cursorShadow(g,mouseX,mouseY,t));
        visible.clear();hover=null;hoverNode=null;
        int shortSide=Math.max(1,Math.min(width,height));
        int closedCore=Math.max(6,Math.min(t.coreRadius,(int)(shortSide*.21)));
        double nodeBase=Math.min(t.nodeRadius,shortSide*.105);
        int primaryRadius=Math.max(4,(int)Math.round(nodeBase*t.categoryIconScale));
        double fit=Math.max(1,shortSide/2.0-primaryRadius-rim(primaryRadius,0)-3);
        double ring=Math.min(fit,Math.max(t.branchLength,closedCore+primaryRadius+20));
        place(root,0,0,0,1,true,closedCore,nodeBase,ring,t);
        DrawGuard.draw("tree branches",()->drawBranches(g,root,t,bg,branch));
        for(Node n:visible){
            int extent=n.radius+rim(n.radius,n.icon)+3;
            if(n.fade<=0||n.x+extent<0||n.x-extent>width||n.y+extent<0||n.y-extent>height)continue;
            boolean over=n.clickable&&n.fade>=.95&&hit(mouseX,mouseY,n.x,n.y,n.radius+rim(n.radius,n.icon)+2);
            var module=ModuleConfig.Module.byIcon(n.icon);
            boolean enabled=module!=null&&ModuleConfig.enabled(module);
            int nodeEdge=enabled?mix(edge,enabledColor,t.enabledModuleStrength):edge;
            int nodeFace=enabled?mix(face,nodeEdge,t.enabledModuleStrength*.30):face;
            int nodeOuter=enabled?mix(outer,nodeEdge,t.enabledModuleStrength*.65):outer;
            medallion(g,n.x,n.y,n.radius,bg,mix(bg,nodeFace,n.fade),mix(bg,nodeEdge,n.fade),mix(bg,nodeOuter,n.fade),mix(bg,symbol,n.fade),over,n.open||enabled,n.icon,t);
            if(over){hover=n==root?(root.open?"Collapse":"Awaken the core"):n.label;hoverNode=n;}
        }
        plainButton(g,"Module list",8,8,112,32);
        if(root.progress>0){g.fill(width-77,8,width-8,27,mix(bg,edge,.6));g.fill(width-76,9,width-9,26,face);g.text(font,"Recenter",width-70,13,symbol,true);}
        if(toggleNotice!=null&&now<toggleNoticeUntil){int tx=Math.max(3,(width-font.width(toggleNotice))/2);g.text(font,toggleNotice,tx,Math.max(3,height-15),symbol,true);}
        if(hoverNode!=null){var m=ModuleConfig.Module.byIcon(hoverNode.icon);String hint=m==null?null:m==ModuleConfig.Module.PROFIT?"Planned | Open for details":(ModuleConfig.enabled(m)?"Enabled | Right-click to disable":"Disabled | Right-click to enable");tooltip(g,hover,hint,hoverNode.x,hoverNode.y-hoverNode.radius-12,bg,edge,symbol);}
    }
    private void cursorShadow(GuiGraphicsExtractor g,int x,int y,Nexus.Theme t){
        if(!t.cursorShadowEnabled||t.cursorShadowOpacity<=0||x<0||y<0||x>=width||y>=height)return;
        if(!DrawGuard.available("cursor shadow",CURSOR_SHADOW,128,128))return;
        int r=t.cursorShadowRadius, size=r*2;
        int tint=((int)Math.round(t.cursorShadowOpacity*255))<<24; // black, alpha only
        g.blit(RenderPipelines.GUI_TEXTURED,CURSOR_SHADOW,x-r,y-r,0,0,size,size,128,128,128,128,tint);
    }
    private void place(Node n,double wx,double wy,int depth,double fade,boolean clickable,int closedCore,double base,double ring,Nexus.Theme t) {
        n.wx=wx;n.wy=wy;n.fade=fade;n.clickable=clickable;
        n.x=(int)Math.round(width/2.0+(wx-cameraX)*zoom);n.y=(int)Math.round(height/2.0+(wy-cameraY)*zoom);
        double r=depth==0?closedCore*(1-(1-t.coreOpenScale)*smoothPhase(root.progress,0,.27)):base*t.categoryIconScale*(depth==1?1:depth==2?t.subcategoryIconScale:t.moduleIconScale);
        n.radius=Math.max(3,(int)Math.round(r*zoom));visible.add(n);
        double childFade=fade*smoothPhase(n.progress,n==root?.72:.65,1);
        if(n.progress<=0)return;
        double length=depth==0?ring:t.subtreeBranchLength;
        for(Node child:n.children){double a=Math.toRadians(child.angle);place(child,wx+Math.cos(a)*length,wy+Math.sin(a)*length,depth+1,childFade,clickable&&n.open,closedCore,base,ring,t);}
    }
    private void drawBranches(GuiGraphicsExtractor g,Node n,Nexus.Theme t,int bg,int color) {
        if(n.progress<=0)return;
        double growth=smoothPhase(n.progress,n==root?.27:0,n==root?.72:.65);
        for(Node child:n.children){
            if(growth>0&&n.fade>0){
                double dx=child.x-n.x,dy=child.y-n.y;
                double bend=t.branchCurvature*(child.angle<0?1:-1),nx=-dy*bend,ny=dx*bend;
                Curve c=new Curve(n.x,n.y,n.x+dx*.33+nx,n.y+dy*.33+ny,n.x+dx*.67-nx*.6,n.y+dy*.67-ny*.6,child.x,child.y);
                if(c.maxX()+3>=0&&c.minX()-3<=width&&c.maxY()+3>=0&&c.minY()-3<=height){
                    double end=curveEnd(c,child.radius+rim(child.radius,child.icon));
                    drawCurve(g,c,growth*end,mix(bg,color,n.fade),mix(bg,color,.32*n.fade),t);
                }
            }
            drawBranches(g,child,t,bg,color);
        }
    }
    private void drawDetail(GuiGraphicsExtractor g,int bg,int edge,int face,int symbol){
        plainButton(g,"< Back to tree",8,8,112,32);
        if(detail.icon==12){g.text(font,"Data & Profiles",120,16,symbol,true);drawGameData(g,symbol);return;}
        g.text(font,detail.label,Math.max(8,(width-font.width(detail.label))/2),height/2-24,symbol,true);
        String note=detail.icon==3||detail.icon==4||detail.icon==8?"No modules added to this category yet.":"Configuration will be added in a later update.";
        g.text(font,note,Math.max(8,(width-font.width(note))/2),height/2+4,symbol,true);
    }

    private void drawGameData(GuiGraphicsExtractor g,int ink){
        GameData.Snapshot data=GameData.latest();
        String[] rows=data==null?new String[]{"Live client data","No active world"}:new String[]{"Live client data (read only)",
            String.format(java.util.Locale.ROOT,"XYZ: %.1f / %.1f / %.1f",data.x(),data.y(),data.z()),
            String.format(java.util.Locale.ROOT,"Yaw: %.1f  Pitch: %.1f",data.yaw(),data.pitch()),
            "Main hand: "+data.mainHand().name()+" x"+data.mainHand().count(),
            "Off hand: "+data.offHand().name()+" x"+data.offHand().count(),
            "World session: "+data.session(),"Profiles / backups: planned"};
        int start=48;
        for(int i=0;i<rows.length&&start+i*14<height-10;i++){
            String line=rows[i];while(line.length()>0&&font.width(line)>width-20)line=line.substring(0,line.length()-1);
            g.text(font,line,10,start+i*14,ink,true);
        }
    }

    private static double smoothPhase(double t, double start, double end) {
        double p = clamp((t-start)/(end-start), 0, 1);
        return p*p*(3-2*p);
    }

    private static int rim(int r, int kind) {
        return Math.max(2, (int)Math.round(r * (kind < 0 ? 8.0/46 : 5.0/24)));
    }

    private static double curveEnd(Curve curve, int radius) {
        Point center = curve.at(1);
        double lo = 0, hi = 1;
        for (int i=0;i<18;i++) {
            double mid = (lo+hi)*0.5;
            Point p = curve.at(mid);
            if (Math.hypot(p.x-center.x,p.y-center.y) > radius) lo=mid;
            else hi=mid;
        }
        return hi;
    }

    /** Approximate a cubic with transformed rectangles, not individual pixel submissions. */
    private void drawCurve(GuiGraphicsExtractor g, Curve c, double progress, int color, int glow, Nexus.Theme t) {
        if(progress<=0)return;
        double length=Math.hypot(c.x1-c.x0,c.y1-c.y0)+Math.hypot(c.x2-c.x1,c.y2-c.y1)+Math.hypot(c.x3-c.x2,c.y3-c.y2);
        int steps=Math.max(1,(int)Math.ceil(Math.min(t.curveDetail,Math.max(4,length/9))*progress));
        if(t.branchGlow)drawCurvePass(g,c,progress,steps,glow,3f);
        drawCurvePass(g,c,progress,steps,color,1f);
    }
    private void drawCurvePass(GuiGraphicsExtractor g, Curve c, double progress, int steps, int color, float thickness) {
        Point prev=c.at(0);
        for(int i=1;i<=steps;i++) {
            Point next=c.at(progress*i/steps);
            if(Math.max(prev.x,next.x)+3>=0&&Math.min(prev.x,next.x)-3<=width&&Math.max(prev.y,next.y)+3>=0&&Math.min(prev.y,next.y)-3<=height)
                segment(g,prev,next,color,thickness);
            prev=next;
        }
    }
    private static void segment(GuiGraphicsExtractor g,Point a,Point b,int color,float thickness) {
        double dx=b.x-a.x,dy=b.y-a.y,length=Math.hypot(dx,dy);
        if(length<.01)return;
        var pose=g.pose();
        pose.pushMatrix();
        try {
            pose.translate(a.x,a.y);
            pose.rotate((float)Math.atan2(dy,dx));
            pose.translate(-.5f,-thickness/2f);
            pose.scale((float)length+1f,thickness);
            g.fill(0,0,1,1,color);
        } finally { pose.popMatrix(); }
    }
    /** Each icon is pre-rasterized into disjoint tintable masks. Palette changes remain live. */
    static void medallion(GuiGraphicsExtractor g,int x,int y,int r,int bg,int face,int edge,int outer,int symbol,boolean hovered,boolean opened,int kind,Nexus.Theme t) {
        if(kind < -1 || kind > 14 || !DrawGuard.available("medallion atlas",MEDALLIONS,ATLAS_WIDTH,ATLAS_HEIGHT) || !DrawGuard.draw("medallion atlas",()->atlasMedallion(g,x,y,r,bg,face,edge,outer,symbol,hovered,opened,kind,t))){
            // Text and simple fills keep every hitbox discoverable without texture assets.
            int extent=r+rim(r,kind);g.fill(x-extent,y-extent,x+extent+1,y+extent+1,edge);g.fill(x-r,y-r,x+r+1,y+r+1,face);
            String[] glyphs={"*","F","G","S","T","Q","A","D","V","N","P","H","C","I","$","G"};String glyph=kind>=-1&&kind<=14?glyphs[kind+1]:"?";
            var font=Minecraft.getInstance().font;g.text(font,glyph,x-font.width(glyph)/2,y-font.lineHeight/2,symbol,true);
        }
    }
    private static void atlasMedallion(GuiGraphicsExtractor g,int x,int y,int r,int bg,int face,int edge,int outer,int symbol,boolean hovered,boolean opened,int kind,Nexus.Theme t){
        int sourceRadius=46;
        int sourceExtent=sourceRadius+rim(sourceRadius,kind)+2;
        int destExtent=r+rim(r,kind)+2;
        int sourceSize=2*sourceExtent+1, destSize=2*destExtent+1;
        int u=(kind+1)*TILE+TILE/2-sourceExtent;
        int v=(hovered?6:0)*TILE+TILE/2-sourceExtent;
        mask(g,x,y,destExtent,destSize,u,v,sourceSize,bg);
        double strength=hovered?t.medallionHoverStrength:opened?t.medallionOpenStrength:0;
        mask(g,x,y,destExtent,destSize,u,v+TILE,sourceSize,mix(face,edge,strength));
        mask(g,x,y,destExtent,destSize,u,v+2*TILE,sourceSize,mix(edge,symbol,strength*.5));
        mask(g,x,y,destExtent,destSize,u,v+3*TILE,sourceSize,outer);
        mask(g,x,y,destExtent,destSize,u,v+4*TILE,sourceSize,symbol);
        if(hovered&&t.medallionGlowStrength>0)mask(g,x,y,destExtent,destSize,u,v+5*TILE,sourceSize,mix(bg,edge,t.medallionGlowStrength));
    }
    /** Reuse the approved icon atlas in gameplay without changing the tree's render path. */
    static void hudMedallion(GuiGraphicsExtractor g,int x,int y,int size,int kind,Nexus.Theme t,int accent,double opacity){
        if(opacity<=0||size<=0||kind < -1||kind>14||!DrawGuard.available("medallion atlas",MEDALLIONS,ATLAS_WIDTH,ATLAS_HEIGHT))return;
        DrawGuard.draw("medallion atlas",()->hudAtlas(g,x,y,size,kind,t,accent,opacity));
    }
    private static void hudAtlas(GuiGraphicsExtractor g,int x,int y,int size,int kind,Nexus.Theme t,int accent,double opacity){int u=(kind+1)*TILE,v=0;
        int[] colors={Nexus.color(t.hudPanelColor),Nexus.color(t.coreColor),accent,Nexus.color(t.outerColor),Nexus.color(t.iconColor)};
        for(int i=0;i<colors.length;i++)g.blit(RenderPipelines.GUI_TEXTURED,MEDALLIONS,x,y,u,v+i*TILE,size,size,TILE,TILE,ATLAS_WIDTH,ATLAS_HEIGHT,HudArt.alpha(colors[i],opacity));
    }
    private static void mask(GuiGraphicsExtractor g,int x,int y,int extent,int size,int u,int v,int sourceSize,int tint) {
        g.blit(RenderPipelines.GUI_TEXTURED,MEDALLIONS,x-extent,y-extent,u,v,size,size,sourceSize,sourceSize,ATLAS_WIDTH,ATLAS_HEIGHT,tint);
    }

    private void tooltip(GuiGraphicsExtractor g,String label,String hint,int x,int y,int bg,int edge,int symbol) {
        String[] lines=hint==null?new String[]{label}:new String[]{label,hint.substring(0,hint.indexOf(" | ")),hint.substring(hint.indexOf(" | ")+3),"Left-click to configure"};
        int w=0;for(String line:lines)w=Math.max(w,font.width(line));w+=12;
        int h=lines.length*(font.lineHeight+3)+5;
        int left=Math.max(2,Math.min(width-w-2,x-w/2));
        int top=Math.max(2,Math.min(height-h-2,y-h));
        g.fill(left,top,left+w,top+h,edge);
        g.fill(left+1,top+1,left+w-1,top+h-1,bg);
        for(int i=0;i<lines.length;i++)g.text(font,lines[i],left+6,top+4+i*(font.lineHeight+3),i==0?symbol:mix(symbol,edge,.35),true);
    }

    private static boolean hit(double mx,double my,int x,int y,int r) { return Math.hypot(mx-x,my-y)<=r; }
    private static double clamp(double v,double lo,double hi) { return Math.max(lo,Math.min(hi,v)); }
    static int mix(int a,int b,double t) {
        int c=0xff000000;
        for(int s=0;s<24;s+=8) c|=((int)Math.round(((a>>s)&255)*(1-t)+((b>>s)&255)*t))<<s;
        return c;
    }
    private void accentText(GuiGraphicsExtractor g,String label,int x,int y,int max,int accent,int surface){
        while(!label.isEmpty()&&font.width(label)>max)label=label.substring(0,label.length()-1);
        if(label.isEmpty())return;
        g.text(font,label,x,y,accent,true);
    }
    /** Shared module UI. Only preferences are implemented; no gameplay or world rendering. */
    private final class ModuleEditor {
        private ModuleConfig.Module module;
        private ModuleConfig.Preferences prefs;
        private int tab, active=-1, sliderL, sliderR, offset;
        private HudSetting activeSetting;
        private boolean confirm;
        private String status;
        private int panelL, panelR, startY, bottom, listR, previewL;
        private int ui,line,fg,muted,selected,accent,menuBg,bgFg,bgMuted,rawText;
        private void palette(Nexus.Theme t){var p=MenuPalette.from(t);ui=p.panel();line=p.border();rawText=p.text();fg=MenuPalette.readable(rawText,ui);muted=MenuPalette.readable(p.muted(),ui);selected=p.selected();accent=p.accent();menuBg=p.background();bgFg=MenuPalette.readable(rawText,menuBg);bgMuted=MenuPalette.readable(p.muted(),menuBg);}
        void open(ModuleConfig.Module m){module=m;boolean ok=ModuleConfig.reload();prefs=ModuleConfig.get(m);tab=0;active=-1;activeSetting=null;offset=0;confirm=false;status=ok?"Preferences save automatically":"Config unreadable; using last valid values";}
        void cancel(){active=-1;activeSetting=null;confirm=false;AxeTracker.cancelTest();Gambling.cancelTest();}
        private void layout(){panelL=Math.max(8,(width-650)/2);panelR=width-panelL;startY=100;bottom=height-28;boolean wide=panelR-panelL>=430;listR=wide?panelL+(panelR-panelL)*55/100-4:panelR;previewL=wide?listR+8:panelL;}
        private boolean usable(){return width>=210&&height>=240;}
        private void hudLayout(){listR=panelR-panelL>=330?panelL+(panelR-panelL)*57/100-3:panelR;previewL=listR+6;}
        private int tabs(){return module==ModuleConfig.Module.AXE?4:module==ModuleConfig.Module.GAMBLING?3:module.hud?3:2;}
        private record HudSetting(String key,String label,int min,int max,int step,String suffix){
            HudSetting(String key,String label){this(key,label,0,1,0,"");}
            Object value(ModuleConfig.Preferences p){try{return ModuleConfig.Preferences.class.getDeclaredField(key).get(p);}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
            void preview(ModuleConfig.Preferences p,int n){try{ModuleConfig.Preferences.class.getDeclaredField(key).setInt(p,n);}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
            String display(ModuleConfig.Preferences p){Object v=value(p);if(key.equals("hudStyle"))return new String[]{"Global","Minimal","Ornate"}[(int)v];if(key.equals("hudAlignment"))return new String[]{"Left","Center","Right"}[(int)v];return suffix.equals(" ds")?String.format(java.util.Locale.US,"%.1f s",((int)v)/10.0):v+suffix;}
            boolean cycle(){return key.equals("hudStyle")||key.equals("hudAlignment");}
        }
        private final HudSetting[] hudSettings={new HudSetting("hudEnabled","HUD visibility"),new HudSetting("hudInChat","Show in chat"),new HudSetting("hudInInventory","Show in inventory"),new HudSetting("hudScale","Overlay scale",50,200,5,"%"),new HudSetting("hudOpacity","Overall opacity",20,100,5,"%"),new HudSetting("hudStyle","Fantasy style",0,2,1,""),new HudSetting("hudTitle","Title"),new HudSetting("hudIcon","Icon"),new HudSetting("hudLabels","Metric labels"),new HudSetting("hudProgress","Progress bars"),new HudSetting("hudShowLogs","Display Logs Cut"),new HudSetting("hudShowAbsorb","Display Absorb"),new HudSetting("hudAbsorbCount","Absorb log counter"),new HudSetting("hudPetName","Pet name"),new HudSetting("hudPetLevel","Pet level"),new HudSetting("hudPetXp","Pet XP"),new HudSetting("hudPetItem","Pet item"),new HudSetting("hudPetRate","XP per hour"),new HudSetting("hudPetEta","Time to max"),new HudSetting("hudPanel","Background panel"),new HudSetting("hudPanelOpacity","Panel opacity",0,100,5,"%"),new HudSetting("hudBorder","Border"),new HudSetting("hudBorderOpacity","Border opacity",0,100,5,"%"),new HudSetting("hudShadow","Text shadow"),new HudSetting("hudTextScale","Text scale",75,125,5,"%"),new HudSetting("hudPadding","Padding",3,10,1," px"),new HudSetting("hudSpacing","Line spacing",0,5,1," px"),new HudSetting("hudIconSize","Icon size",8,18,1," px"),new HudSetting("hudAlignment","Alignment",0,2,1,"")};
        private final HudSetting[] noticeSettings={new HudSetting("noticeEnabled","Notifications"),new HudSetting("noticeDelay","Popup delay",0,10,1," s"),new HudSetting("noticeDuration","Popup duration",1,15,1," s"),new HudSetting("noticeOpacity","Panel opacity",0,100,5,"%"),new HudSetting("noticeSound","Chime sound"),new HudSetting("noticeVolume","Sound volume",0,100,5,"%"),new HudSetting("noticeScale","Popup scale",50,150,5,"%"),new HudSetting("noticeX","Horizontal position",0,100,5,"%"),new HudSetting("noticeY","Vertical position",0,100,5,"%"),new HudSetting("noticeFrame","Fantasy frame"),new HudSetting("noticeIcon","Icon"),new HudSetting("noticeTitle","Tracker title"),new HudSetting("noticeItem","Item name"),new HudSetting("noticeValue","Maximum value"),new HudSetting("testAnimation","Test animation",0,0,-1,"")};
        private final HudSetting[] giftSettings={new HudSetting("enabled","Enable module"),new HudSetting("giftEnabled","Tree Gift animation"),new HudSetting("giftCurrency","Include currencies"),new HudSetting("giftHelixFallback","Show currency-only Helix gifts"),new HudSetting("giftXp","Include experience"),new HudSetting("giftRarestOnly","Rarest reward only"),new HudSetting("giftFadeIn","Fade in",1,15,1," ds"),new HudSetting("giftOpening","Opening duration",2,20,1," ds"),new HudSetting("giftHold","Display per reward",5,30,1," ds"),new HudSetting("giftFadeOut","Fade out",1,15,1," ds"),new HudSetting("editGiftLayout","Move present in HUD editor",0,0,-1,""),new HudSetting("giftScale","Present scale",50,150,5,"%"),new HudSetting("giftOpacity","Opacity",10,100,5,"%"),new HudSetting("giftX","Horizontal position",0,100,5,"%"),new HudSetting("giftY","Vertical position",0,100,5,"%"),new HudSetting("giftParticles","Particles"),new HudSetting("giftSound","Opening sound"),new HudSetting("giftVolume","Sound volume",0,100,5,"%"),new HudSetting("giftRed","Present red",0,255,1,""),new HudSetting("giftGreen","Present green",0,255,1,""),new HudSetting("giftBlue","Present blue",0,255,1,""),new HudSetting("giftRibbonR","Ribbon red",0,255,1,""),new HudSetting("giftRibbonG","Ribbon green",0,255,1,""),new HudSetting("giftRibbonB","Ribbon blue",0,255,1,""),new HudSetting("testAnimation","Test gift animation",0,0,-1,""),new HudSetting("testHelix","Test Helix gift",0,0,-1,"")};
        private final HudSetting[] mangoSettings={new HudSetting("mangoEnabled","Mango Dye celebration"),new HudSetting("mangoFade","Fade duration",1,15,1," ds"),new HudSetting("mangoHold","Reward display",10,80,1," ds"),new HudSetting("mangoScale","Celebration scale",50,150,5,"%"),new HudSetting("mangoOpacity","Opacity",10,100,5,"%"),new HudSetting("mangoX","Horizontal position",0,100,5,"%"),new HudSetting("mangoY","Vertical position",0,100,5,"%"),new HudSetting("mangoParticles","Confetti and particles"),new HudSetting("mangoShake","Impact shake"),new HudSetting("mangoFlash","Impact flash"),new HudSetting("mangoSound","Celebration sound"),new HudSetting("mangoVolume","Sound volume",0,100,5,"%"),new HudSetting("testAnimation","Test Mango Dye",0,0,-1,"")};
        private HudSetting[] rows(){if(module==ModuleConfig.Module.GAMBLING)return tab==2?mangoSettings:giftSettings;if(tab==3)return noticeSettings;return java.util.Arrays.stream(hudSettings).filter(st->module==ModuleConfig.Module.AXE?!st.key.startsWith("hudPet"):!st.key.equals("hudShowLogs")&&!st.key.equals("hudShowAbsorb")&&!st.key.startsWith("hudAbsorb")).toArray(HudSetting[]::new);}
        private int rowCount(){return Math.max(1,(bottom-startY-20)/31);}
        private int maxOffset(){return Math.max(0,rows().length-rowCount());}
        void scroll(double v){if((tab<2&&(module!=ModuleConfig.Module.GAMBLING||tab==0))||activeSetting!=null)return;layout();offset=Math.max(0,Math.min(maxOffset(),offset+(v<0?1:v>0?-1:0)));}
        private void renderSettings(GuiGraphicsExtractor g,Nexus.Theme t){
            hudLayout();if(module==ModuleConfig.Module.GAMBLING){listR=panelR;previewL=panelR;}offset=Math.min(offset,maxOffset());HudSetting[] settings=rows();
            if(module==ModuleConfig.Module.GAMBLING)button(g,"Test animation",panelR-82,8,panelR,32,false);else if(tab==2)button(g,"HUD Editor",panelR-82,8,panelR,32,false);else button(g,"Test popup",panelR-82,8,panelR,32,false);
            for(int i=0;i<rowCount()&&i+offset<settings.length;i++){HudSetting st=settings[i+offset];int y=startY+i*31;if(st.key.equals("editGiftLayout")){button(g,st.label,panelL,y,listR,y+27,true);continue;}if(st.key.equals("testAnimation")||st.key.equals("testHelix")){button(g,module==ModuleConfig.Module.GAMBLING?st.label:"Test animation",panelL,y,listR,y+27,true);continue;}Object v=st.value(prefs);
                if(st.step==0)toggle(g,st.label,(boolean)v,y+3);
                else if(st.cycle()){box(g,panelL,y,listR,y+29,line,ui);text(g,st.label,panelL+6,y+9,listR-panelL-72,fg);button(g,st.display(prefs),listR-66,y+3,listR-3,y+26,true);}
                else{box(g,panelL,y,listR,y+29,line,ui);text(g,st.label,panelL+6,y+3,listR-panelL-58,fg);text(g,st.display(prefs),listR-51,y+3,48,muted);int l=panelL+7,r=listR-8,k=l+(int)Math.round((r-l)*((int)v-st.min)/(double)(st.max-st.min));g.fill(l,y+19,r,y+22,line);g.fill(l,y+19,k,y+22,accent);g.fill(k-2,y+16,k+3,y+25,fg);}
            }
            int w=(listR-panelL)/2;button(g,"< Previous",panelL,bottom-18,panelL+w-2,bottom-1,false);button(g,"Next >",panelL+w,bottom-18,listR,bottom-1,false);
            if(previewL<panelR-24){box(g,previewL,startY,panelR,bottom,line,menuBg);text(g,tab==3?"POPUP PREVIEW":"HUD PREVIEW",previewL+5,startY+5,panelR-previewL-10,bgMuted);int l=previewL+5,top=startY+19,r=panelR-5,b=bottom-5;g.fill(l,top,r,b,ui);
                if(tab==3){if(prefs.noticeEnabled)HudArt.notice(g,font,prefs,t,3,l,top,r-l,b-top,1);else text(g,"Notifications disabled",l+3,top+3,r-l-6,muted);}
                else if(prefs.hudEnabled)drawHudSample(g,module,prefs,l+2,top+2,hudBase(r-l-4,b-top-4));else text(g,"Overlay hidden",l+3,top+3,r-l-6,muted);
            }

        }
        private void clickSettings(double x,double y){hudLayout();if(module==ModuleConfig.Module.GAMBLING){listR=panelR;previewL=panelR;}if(hit(x,y,panelR-82,8,panelR,32)){if(module==ModuleConfig.Module.GAMBLING)startGiftPreview(tab==2);else if(tab==2)openHud(true);else startAlertPreview();return;}
            if(x<panelL||x>=listR)return;if(y>=bottom-18&&y<bottom){offset=Math.max(0,Math.min(maxOffset(),offset+(x<(panelL+listR)/2?-rowCount():rowCount())));return;}
            if(y<startY||y>=startY+rowCount()*31)return;int i=offset+(int)(y-startY)/31;if(i>=rows().length)return;HudSetting st=rows()[i];if(st.key.equals("editGiftLayout")){openHud(true);return;}if(st.key.equals("testAnimation")||st.key.equals("testHelix")){if(module==ModuleConfig.Module.GAMBLING)startGiftPreview(tab==2,st.key.equals("testHelix"));else startAlertPreview();return;}Object v=st.value(prefs);
            if(st.step==0){save(st.key,!(boolean)v);return;}if(st.cycle()){save(st.key,((int)v+1)%(st.max+1));return;}
            activeSetting=st;sliderL=panelL+7;sliderR=listR-8;drag(x);
        }
        private boolean hit(double x,double y,int l,int t,int r,int b){return x>=l&&x<r&&y>=t&&y<b;}
        private void box(GuiGraphicsExtractor g,int l,int y,int r,int b,int edge,int fill){if(r-l<3||b-y<3)return;g.fill(l,y,r,b,edge);g.fill(l+1,y+1,r-1,b-1,fill);}
        private void text(GuiGraphicsExtractor g,String s,int x,int y,int max,int color){if(max<8)return;while(font.width(s)>max&&!s.isEmpty())s=s.substring(0,s.length()-1);if(!s.isEmpty())g.text(font,s,x,y,color,true);}
        private void button(GuiGraphicsExtractor g,String s,int l,int y,int r,int b,boolean on){box(g,l,y,r,b,line,on?selected:ui);text(g,s,l+Math.max(3,(r-l-font.width(s))/2),y+Math.max(1,(b-y-font.lineHeight)/2),r-l-6,MenuPalette.readable(rawText,on?selected:ui));}
        private void save(String key,Object value){boolean ok=ModuleConfig.save(module,key,value);prefs=ModuleConfig.get(module);status=ok?"Saved to modules.json":"Not saved: check modules.json";}
        private void toggle(GuiGraphicsExtractor g,String label,boolean value,int y){box(g,panelL,y,listR,y+21,line,ui);text(g,label,panelL+7,y+6,listR-panelL-55,fg);button(g,value?"ON":"OFF",listR-45,y+2,listR-2,y+19,value);}
        private void slider(GuiGraphicsExtractor g,String label,int value,int min,int max,int y){
            box(g,panelL,y,listR,y+29,line,ui);text(g,label,panelL+6,y+3,listR-panelL-65,fg);text(g,value+"%",listR-49,y+3,46,muted);
            int l=panelL+7,r=listR-8,s=l+(int)Math.round((r-l)*(value-min)/(double)(max-min));g.fill(l,y+19,r,y+22,line);if(s>l)g.fill(l,y+19,s,y+22,accent);g.fill(s-2,y+16,s+3,y+25,fg);
        }
        void render(GuiGraphicsExtractor g,Nexus.Theme t,int mx,int my){
            palette(t);layout();button(g,"< Back to tree",8,8,112,32,false);
            if(!usable()){text(g,"Increase window size or reduce GUI scale.",8,42,width-16,bgFg);return;}
            medallion(g,panelL+23,53,17,menuBg,ui,line,selected,accent,false,prefs.enabled,module.icon,t);
            text(g,module.path,panelL+49,35,panelR-panelL-55,bgMuted);
            accentText(g,module.label,panelL+49,49,panelR-panelL-55,accent,menuBg);
            text(g,module==ModuleConfig.Module.PROFIT?"Planned | Not implemented":prefs.enabled?(module==ModuleConfig.Module.TREE?"Enabled | Local test":module==ModuleConfig.Module.AXE?"Enabled | Lore tracker":module==ModuleConfig.Module.GAMBLING?"Enabled | Reward animations":"Enabled | Passive pet tracker"):"Disabled",panelL+49,63,panelR-panelL-55,bgMuted);
            int tabs=tabs(),tw=(panelR-panelL)/tabs;
            String[] labels=module==ModuleConfig.Module.GAMBLING?new String[]{"Overview","Configuration","Mango Dye"}:new String[]{"Overview","Configuration","HUD","Alerts"};
            for(int i=0;i<tabs;i++)button(g,labels[i],panelL+i*tw,77,panelL+(i+1)*tw-2,96,tab==i);
            if(tab==0){
                box(g,panelL,startY,panelR,Math.min(bottom,startY+100),line,ui);
                accentText(g,"MODULE OVERVIEW",panelL+8,startY+8,panelR-panelL-16,accent,ui);
                text(g,module.description,panelL+8,startY+24,panelR-panelL-16,fg);
                if(module==ModuleConfig.Module.AXE){
                    text(g,AxeTracker.status(),panelL+8,startY+40,panelR-panelL-16,muted);
                    text(g,prefs.trackAxeLogs?AxeTracker.logsText():"Logs tracker disabled",panelL+8,startY+54,panelR-panelL-16,fg);
                    text(g,prefs.trackAxeAbsorb?AxeTracker.absorbText(prefs.hudAbsorbMode):"Absorb tracker disabled",panelL+8,startY+68,panelR-panelL-16,fg);
                    if(prefs.trackAxeAbsorb)text(g,AxeTracker.absorbProgressText(prefs.hudAbsorbMode),panelL+8,startY+82,panelR-panelL-16,muted);
                }else if(module==ModuleConfig.Module.GAMBLING){
                    text(g,Gambling.status(),panelL+8,startY+40,panelR-panelL-16,muted);
                    text(g,"Gift summaries only; standalone RNG is diagnostic.",panelL+8,startY+54,panelR-panelL-16,fg);
                    text(g,"Configuration: gifts | Mango Dye: celebration",panelL+8,startY+68,panelR-panelL-16,muted);
                }else if(module==ModuleConfig.Module.DRAGON){
                    text(g,PetTracker.status(),panelL+8,startY+40,panelR-panelL-16,muted);
                    text(g,PetTracker.summary(),panelL+8,startY+54,panelR-panelL-16,fg);
                    text(g,"Enable Pets widget in /tablist.",panelL+8,startY+68,panelR-panelL-16,muted);
                }else{
                    text(g,module==ModuleConfig.Module.TREE?"Private single-player test only.":"Gameplay functionality is not implemented.",panelL+8,startY+40,panelR-panelL-16,muted);
                    text(g,module==ModuleConfig.Module.TREE?TreeDetector.status():"Preferences are stored separately per module.",panelL+8,startY+54,panelR-panelL-16,muted);
                }
            }else if(module==ModuleConfig.Module.GAMBLING){renderSettings(g,t);
            }else if(tab==1){
                listR=panelR;if(module==ModuleConfig.Module.PROFIT){text(g,"Coming later - no tracking or calculations yet.",panelL+4,startY+8,panelR-panelL-8,bgMuted);return;}toggle(g,"Enable module",prefs.enabled,startY);
                if(module==ModuleConfig.Module.TREE){
                    box(g,panelL,startY+25,panelR,startY+46,line,ui);
                    text(g,"Test range (blocks)",panelL+7,startY+31,panelR-panelL-90,fg);
                    button(g,"-",panelR-80,startY+27,panelR-57,startY+44,false);
                    text(g,Integer.toString(prefs.treeRange),panelR-52,startY+31,25,fg);
                    button(g,"+",panelR-28,startY+27,panelR-3,startY+44,false);
                    toggle(g,"Helix trees",prefs.detectHelix,startY+47);
                    toggle(g,"Fig trees",prefs.detectFig,startY+69);
                    toggle(g,"Mangrove trees",prefs.detectMangrove,startY+91);
                    if(bottom>=startY+138){
                        text(g,"Fig and Mangrove cannot both be enabled.",panelL+4,startY+116,panelR-panelL-8,bgMuted);
                        text(g,TreeDetector.status(),panelL+4,startY+128,panelR-panelL-8,bgMuted);
                    }
                }else if(module==ModuleConfig.Module.AXE){
                    toggle(g,"Logs Cut tracker",prefs.trackAxeLogs,startY+25);
                    toggle(g,"Absorb tracker",prefs.trackAxeAbsorb,startY+47);
                    box(g,panelL,startY+69,panelR,startY+90,line,ui);
                    text(g,"Absorb progress mode",panelL+7,startY+75,panelR-panelL-89,fg);
                    button(g,prefs.hudAbsorbMode==0?"To max":"Next level",panelR-80,startY+71,panelR-2,startY+88,true);
                    if(bottom>=startY+109)text(g,"Max alerts: 800,000 logs / Absorb X",panelL+4,startY+98,panelR-panelL-8,bgMuted);
                    if(bottom>=startY+123)text(g,"Hold a Helix Chopper to track progress.",panelL+4,startY+112,panelR-panelL-8,bgMuted);
                }else{
                    box(g,panelL,startY+25,panelR,startY+46,line,ui);
                    text(g,"Pet XP progress mode",panelL+7,startY+31,panelR-panelL-89,fg);
                    button(g,prefs.hudPetMode==0?"Next level":"To max",panelR-80,startY+27,panelR-2,startY+44,true);
                    text(g,"Enable Pets widget in /tablist.",panelL+4,startY+54,panelR-panelL-8,bgMuted);
                    text(g,"Reads available tab data automatically.",panelL+4,startY+68,panelR-panelL-8,bgMuted);
                }
            }else renderSettings(g,t);
            int resetL=Math.max(panelL,panelR-96);button(g,confirm?"Confirm reset":"Reset module",resetL,height-23,panelR,height-5,confirm);
            text(g,status,panelL,height-19,resetL-panelL-6,bgMuted);
        }
        void click(double x,double y){
            layout();if(!usable())return;
            int tabs=tabs(),tw=(panelR-panelL)/tabs;
            if(hit(x,y,panelL,77,panelL+tabs*tw,96)){release();AxeTracker.cancelTest();Gambling.cancelTest();tab=(int)(x-panelL)/tw;offset=0;confirm=false;return;}
            if(tab==1&&module==ModuleConfig.Module.PROFIT)return;
            if(hit(x,y,Math.max(panelL,panelR-96),height-23,panelR,height-5)){if(confirm){confirm=false;save(null,null);}else{confirm=true;status="Confirm reset for this module";}return;}
            confirm=false;
            if(module==ModuleConfig.Module.GAMBLING&&tab>=1){clickSettings(x,y);return;}
            if(tab==1&&hit(x,y,panelL,startY,panelR,startY+21)){save("enabled",!prefs.enabled);return;}
            if(tab==1&&module==ModuleConfig.Module.TREE){
                if(hit(x,y,panelR-80,startY+27,panelR-57,startY+44))save("treeRange",Math.max(4,prefs.treeRange-1));
                else if(hit(x,y,panelR-28,startY+27,panelR-3,startY+44))save("treeRange",Math.min(12,prefs.treeRange+1));
                else if(hit(x,y,panelL,startY+47,panelR,startY+68))save("detectHelix",!prefs.detectHelix);
                else if(hit(x,y,panelL,startY+69,panelR,startY+90))save("detectFig",!prefs.detectFig);
                else if(hit(x,y,panelL,startY+91,panelR,startY+112))save("detectMangrove",!prefs.detectMangrove);
                return;
            }
            if(tab==1&&module==ModuleConfig.Module.AXE){
                if(hit(x,y,panelL,startY+25,panelR,startY+46))save("trackAxeLogs",!prefs.trackAxeLogs);
                else if(hit(x,y,panelL,startY+47,panelR,startY+68))save("trackAxeAbsorb",!prefs.trackAxeAbsorb);
                else if(hit(x,y,panelL,startY+69,panelR,startY+90))save("hudAbsorbMode",1-prefs.hudAbsorbMode);
                return;
            }
            if(tab==1&&module==ModuleConfig.Module.DRAGON){
                if(hit(x,y,panelL,startY+25,panelR,startY+46))save("hudPetMode",1-prefs.hudPetMode);
                return;
            }
            if(tab>=2)clickSettings(x,y);
        }
        void drag(double x){if(activeSetting==null)return;HudSetting st=activeSetting;double f=clamp((x-sliderL)/Math.max(1,sliderR-sliderL),0,1);int n=st.min+(int)Math.round(f*(st.max-st.min)/st.step)*st.step;st.preview(prefs,n);if(st.key.equals("hudScale"))prefs.hudHeightScale=-1;}
        void release(){if(activeSetting==null)return;HudSetting st=activeSetting;activeSetting=null;if(st.key.equals("hudScale")){boolean ok=ModuleConfig.saveScale(module,prefs.hudScale);prefs=ModuleConfig.get(module);status=ok?"Saved to modules.json":"Not saved: check modules.json";}else save(st.key,st.value(prefs));}

    }

    private void startGiftPreview(boolean mango){startGiftPreview(mango,false);}
    private void startGiftPreview(boolean mango,boolean helix){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null){moduleEditor.status="Join a world to test animation";return;}
        moduleEditor.release();Gambling.test(moduleEditor.prefs,mango,helix);giftPreview=true;alertPreview=true;
    }
    private void startAlertPreview(){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null){moduleEditor.status="Join a world to test the popup";return;}
        moduleEditor.release();AxeTracker.test(moduleEditor.prefs);giftPreview=false;alertPreview=true;
    }
    private void drawAlertPreview(GuiGraphicsExtractor g,Nexus.Theme t){
        if(width<12||height<24)return;
        // Same screen coordinates and renderer as gameplay; no synthetic reward events.
        for(var m:ModuleConfig.Module.values())if(m.hud){
            var p=ModuleConfig.get(m);if(!p.enabled||!p.hudEnabled||(m==ModuleConfig.Module.AXE&&AxeTracker.currentReading()==null))continue;
            double base=hudBase(width-12,height-12),x=6+p.hudX*Math.max(0,width-12-HudArt.W*base*p.hudScale/100),y=6+p.hudY*Math.max(0,height-12-HudArt.H*base*p.heightScale()/100);
            DrawGuard.draw("animation preview HUD "+m.name(),()->HudArt.overlay(g,font,m,p,t,AxeTracker.currentReading(),x,y,base));
        }
        if(giftPreview)DrawGuard.draw("gift animation preview",()->Gambling.renderTest(g));else DrawGuard.draw("animation preview popup",()->AxeTracker.renderTest(g));
        long wait=giftPreview?0:AxeTracker.testDelayRemaining();
        String label=wait>0?"TEST | starts in "+((wait+999_999_999L)/1_000_000_000L)+"s | Click to return":"TEST | Click to return";
        while(!label.isEmpty()&&font.width(label)>width-12)label=label.substring(0,label.length()-1);
        int l=Math.max(2,(width-font.width(label))/2-4),r=Math.min(width-2,l+font.width(label)+8);
        var p=MenuPalette.from(t);g.fill(l,height-18,r,height-4,p.panel());g.text(font,label,l+4,height-15,MenuPalette.readable(p.text(),p.panel()),true);
    }
    private static final int HUD_W=HudArt.W,HUD_H=HudArt.H;
    /** Fit the maximum size once, not the current slider value: every slider step remains visible. */
    static double hudBase(int w,int h){return Math.max(.01,Math.min(1,Math.min(w/(2.0*HUD_W),h/(2.0*HUD_H))));}
    private void drawHudSample(GuiGraphicsExtractor g,ModuleConfig.Module m,ModuleConfig.Preferences p,double x,double y,double base){
        HudArt.overlay(g,font,m,p,Nexus.theme(),AxeTracker.currentReading()==null?new AxeLore.Reading(400_000,9):AxeTracker.currentReading(),x,y,base);
    }
    /** Full-screen draft layout editor. Only Save writes the configuration. */
    private final class HudEditor {
        private final java.util.EnumMap<ModuleConfig.Module,ModuleConfig.Preferences> data=new java.util.EnumMap<>(ModuleConfig.Module.class);
        private ModuleConfig.Module selected,only;
        private boolean preview,snap=true,lock=true;
        private String status="Drag to move; resize with handles";
        private int l,t,r,b,dir;private double base,mouseX,mouseY;
        private Rect start;private ModuleConfig.Preferences original;
        private record Rect(double x,double y,double w,double h){double right(){return x+w;}double bottom(){return y+h;}}
        void open(ModuleConfig.Module focus){ModuleConfig.reload();data.clear();only=focus;selected=focus==null?ModuleConfig.Module.AXE:focus;preview=false;start=null;status="Drag to move; resize with handles";for(var m:ModuleConfig.Module.values())if(m.hud||m==ModuleConfig.Module.GAMBLING)data.put(m,ModuleConfig.get(m));}
        private boolean usable(){return width>=240&&height>=160;}
        private void layout(){l=0;t=0;r=width;b=height;base=hudBase(r-l-12,b-t-12);}
        private boolean contains(double x,double y,double x1,double y1,double x2,double y2){return x>=x1&&x<=x2&&y>=y1&&y<=y2;}
        private Rect rect(ModuleConfig.Module m,ModuleConfig.Preferences p){if(m==ModuleConfig.Module.GAMBLING){var a=GiftLayout.bounds(width,height,GiftLayout.W,GiftLayout.H,p.giftScale,p.giftX,p.giftY);return new Rect(a.x(),a.y(),a.w(),a.h());}double w=HUD_W*base*p.hudScale/100,h=HUD_H*base*p.heightScale()/100;return new Rect(l+6+p.hudX*Math.max(0,r-l-12-w),t+6+p.hudY*Math.max(0,b-t-12-h),w,h);}
        private void text(GuiGraphicsExtractor g,String s,int x,int y,int max,int color){while(!s.isEmpty()&&font.width(s)>max)s=s.substring(0,s.length()-1);if(!s.isEmpty())g.text(font,s,x,y,color,true);}
        private MenuPalette palette;
        private void button(GuiGraphicsExtractor g,String s,int x,int y,int right,int bottom,boolean on){if(right-x<3)return;int fill=on?palette.selected():palette.panel();g.fill(x,y,right,bottom,palette.border());g.fill(x+1,y+1,right-1,bottom-1,fill);text(g,s,x+4,y+5,right-x-8,MenuPalette.readable(palette.text(),fill));}
        private void controlLabel(GuiGraphicsExtractor g,String s,int x,int y,int max,boolean muted){if(max<=0)return;while(!s.isEmpty()&&font.width(s)>max)s=s.substring(0,s.length()-1);if(s.isEmpty())return;g.fill(x-1,y-1,x+font.width(s)+1,y+font.lineHeight+1,palette.panel());text(g,s,x,y,max,MenuPalette.readable(muted?palette.muted():palette.text(),palette.panel()));}
        private void handle(GuiGraphicsExtractor g,double x,double y){int a=(int)Math.round(x),c=(int)Math.round(y);g.fill(a-2,c-2,a+3,c+3,palette.accent());}
        private boolean included(ModuleConfig.Module m){return data.containsKey(m)&&(m==selected||data.get(m).enabled&&(m==ModuleConfig.Module.GAMBLING?data.get(m).giftEnabled:data.get(m).hudEnabled));}
        void render(GuiGraphicsExtractor g){layout();palette=sharedMenuPalette;button(g,"Cancel",8,8,70,32,false);button(g,"Save",width-70,8,width-8,32,false);controlLabel(g,"Live HUD Editor",78,15,width-156,false);
            if(!usable()){controlLabel(g,"Increase window size or reduce GUI scale.",8,42,width-16,false);return;}
            int step=(width-16)/4;button(g,preview?"Edit mode":"Preview",8,36,8+step-2,53,preview);button(g,snap?"Snap: on":"Snap: off",8+step,36,8+step*2-2,53,snap);button(g,lock?"Ratio: lock":"Ratio: free",8+step*2,36,8+step*3-2,53,lock);button(g,"Reset layout",8+step*3,36,width-8,53,false);

            if(!preview&&snap){for(int x=l+6;x<r-2;x+=16)g.fill(x,t+1,x+1,b-1,(0x30000000|(palette.border()&0xffffff)));for(int y=t+6;y<b-2;y+=16)g.fill(l+1,y,r-1,y+1,(0x30000000|(palette.border()&0xffffff)));}
            for(var m:ModuleConfig.Module.values())if(included(m)&&m!=selected)draw(g,m);if(selected!=null&&included(selected))draw(g,selected);
            var p=data.get(selected);String label=selected==ModuleConfig.Module.GAMBLING?"Tree Gift | "+p.giftScale+"% | proportional":selected.label+" | "+p.hudScale+"% x "+p.heightScale()+"%";controlLabel(g,label,8,height-23,width-16,false);controlLabel(g,preview?"Live world preview | unsaved layout":status,8,height-12,width-16,true);
        }
        private void draw(GuiGraphicsExtractor g,ModuleConfig.Module m){var p=data.get(m);Rect a=rect(m,p);if(m==ModuleConfig.Module.GAMBLING)DrawGuard.draw("gift editor sample",()->Gambling.editorSample(g,p));else drawHudSample(g,m,p,a.x,a.y,base);if(!preview&&m==selected){int x=(int)Math.round(a.x),y=(int)Math.round(a.y),rr=(int)Math.round(a.right()),bb=(int)Math.round(a.bottom());g.fill(x,y,rr,y+1,palette.border());g.fill(x,bb-1,rr,bb,palette.border());g.fill(x,y,x+1,bb,palette.border());g.fill(rr-1,y,rr,bb,palette.border());for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)if(i!=0||j!=0)handle(g,a.x+a.w*(i+1)/2,a.y+a.h*(j+1)/2);}}
        void click(double x,double y){layout();if(contains(x,y,8,8,70,32)){closeHud();return;}if(contains(x,y,width-70,8,width-8,32)){release();if(ModuleConfig.saveLayouts(data))closeHud();else status="Not saved: check modules.json";return;}if(!usable())return;int step=(width-16)/4;
            if(y>=36&&y<=53&&x>=8&&x<=width-8){release();int k=Math.min(3,(int)(x-8)/step);if(k==0)preview=!preview;else if(k==1)snap=!snap;else if(k==2)lock=!lock;else{var p=data.get(selected);var d=ModuleConfig.defaults(selected);if(selected==ModuleConfig.Module.GAMBLING){p.giftX=d.giftX;p.giftY=d.giftY;p.giftScale=d.giftScale;}else{p.hudX=d.hudX;p.hudY=d.hudY;p.hudScale=d.hudScale;p.hudHeightScale=d.hudHeightScale;}persist();}return;}
            if(preview)return;Rect a=rect(selected,data.get(selected));int h=handleAt(a,x,y);if(h!=0){begin(a,h,x,y);return;}
            if(contains(x,y,a.x,a.y,a.right(),a.bottom())){begin(a,0,x,y);return;}
            for(var m:ModuleConfig.Module.values())if(included(m)&&m!=selected){Rect q=rect(m,data.get(m));if(contains(x,y,q.x,q.y,q.right(),q.bottom())){selected=m;begin(q,0,x,y);return;}}
        }
        // Bit flags: left=1 right=2 top=4 bottom=8.
        private int handleAt(Rect a,double x,double y){int[] xs={1,0,2},ys={4,0,8};for(int i=0;i<3;i++)for(int j=0;j<3;j++)if(i!=1||j!=1){double px=a.x+a.w*i/2,py=a.y+a.h*j/2;if(Math.abs(x-px)<=4&&Math.abs(y-py)<=4)return xs[i]|ys[j];}return 0;}
        private void begin(Rect a,int handle,double x,double y){start=a;dir=handle;mouseX=x;mouseY=y;original=data.get(selected).copy();}
        private double snap(double v,double origin){return snap?origin+Math.round((v-origin)/16)*16:v;}
        void drag(double x,double y){if(start==null)return;layout();var p=data.get(selected);double dx=x-mouseX,dy=y-mouseY;double nx=start.x,ny=start.y;
            if(selected==ModuleConfig.Module.GAMBLING){dragGift(p,dx,dy);return;}
            if(dir!=0){boolean west=(dir&1)!=0,east=(dir&2)!=0,north=(dir&4)!=0,south=(dir&8)!=0;double sx=original.hudScale,sy=original.heightScale();if(west||east)sx=(start.w+(west?-dx:dx))/(HUD_W*base)*100;if(north||south)sy=(start.h+(north?-dy:dy))/(HUD_H*base)*100;
                if(lock){double factor=(west||east)&&(!(north||south)||Math.abs(sx/original.hudScale-1)>=Math.abs(sy/original.heightScale()-1))?sx/original.hudScale:sy/original.heightScale();factor=clamp(factor,Math.max(50.0/original.hudScale,50.0/original.heightScale()),Math.min(200.0/original.hudScale,200.0/original.heightScale()));sx=original.hudScale*factor;sy=original.heightScale()*factor;}
                p.hudScale=(int)Math.round(clamp(sx,50,200));int hs=(int)Math.round(clamp(sy,50,200));p.hudHeightScale=hs==p.hudScale?-1:hs;
                Rect resized=rect(selected,p);if(west)nx=start.right()-resized.w;else if(!east)nx=start.x+(start.w-resized.w)/2;if(north)ny=start.bottom()-resized.h;else if(!south)ny=start.y+(start.h-resized.h)/2;
            }else{nx=snap(nx+dx,l+6);ny=snap(ny+dy,t+6);}
            Rect a=rect(selected,p);p.hudX=clamp((nx-l-6)/Math.max(1,r-l-12-a.w),0,1);p.hudY=clamp((ny-t-6)/Math.max(1,b-t-12-a.h),0,1);
        }
        private void dragGift(ModuleConfig.Preferences p,double dx,double dy){double nx=start.x,ny=start.y;
            if(dir==0){nx=snap(nx+dx,4);ny=snap(ny+dy,4);}else{
                boolean west=(dir&1)!=0,east=(dir&2)!=0,north=(dir&4)!=0,south=(dir&8)!=0;
                double fx=(west||east)?(start.w+(west?-dx:dx))/start.w:1,fy=(north||south)?(start.h+(north?-dy:dy))/start.h:1;
                double f=(west||east)&&(!(north||south)||Math.abs(fx-1)>=Math.abs(fy-1))?fx:fy;
                p.giftScale=(int)Math.round(clamp(original.giftScale*f,50,150));Rect a=rect(selected,p);
                if(west)nx=start.right()-a.w;else if(!east)nx=start.x+(start.w-a.w)/2;
                if(north)ny=start.bottom()-a.h;else if(!south)ny=start.y+(start.h-a.h)/2;
            }
            Rect a=rect(selected,p);p.giftX=GiftLayout.percent(nx,width-8-a.w);p.giftY=GiftLayout.percent(ny,height-8-a.h);
        }
        private void persist(){status="Unsaved changes | Save or Cancel";}
        void release(){if(start!=null){start=null;persist();}}
    }

    /** All controls are generated from a compact schema, not independent config copies. */
    private final class AppearanceEditor {
        private record Setting(String key, String label, double min, double max, double step, int channel) {
            Setting(String key,String label,double min,double max,double step){this(key,label,min,max,step,-1);}
            boolean toggle(){return step==0;}
            Object value(Nexus.Theme t){try{return Nexus.Theme.class.getDeclaredField(key).get(t);}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
            double number(Nexus.Theme t){Object v=value(t);if(channel>=0)return (Nexus.color((String)v)>>((2-channel)*8))&255;return ((Number)v).doubleValue();}
            Object at(double n,Nexus.Theme t){
                if(channel>=0){int shift=(2-channel)*8;int rgb=(Nexus.color((String)value(t))&0xffffff);rgb=(rgb&~(255<<shift))|((int)Math.round(n)<<shift);return String.format(java.util.Locale.ROOT,"#%06X",rgb);}
                if(value(t) instanceof Integer)return (int)Math.round(n);
                return n;
            }
            String display(Nexus.Theme t){if(toggle())return Boolean.TRUE.equals(value(t))?"On":"Off";double n=number(t);return step>=1?String.valueOf((int)Math.round(n)):String.format(java.util.Locale.ROOT,step<.01?"%.3f":"%.2f",n);}
        }
        private final String[] groups={"Layout","Colors","Motion","Camera","Effects","Menus"};
        private final Setting[][] settings={
            {new Setting("coreRadius","Core radius",16,100,1),new Setting("nodeRadius","Node radius",10,48,1),new Setting("branchLength","Branch length",50,400,1),new Setting("subtreeBranchLength","Subtree length",60,450,1),new Setting("branchCurvature","Branch curvature",0,.8,.01),new Setting("coreOpenScale","Expanded core",.25,1,.01),new Setting("categoryIconScale","Category scale",.5,1,.01),new Setting("subcategoryIconScale","Subcategory scale",.4,1.3,.01),new Setting("moduleIconScale","Module scale",.4,1.3,.01)},
            colors(),
            {new Setting("animationDuration","Core duration (ms)",100,3000,25),new Setting("testCore","Test core animation",0,0,-1),new Setting("subtreeAnimationDuration","Branch duration (ms)",100,3000,25),new Setting("testBranch","Test branch animation",0,0,-1)},
            {new Setting("edgePanning","Edge panning",0,1,0),new Setting("dragPanning","Drag panning",0,1,0),new Setting("edgeZone","Edge zone",.04,.30,.01),new Setting("panSpeed","Pan speed",20,1200,5),new Setting("cameraSmoothing","Camera smoothing",1,40,1),new Setting("zoomMin","Minimum zoom",.2,1,.01),new Setting("zoomMax","Maximum zoom",1,3,.01),new Setting("zoomSpeed","Zoom speed",.025,.4,.005)},
            {new Setting("branchGlow","Branch glow",0,1,0),new Setting("curveDetail","Curve detail",8,48,1),new Setting("medallionHoverStrength","Hover strength",0,1,.01),new Setting("medallionOpenStrength","Open strength",0,1,.01),new Setting("medallionGlowStrength","Hover glow",0,1,.01),
             new Setting("particlesEnabled","Ambient particles",0,1,0),new Setting("particleCount","Particle count",0,AmbientParticles.MAX_PARTICLES,1),new Setting("particleSpeed","Particle speed",0,30,.5),new Setting("particleOpacity","Particle opacity",0,1,.01),new Setting("particleSize","Particle size",1,3,.1),new Setting("cursorShadowEnabled","Cursor shadow",0,1,0),new Setting("cursorShadowRadius","Shadow radius",12,120,1),new Setting("cursorShadowOpacity","Shadow opacity",0,1,.01),new Setting("enabledModuleStrength","Enabled highlight",0,1,.01),new Setting("treeLineWidth","Tree line width",1,6,.25),new Setting("treeLineStartHeight","Tree line start height",.05,1.6,.05),new Setting("hudOrnate","Ornate HUD style",0,1,0),new Setting("hudGlobalOpacity","Global HUD opacity %",0,100,5),new Setting("hudGlobalVolume","Global alert volume %",0,100,5)},
            menuColors()
        };
        private Setting[] colors(){String[] keys={"background","coreColor","borderColor","iconColor","outerColor","branchColor","particleColor","enabledModuleColor","treeLineColor","hudAccentColor","hudPanelColor","noticeAccentColor"};String[] labels={"Background","Core face","Border","Symbol","Outer rim","Branch","Particles","Enabled module","Tree line","HUD accent","HUD panel","Alert accent"};Setting[] result=new Setting[keys.length*3];for(int i=0;i<keys.length;i++)for(int c=0;c<3;c++)result[i*3+c]=new Setting(keys[i],labels[i]+" "+"RGB".charAt(c),0,255,1,c);return result;}
        private Setting[] menuColors(){String[] keys={"menuBackground","menuPanel","menuBorder","menuAccent","menuSelected","menuText","menuMuted"};String[] labels={"Menu background","Panel","Border","Accent","Selected","Text","Muted text"};Setting[] result=new Setting[keys.length*3];for(int i=0;i<keys.length;i++)for(int c=0;c<3;c++)result[i*3+c]=new Setting(keys[i],labels[i]+" "+"RGB".charAt(c),0,255,1,c);return result;}
        private int group,offset,sliderLeft,sliderRight;
        private Setting active; private double activeValue;
        private Nexus.Theme draft,baseForDraft;
        private String status="Changes save automatically";
        private boolean confirm,previewOpen=true,subtreePreview,presetOpen;
        private double previewProgress=1;
        private long replayStart;
        void open(){cancel();confirm=false;status="Changes save automatically";}
        void cancel(){active=null;draft=null;baseForDraft=null;confirm=false;replayStart=0;presetOpen=false;}
        private boolean paletteTab(){return group==1||group==5;}
        private int top(int w){return paletteTab()?90:w>=440?62:139;}
        private int bottom(int h){return Math.max(0,h-27);}
        private int listRight(int w){return w>=440?(int)(w*.58):w-8;}
        private int count(int w,int h){return Math.max(0,(bottom(h)-top(w))/29);}
        private String currentPreset(Nexus.Theme t){return group==5?MenuPalette.Preset.current(t).label:ColorPalette.Preset.current(t).label;}
        private String[] presetLabels(){return group==5?java.util.Arrays.stream(MenuPalette.Preset.values()).map(p->p.label).toArray(String[]::new):java.util.Arrays.stream(ColorPalette.Preset.values()).map(p->p.label).toArray(String[]::new);}
        private boolean choosePreset(int i){return group==5?Nexus.saveMenuPreset(MenuPalette.Preset.values()[i]):Nexus.saveColorPreset(ColorPalette.Preset.values()[i]);}
        private Setting[] visibleSettings(Nexus.Theme t){return paletteTab()&&!currentPreset(t).equals("Custom")?new Setting[0]:settings[group];}
        private int maxOffset(int w,int h){return Math.max(0,visibleSettings(Nexus.theme()).length-count(w,h));}
        void scroll(double v,int w,int h){if(active!=null||presetOpen)return;offset=Math.max(0,Math.min(maxOffset(w,h),offset+(v<0?1:v>0?-1:0)));}
        private boolean inside(double x,double y,int l,int t,int r,int b){return x>=l&&x<r&&y>=t&&y<b;}
        private void box(GuiGraphicsExtractor g,int x,int y,int r,int b,int border,int fill){if(r<=x||b<=y)return;g.fill(x,y,r,b,border);g.fill(x+1,y+1,r-1,b-1,fill);}
        private void text(GuiGraphicsExtractor g,String s,int x,int y,int color){g.text(font,s,x,y,color,true);}
        private void button(GuiGraphicsExtractor g,String s,int x,int y,int r,int b,int border,int fill,int ink){box(g,x,y,r,b,border,fill);text(g,s,x+Math.max(2,(r-x-font.width(s))/2),y+Math.max(1,(b-y-font.lineHeight)/2),MenuPalette.readable(ink,fill));}
        void render(GuiGraphicsExtractor g,int w,int h,Nexus.Theme saved,double elapsed){
            if(active!=null&&saved!=baseForDraft)refreshDraft(saved);
            Nexus.Theme t=draft==null?saved:draft;
            int bg=Nexus.color(t.background),face=Nexus.color(t.coreColor),edge=Nexus.color(t.borderColor),ink=Nexus.color(t.iconColor),outer=Nexus.color(t.outerColor),branch=Nexus.color(t.branchColor);
            var p=MenuPalette.from(t);
            g.fill(0,0,w,h,p.background());
            int ui=p.panel(),line=p.border(),fg=MenuPalette.readable(p.text(),ui),muted=MenuPalette.readable(p.muted(),ui),selected=p.selected();
            int bgFg=MenuPalette.readable(p.text(),p.background()),bgMuted=MenuPalette.readable(p.muted(),p.background());
            button(g,"< Back to tree",8,8,112,32,line,ui,fg);
            accentText(g,"Appearance",120,15,w-126,p.accent(),p.background());
            int tw=Math.max(1,(w-16)/groups.length);
            for(int i=0;i<groups.length;i++){String label=groups[i];while(!label.isEmpty()&&font.width(label)>tw-6)label=label.substring(0,label.length()-1);button(g,label,8+i*tw,38,8+(i+1)*tw-2,57,line,group==i?selected:ui,p.text());}
            int lr=listRight(w),lt=top(w),lb=bottom(h);int max=Math.max(0,visibleSettings(t).length-count(w,h));offset=Math.min(offset,max);
            int px=w>=440?lr+8:8,py=w>=440?62:62,pr=w-8,pb=w>=440?lb:135;
            if(group==5&&w>=440&&pb-py>=34)drawMenuPreview(g,px,py,pr,pb,t);
            else if(group!=5&&(group!=1||w>=440)&&pb-py>=34){
                box(g,px,py,pr,pb,line,bg);
                int replayW=Math.min(88,pr-px-4);button(g,previewOpen?"Collapse":"Expand",px+2,py+2,px+2+replayW,py+17,line,ui,fg);
                if(pr-px>155)button(g,subtreePreview?"Subtree":"Core",px+replayW+6,py+2,pr-2,py+17,line,ui,fg);
                if(replayStart!=0){double seconds=(System.nanoTime()-replayStart)/1e9,duration=(subtreePreview?t.subtreeAnimationDuration:t.animationDuration)/1000.0;
                    if(seconds<duration){previewOpen=true;previewProgress=clamp(seconds/duration,0,1);}else if(seconds<duration+.5){previewOpen=true;previewProgress=1;}else{previewOpen=false;previewProgress=clamp(1-(seconds-duration-.5)/duration,0,1);if(previewProgress==0)replayStart=0;}
                }else previewProgress=clamp(previewProgress+(previewOpen?1:-1)*elapsed*1000/(subtreePreview?t.subtreeAnimationDuration:t.animationDuration),0,1);
                particles.render(g,px+3,py+20,pr-3,pb-3,t,bg,elapsed);
                drawPreview(g,px+3,py+20,pr-3,pb-3,t,bg,edge,face,outer,ink,branch);
            }
            if(paletteTab())button(g,"Theme: "+currentPreset(t)+(presetOpen?"  ^":"  v"),8,62,lr,84,line,ui,p.text());
            Setting[] shown=visibleSettings(t);int rows=count(w,h);
            if(paletteTab()&&shown.length==0){text(g,"Choose Custom to edit colors.",8,lt,bgFg);}
            for(int j=0;j<rows&&offset+j<shown.length;j++){
                Setting st=shown[offset+j];int y=lt+j*29;
                if(st.step()<0){button(g,st.label(),8,y,lr,y+27,line,selected,p.text());continue;}
                box(g,8,y,lr,y+27,line,ui);
                String label=st.label();int labelWidth=Math.max(1,lr-(st.channel()>=0?82:68)-12);while(!label.isEmpty()&&font.width(label)>labelWidth)label=label.substring(0,label.length()-1);text(g,label,12,y+3,fg);
                if(st.channel()>=0)g.fill(lr-78,y+3,lr-67,y+12,Nexus.color((String)st.value(t)));
                String v=st.display(t);text(g,v,Math.max(12,lr-41-font.width(v)),y+3,muted);
                button(g,"Reset",lr-38,y+2,lr-2,y+15,line,ui,fg);
                int l=14,r=lr-8;
                if(st.toggle()) {button(g,Boolean.TRUE.equals(st.value(t))?"Enabled":"Disabled",l,y+14,r,y+25,line,Boolean.TRUE.equals(st.value(t))?selected:ui,p.text());}
                else if(r>l){g.fill(l,y+19,r,y+22,line);double f=(st.number(t)-st.min())/(st.max()-st.min());int sx=l+(int)Math.round((r-l)*clamp(f,0,1));g.fill(l,y+19,sx,y+22,p.accent());g.fill(sx-2,y+16,sx+3,y+25,fg);}
            }
            if(rows==0&&shown.length>0)text(g,"Increase window size or reduce GUI scale.",8,lt,bgFg);
            if(max>0&&lb>lt){int x=lr-2;g.fill(x,lt,x+2,lb,line);int span=Math.max(4,(lb-lt)*rows/shown.length);int start=lt+(lb-lt-span)*offset/max;g.fill(x,start,x+2,start+span,MenuPalette.readable(p.text(),line));}
            if(h>=28){int resetLeft=Math.max(8,w-104);button(g,confirm?"Confirm reset":"Reset theme",resetLeft,h-23,w-8,h-5,line,confirm?selected:ui,p.text());String msg=status;if(font.width(msg)>resetLeft-12)msg=confirm?"Reset all?":status.startsWith("Not saved")?"Save failed":status.startsWith("Saved")?"Saved":"Auto-save";text(g,msg,8,h-19,bgMuted);}
            if(paletteTab()&&presetOpen){var options=presetLabels();int step=presetStep(h);for(int i=0;i<options.length;i++)button(g,options[i],8,84+i*step,lr,84+(i+1)*step,line,options[i].equals(currentPreset(t))?selected:ui,p.text());}
        }
        private int presetStep(int h){return Math.max(12,Math.min(22,(h-84)/presetLabels().length));}
        private void drawMenuPreview(GuiGraphicsExtractor g,int l,int top,int r,int b,Nexus.Theme t){
            var p=MenuPalette.from(t);box(g,l,top,r,b,p.border(),p.background());if(r-l<92||b-top<24)return;
            accentText(g,"Menu preview",l+5,top+5,r-l-10,p.accent(),p.background());
            if(b-top<47)return;button(g,"Configuration",l+5,top+18,r-5,top+36,p.border(),p.selected(),MenuPalette.readable(p.text(),p.selected()));
            if(b-top<70)return;box(g,l+5,top+40,r-5,top+64,p.border(),p.panel());text(g,"Tracker",l+9,top+47,MenuPalette.readable(p.text(),p.panel()));
            if(b-top>=88){text(g,"Preferences",l+5,top+70,MenuPalette.readable(p.muted(),p.background()));}
            if(b-top>=106){g.fill(l+7,top+91,r-7,top+94,p.border());g.fill(l+7,top+91,(l+r)/2,top+94,p.accent());}
        }
        private void drawPreview(GuiGraphicsExtractor g,int l,int top,int r,int b,Nexus.Theme t,int bg,int edge,int face,int outer,int ink,int branch){
            if(r-l<35||b-top<25)return;
            int x=(l+r)/2,y=(top+b)/2;double half=Math.min(r-l,b-top)/2.0;
            double length=subtreePreview?t.subtreeBranchLength:t.branchLength;
            double scale=Math.min(half/165,half/Math.max(length+t.nodeRadius*1.3+12,t.coreRadius+12));
            double shrink=smoothPhase(previewProgress,0,.27),grow=smoothPhase(previewProgress,subtreePreview?0:.27,subtreePreview?.65:.72),fade=smoothPhase(previewProgress,subtreePreview?.65:.72,1);
            int radius=Math.max(3,(int)Math.round((subtreePreview?t.nodeRadius*t.categoryIconScale:t.coreRadius*(1-(1-t.coreOpenScale)*shrink))*scale));
            for(int i=0;i<3;i++){
                int nr=Math.max(3,(int)Math.round(t.nodeRadius*t.categoryIconScale*scale*(subtreePreview?(i==2?t.moduleIconScale:t.subcategoryIconScale):1)));
                double a=Math.toRadians(new double[]{-145,-35,90}[i]);int ex=x+(int)Math.round(Math.cos(a)*length*scale),ey=y+(int)Math.round(Math.sin(a)*length*scale);
                double dx=ex-x,dy=ey-y,bend=t.branchCurvature*(i==2?-1:1),nx=-dy*bend,ny=dx*bend;
                Curve c=new Curve(x,y,x+dx*.33+nx,y+dy*.33+ny,x+dx*.67-nx*.6,y+dy*.67-ny*.6,ex,ey);
                if(grow>0)drawCurve(g,c,grow*curveEnd(c,nr+rim(nr,i)),branch,mix(bg,branch,.32),t);
                int e=edge,f=face,o=outer;boolean activeSample=subtreePreview&&i==2;
                if(activeSample){e=mix(edge,Nexus.color(t.enabledModuleColor),t.enabledModuleStrength);f=mix(face,e,t.enabledModuleStrength*.30);o=mix(outer,e,t.enabledModuleStrength*.65);}
                if(fade>0)medallion(g,ex,ey,nr,bg,mix(bg,f,fade),mix(bg,e,fade),mix(bg,o,fade),mix(bg,ink,fade),i==1,i==0||activeSample,subtreePreview?new int[]{3,4,5}[i]:i,t);
            }
            medallion(g,x,y,radius,bg,face,edge,outer,ink,false,previewOpen,subtreePreview?0:-1,t);
        }
        void click(double x,double y,int w,int h,Nexus.Theme t){
            int tw=Math.max(1,(w-16)/groups.length),lr=listRight(w),lt=top(w);
            if(y>=38&&y<57&&x>=8&&x<8+groups.length*tw){cancel();group=(int)(x-8)/tw;offset=0;return;}
            if(paletteTab()){
                if(inside(x,y,8,62,lr,84)){presetOpen=!presetOpen;return;}
                if(presetOpen){presetOpen=false;int step=presetStep(h);if(inside(x,y,8,84,lr,84+step*presetLabels().length)){status=choosePreset((int)(y-84)/step)?"Saved to theme.json":"Not saved: check theme.json";offset=0;}return;}
            }
            if(inside(x,y,Math.max(8,w-104),h-23,w-8,h-5)){if(!confirm){confirm=true;status="Confirm to restore defaults";}else{confirm=false;save(null,null);}return;}
            confirm=false;
            int px=w>=440?lr+8:8;
            if(group!=5&&(group!=1||w>=440)&&inside(x,y,px+2,64,Math.min(px+90,w-8),79)){replayStart=0;previewOpen=!previewOpen;return;}
            if(group!=5&&(group!=1||w>=440)&&w-8-px>155&&inside(x,y,px+94,64,w-10,79)){replayStart=0;subtreePreview=!subtreePreview;return;}
            if(x<8||x>=lr||y<lt||y>=lt+count(w,h)*29)return;
            int j=(int)(y-lt)/29,ry=lt+j*29;
            Setting[] shown=visibleSettings(t);if(j+offset>=shown.length||y>=ry+27)return;
            Setting st=shown[offset+j];
            if(st.step()<0){subtreePreview=st.key().equals("testBranch");previewOpen=true;previewProgress=0;replayStart=System.nanoTime();return;}
            if(inside(x,y,lr-38,ry+2,lr-2,ry+15)){save(st.key(),st.value(new Nexus.Theme()));return;}
            if(y<ry+14)return;
            if(st.toggle()){save(st.key(),!Boolean.TRUE.equals(st.value(t)));return;}
            active=st;sliderLeft=14;sliderRight=lr-8;drag(x,t);
        }
        void drag(double x,Nexus.Theme t){if(active==null)return;double f=clamp((x-sliderLeft)/Math.max(1,sliderRight-sliderLeft),0,1);activeValue=clamp(active.min()+Math.round(f*(active.max()-active.min())/active.step())*active.step(),active.min(),active.max());refreshDraft(t);}
        private void refreshDraft(Nexus.Theme t){baseForDraft=t;draft=Nexus.previewTheme(t,active.key(),active.at(activeValue,t));}
        void release(Nexus.Theme t){if(active!=null){Setting st=active;Object v=st.at(activeValue,t);active=null;draft=null;baseForDraft=null;save(st.key(),v);}}
        private void save(String key,Object v){status=Nexus.saveTheme(key,v)?"Saved to theme.json":"Not saved: check theme.json";}
    }

    private record Point(int x,int y) {}
    private record Curve(double x0,double y0,double x1,double y1,double x2,double y2,double x3,double y3) {
        double minX(){return Math.min(Math.min(x0,x1),Math.min(x2,x3));}
        double maxX(){return Math.max(Math.max(x0,x1),Math.max(x2,x3));}
        double minY(){return Math.min(Math.min(y0,y1),Math.min(y2,y3));}
        double maxY(){return Math.max(Math.max(y0,y1),Math.max(y2,y3));}
        Point at(double t) {double u=1-t;return new Point((int)Math.round(u*u*u*x0+3*u*u*t*x1+3*u*t*t*x2+t*t*t*x3),(int)Math.round(u*u*u*y0+3*u*u*t*y1+3*u*t*t*y2+t*t*t*y3));}
    }
}
