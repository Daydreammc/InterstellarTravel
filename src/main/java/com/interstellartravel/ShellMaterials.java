package com.interstellartravel;

import com.interstellartravel.core.registry.ModItems;
import io.netty.buffer.ByteBuf;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.command.*;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.network.*;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.relauncher.Side;

public final class ShellMaterials extends CommandBase {
    public static final String KEY="ShellMaterial";
    public static final java.util.Map<String,Integer> colors=new ConcurrentHashMap<>();
    public static final SimpleNetworkWrapper channel=NetworkRegistry.INSTANCE.newSimpleChannel("it_shell");
    public static String material(ItemStack s) {
        return s.isEmpty() ? "" : s.getItem().getRegistryName()+"@"+s.getMetadata();
    }
    public static String shell(ItemStack s) {
        return s.hasTagCompound()?s.getTagCompound().getString(KEY):"";
    }
    public static int color(String key) { return colors.getOrDefault(key,0xffffff); }

    public static final class Data extends WorldSavedData {
        NBTTagCompound entries=new NBTTagCompound();
        public Data(String name){super(name);}
        public void readFromNBT(NBTTagCompound tag){entries=tag.getCompoundTag("Materials");}
        public NBTTagCompound writeToNBT(NBTTagCompound tag){tag.setTag("Materials",entries);return tag;}
    }
    private static Data data(EntityPlayerMP player){
        var storage=player.getServer().getWorld(0).getMapStorage();
        String id="interstellar_shells";
        Data result=(Data)storage.getOrLoadData(Data.class,id);
        if(result==null){
            result=new Data(id);
            storage.setData(id,result);
        }
        return result;
    }
    public static final class Sync implements IMessage {
        public NBTTagCompound entries;
        public String editor;
        public Sync(){}
        Sync(Data d,String key){entries=d.entries.copy();editor=key;}
        public void toBytes(ByteBuf b){
            ByteBufUtils.writeTag(b,entries);
            ByteBufUtils.writeUTF8String(b,editor);
        }
        public void fromBytes(ByteBuf b){
            entries=ByteBufUtils.readTag(b);
            editor=ByteBufUtils.readUTF8String(b);
        }
    }
    public static void init(){
        channel.registerMessage((Sync msg,MessageContext ctx)->{
            InterstellarTravel.proxy.shellSync(msg);
            return null;
        },Sync.class,0,Side.CLIENT);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new ShellMaterials());
    }
    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event){
        if(event.player instanceof EntityPlayerMP player)
            channel.sendTo(new Sync(data(player),""),player);
    }
    public String getName(){return "itshell";}
    public String getUsage(ICommandSender s){return "/itshell";}
    public int getRequiredPermissionLevel(){return 2;}
    public void execute(MinecraftServer server,ICommandSender sender,String[] args)throws CommandException{
        EntityPlayerMP player=getCommandSenderAsPlayer(sender);
        ItemStack held=player.getHeldItemMainhand();
        if(held.isEmpty())throw new CommandException("请主手持有外壳原材料");
        String key=material(held);
        Data d=data(player);
        if(args.length==0){
            channel.sendTo(new Sync(d,key),player);
            return;
        }
        if(args.length!=2 || !key.equals(args[0]))throw new CommandException("材料已改变，请重新打开设置");
        if(args[1].equals("remove"))d.entries.removeTag(key);
        else d.entries.setInteger(key,parseInt(args[1],0,16777215));
        d.markDirty();
        channel.sendToAll(new Sync(d,""));
        player.sendMessage(new TextComponentString("已更新外壳材料 "+key));
    }
    @SubscribeEvent
    public void editorInteraction(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event){
        EntityPlayer player=event.getEntityPlayer();
        if(event.getHand()!=net.minecraft.util.EnumHand.MAIN_HAND || !player.isSneaking()
                || player.getHeldItemMainhand().isEmpty())return;
        if(event.getWorld().getBlockState(event.getPos()).getBlock()
                !=com.interstellartravel.core.registry.ModBlocks.ROCKET_PARTS_ASSEMBLER)return;
        event.setUseBlock(net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW);
    }
    public static void open(EntityPlayerMP player){
        channel.sendTo(new Sync(data(player),material(player.getHeldItemMainhand())),player);
    }
    public static final int PART_COST = 3;

    public static boolean isRegistered(EntityPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return false;
        String key = material(stack);
        return player instanceof EntityPlayerMP server
                ? data(server).entries.hasKey(key) : colors.containsKey(key);
    }

    public static ItemStack shellResult(EntityPlayer player, ItemStack material) {
        if (material.getCount() < PART_COST || !isRegistered(player, material)) return ItemStack.EMPTY;
        ItemStack shell = new ItemStack(ModItems.ROCKET_PART, 1,
                com.interstellartravel.item.ItemRocketPart.META_BODY);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(KEY, material(material));
        shell.setTagCompound(tag);
        return shell;
    }
}
