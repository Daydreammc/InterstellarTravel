package com.interstellartravel.core.data;

import javax.annotation.Nullable;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * 世界级持久化数据（{@code WorldSavedData}）。
 *
 * <p>按设定文档，飞船 / 空间站的权威信息在服务端，且必须跨维度、跨重启存活：</p>
 * <ul>
 *   <li>文档 4.11：飞船 UUID 创建后不可修改，存储于空间站核心；</li>
 *   <li>结构失效可恢复，撞毁后只保留作废的 UUID 和未完成的方块清理任务；</li>
 *   <li>文档 12.2：天体轨道每 tick 推进，读档时要把位置续上。</li>
 * </ul>
 *
 * <p>因此这里把「飞船注册表」与「天体运行期状态」放在同一份数据里，
 * 由 {@code ShipRegistry.loadFromWorld} / {@code saveToWorld} 负责读写。</p>
 */
public class ShipWorldData extends WorldSavedData {

    /** 存档键。改这个字符串等于让旧存档的飞船数据失效，不要随意改。 */
    public static final String DATA_NAME = "interstellar_travel_world_data";

    private NBTTagCompound shipData;
    private java.util.function.Supplier<NBTTagCompound> shipWriter;
    private NBTTagCompound celestialData;

    public ShipWorldData() {
        this(DATA_NAME);
    }

    public ShipWorldData(String name) {
        super(name);
    }

    /* =====================================================================
     *  获取 / 创建
     * ===================================================================== */

    /**
     * 从世界的 MapStorage 取出（或创建）本模组的数据对象。
     *
     * @param world 任意已加载的世界；调用方通常传主世界的
     */
    public static ShipWorldData get(World world) {
        final MapStorage storage = world.getMapStorage();
        WorldSavedData data = storage.getOrLoadData(ShipWorldData.class, DATA_NAME);
        if (!(data instanceof ShipWorldData)) {
            data = new ShipWorldData(DATA_NAME);
            storage.setData(DATA_NAME, data);
        }
        return (ShipWorldData) data;
    }

    /* =====================================================================
     *  飞船
     * ===================================================================== */

    @Nullable
    public NBTTagCompound getShipData() {
        return shipData;
    }

    public void setShipData(NBTTagCompound shipData) {
        this.shipData = shipData;
        markDirty();
    }

    /** Serialize the live registry at autosave time, not once per block removed. */
    public void bindShipWriter(java.util.function.Supplier<NBTTagCompound> writer) {
        shipWriter = writer;
    }

    public void setShipData(NBTTagList shipList) {
        final NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag("Ships", shipList);
        setShipData(wrapper);
    }

    @Nullable
    public NBTTagList getShipList() {
        if (shipData == null || !shipData.hasKey("Ships")) {
            return null;
        }
        return shipData.getTagList("Ships", 10);
    }

    /* =====================================================================
     *  天体（文档 12.2）
     * ===================================================================== */

    @Nullable
    public NBTTagCompound getCelestialData() {
        return celestialData;
    }

    public void setCelestialData(NBTTagCompound celestialData) {
        this.celestialData = celestialData;
        markDirty();
    }

    /* =====================================================================
     *  WorldSavedData
     * ===================================================================== */

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        if (nbt == null) {
            return;
        }
        shipData = nbt.hasKey("ShipData") ? nbt.getCompoundTag("ShipData") : null;
        celestialData = nbt.hasKey("CelestialData") ? nbt.getCompoundTag("CelestialData") : null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        if (shipWriter != null) shipData = shipWriter.get();
        if (shipData != null) {
            compound.setTag("ShipData", shipData);
        }
        if (celestialData != null) {
            compound.setTag("CelestialData", celestialData);
        }
        return compound;
    }

    @Override
    public String toString() {
        return "ShipWorldData{飞船数据=" + (shipData != null)
                + ", 天体数据=" + (celestialData != null) + "}";
    }
}
