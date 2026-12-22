package com.interstellartravel.compat.crafttweaker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 氧气液化机 / 汽化机配方的 CraftTweaker 桥接（设定文档十七、9.9 / 9.10、15.12）。
 *
 * <h2>为什么是「接口 + 静态注册表」而不是直接 {@code @ZenRegister}</h2>
 * <p>{@code @ZenRegister} 要求编译期就存在 CraftTweaker 的注解类，也就是<b>硬依赖</b>。
 * 本模组坚持「没有任何第三方依赖也能编译 / 启动」的原则，因此改成：
 * 本模组定义一个纯 Java 接口，CraftTweaker 脚本（或整合包自己的小模组）
 * 通过下面的静态方法往里塞配方；氧气机器只认这个注册表，完全不认识 CraftTweaker。</p>
 *
 * <pre>{@code
 * // 整合包脚本侧（示意）
 * CrTOxygenRecipeBridge.addLiquefier("oxygen", "liquid_oxygen", 1000, 1000);
 * CrTOxygenRecipeBridge.addVaporizer("liquid_oxygen", "oxygen", 1000, 1000);
 * }</pre>
 *
 * <p>方向约定（与方块列表 9.9 / 9.10 一致）：</p>
 * <ul>
 *   <li><b>液化机</b>：输入气体（氧气）→ 输出流体（液态氧）；</li>
 *   <li><b>汽化机</b>：输入流体（液态氧）→ 输出气体（氧气）。</li>
 * </ul>
 * <p>没有任何配方命中时，机器按文档 15.12 的默认比例 1:1 处理。</p>
 */
public interface CrTOxygenRecipeBridge {

    /** 注册表里的全部桥（CraftTweaker 脚本侧实现或本模组默认实现）。 */
    List<CrTOxygenRecipeBridge> BRIDGES = new CopyOnWriteArrayList<CrTOxygenRecipeBridge>();

    /* =====================================================================
     *  实例侧：由实现方提供
     * ===================================================================== */

    /** 新增一条液化配方：气体 → 流体。 */
    void addLiquefierRecipe(String gasName, String fluidName, int gasAmount, int fluidAmount);

    /** 新增一条汽化配方：流体 → 气体。 */
    void addVaporizerRecipe(String fluidName, String gasName, int fluidAmount, int gasAmount);

    /** 移除以某个气体为输入的液化配方。 */
    boolean removeLiquefierRecipe(String gasName);

    /** 移除以某个流体为输入的汽化配方。 */
    boolean removeVaporizerRecipe(String fluidName);

    /** 全部液化配方。 */
    List<OxygenRecipe> liquefierRecipes();

    /** 全部汽化配方。 */
    List<OxygenRecipe> vaporizerRecipes();

    /* =====================================================================
     *  静态侧：注册表
     * ===================================================================== */

    /** 注册一个桥（重复注册会被忽略）。 */
    static void register(CrTOxygenRecipeBridge bridge) {
        if (bridge != null && !BRIDGES.contains(bridge)) {
            BRIDGES.add(bridge);
        }
    }

    /** 注销一个桥。 */
    static boolean unregister(CrTOxygenRecipeBridge bridge) {
        return BRIDGES.remove(bridge);
    }

    /** 全部已注册的桥（只读）。 */
    static List<CrTOxygenRecipeBridge> bridges() {
        return Collections.unmodifiableList(new ArrayList<CrTOxygenRecipeBridge>(BRIDGES));
    }

    /**
     * 向所有桥广播「新增液化配方」。
     *
     * @return 至少有一个桥接受时返回 true
     */
    static boolean addLiquefier(String gasName, String fluidName, int gasAmount, int fluidAmount) {
        boolean accepted = false;
        for (CrTOxygenRecipeBridge bridge : BRIDGES) {
            bridge.addLiquefierRecipe(gasName, fluidName, gasAmount, fluidAmount);
            accepted = true;
        }
        return accepted;
    }

    /** 向所有桥广播「新增汽化配方」。 */
    static boolean addVaporizer(String fluidName, String gasName, int fluidAmount, int gasAmount) {
        boolean accepted = false;
        for (CrTOxygenRecipeBridge bridge : BRIDGES) {
            bridge.addVaporizerRecipe(fluidName, gasName, fluidAmount, gasAmount);
            accepted = true;
        }
        return accepted;
    }

    /** 向所有桥广播「移除液化配方」。 */
    static boolean removeLiquefier(String gasName) {
        boolean removed = false;
        for (CrTOxygenRecipeBridge bridge : BRIDGES) {
            removed |= bridge.removeLiquefierRecipe(gasName);
        }
        return removed;
    }

    /** 向所有桥广播「移除汽化配方」。 */
    static boolean removeVaporizer(String fluidName) {
        boolean removed = false;
        for (CrTOxygenRecipeBridge bridge : BRIDGES) {
            removed |= bridge.removeVaporizerRecipe(fluidName);
        }
        return removed;
    }

    /** 汇总全部液化配方。 */
    static List<OxygenRecipe> allLiquefierRecipes() {
        final List<OxygenRecipe> all = new ArrayList<OxygenRecipe>();
        for (CrTOxygenRecipeBridge bridge : BRIDGES) {
            all.addAll(bridge.liquefierRecipes());
        }
        return all;
    }

    /** 汇总全部汽化配方。 */
    static List<OxygenRecipe> allVaporizerRecipes() {
        final List<OxygenRecipe> all = new ArrayList<OxygenRecipe>();
        for (CrTOxygenRecipeBridge bridge : BRIDGES) {
            all.addAll(bridge.vaporizerRecipes());
        }
        return all;
    }

    /** 按输入名查一条液化配方；没有命中返回 {@code null}（调用方按 1:1 默认比例处理）。 */
    static OxygenRecipe findLiquefier(String gasName) {
        for (OxygenRecipe recipe : allLiquefierRecipes()) {
            if (recipe.matchesInput(gasName)) {
                return recipe;
            }
        }
        return null;
    }

    /** 按输入名查一条汽化配方；没有命中返回 {@code null}。 */
    static OxygenRecipe findVaporizer(String fluidName) {
        for (OxygenRecipe recipe : allVaporizerRecipes()) {
            if (recipe.matchesInput(fluidName)) {
                return recipe;
            }
        }
        return null;
    }

    /* =====================================================================
     *  配方数据载体
     * ===================================================================== */

    /** 一条氧气配方：输入名/量 → 输出名/量。 */
    final class OxygenRecipe {

        /** 输入的气体或流体注册名。 */
        public final String inputName;
        /** 输出的流体或气体注册名。 */
        public final String outputName;
        /** 输入量（mB / 气体单位）。 */
        public final int inputAmount;
        /** 输出量（mB / 气体单位）。 */
        public final int outputAmount;

        public OxygenRecipe(String inputName, String outputName, int inputAmount, int outputAmount) {
            this.inputName = inputName;
            this.outputName = outputName;
            this.inputAmount = inputAmount;
            this.outputAmount = outputAmount;
        }

        /** 输入名是否匹配（大小写不敏感，允许省略命名空间）。 */
        public boolean matchesInput(String name) {
            if (name == null || inputName == null) {
                return false;
            }
            if (inputName.equalsIgnoreCase(name)) {
                return true;
            }
            final int colon = inputName.indexOf(':');
            return colon >= 0 && inputName.substring(colon + 1).equalsIgnoreCase(name);
        }

        /** 按输入量换算出输出量（输入量为 0 时返回 0，避免除零）。 */
        public int outputFor(int input) {
            if (inputAmount <= 0) {
                return 0;
            }
            return (int) ((long) input * outputAmount / inputAmount);
        }

        @Override
        public String toString() {
            return inputName + " x" + inputAmount + " -> " + outputName + " x" + outputAmount;
        }
    }

    /* =====================================================================
     *  默认实现
     * ===================================================================== */

    /**
     * 内存实现：本模组的氧气机器直接读它。
     *
     * <p>默认不预置任何配方——文档 15.12 的 1:1 比例由机器在「没有配方命中」时兜底，
     * 这样整合包可以只覆盖需要特殊比例的那几条。</p>
     */
    final class Default implements CrTOxygenRecipeBridge {

        private final List<OxygenRecipe> liquefier = new CopyOnWriteArrayList<OxygenRecipe>();
        private final List<OxygenRecipe> vaporizer = new CopyOnWriteArrayList<OxygenRecipe>();

        @Override
        public void addLiquefierRecipe(String gasName, String fluidName, int gasAmount, int fluidAmount) {
            removeLiquefierRecipe(gasName);
            liquefier.add(new OxygenRecipe(gasName, fluidName, gasAmount, fluidAmount));
        }

        @Override
        public void addVaporizerRecipe(String fluidName, String gasName, int fluidAmount, int gasAmount) {
            removeVaporizerRecipe(fluidName);
            vaporizer.add(new OxygenRecipe(fluidName, gasName, fluidAmount, gasAmount));
        }

        @Override
        public boolean removeLiquefierRecipe(String gasName) {
            boolean removed = false;
            for (OxygenRecipe recipe : liquefier) {
                if (recipe.matchesInput(gasName)) {
                    removed |= liquefier.remove(recipe);
                }
            }
            return removed;
        }

        @Override
        public boolean removeVaporizerRecipe(String fluidName) {
            boolean removed = false;
            for (OxygenRecipe recipe : vaporizer) {
                if (recipe.matchesInput(fluidName)) {
                    removed |= vaporizer.remove(recipe);
                }
            }
            return removed;
        }

        @Override
        public List<OxygenRecipe> liquefierRecipes() {
            return Collections.unmodifiableList(new ArrayList<OxygenRecipe>(liquefier));
        }

        @Override
        public List<OxygenRecipe> vaporizerRecipes() {
            return Collections.unmodifiableList(new ArrayList<OxygenRecipe>(vaporizer));
        }
    }
}
