package com.interstellartravel.config;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

public final class RecipeMass {
    private RecipeMass() {}

    private record Key(Item item, int meta) {
        static Key of(ItemStack stack) { return new Key(stack.getItem(), stack.getMetadata()); }
    }
    private record Option(ItemStack stack, ItemStack remainder) {}
    private record Recipe(Key output, int count, List<List<Option>> slots) {}
    private static volatile Map<Key,Double> inferred=Map.of();

    public static Double get(ItemStack stack) {
        return stack.isEmpty() ? null : inferred.get(Key.of(stack));
    }

    public static void rebuild() {
        List<Recipe> recipes=new ArrayList<>();
        List<IRecipe> registered=new ArrayList<>(ForgeRegistries.RECIPES.getValuesCollection());
        registered.sort(Comparator.comparing(recipe -> String.valueOf(recipe.getRegistryName())));
        for (IRecipe recipe : registered) {
            try {
                Recipe entry=describe(recipe);
                if(entry!=null) recipes.add(entry);
            } catch(RuntimeException ignored) {
                // Some dynamic recipes require a real player or world.
            }
        }
        String signature=signature(recipes);
        java.nio.file.Path file=ConfigFiles.file("block_mass_cache.json",null).toPath();
        Map<Key,Double> cached=readCache(file,signature);
        if(cached!=null) {
            inferred=Map.copyOf(cached);
            return;
        }

        Map<Key,Double> masses=new HashMap<>();
        // Bound cyclic recipes, such as reversible conversions with rounding losses.
        for(int pass=0; pass<64; pass++) {
            Map<Key,Double> next=new HashMap<>(masses);
            for(Recipe recipe:recipes) {
                double total=0;
                for(List<Option> options:recipe.slots) {
                    double best=Double.POSITIVE_INFINITY;
                    for(Option option:options) best=Math.min(best,cost(option,masses));
                    total+=best;
                }
                if(Double.isFinite(total)) next.merge(recipe.output,total/recipe.count,Math::min);
            }
            if(next.equals(masses)) break;
            masses=next;
        }
        Map<Key,Double> blockMasses=new HashMap<>();
        masses.forEach((key,tonnes) -> {
            if(Block.getBlockFromItem(key.item)!=Blocks.AIR)
                blockMasses.put(key,Math.floor(Math.nextUp(tonnes*1000.0D))/1000.0D);
        });
        inferred=Map.copyOf(blockMasses);
        writeCache(file,signature,blockMasses);
    }

    private static final String CACHE_VERSION="1";

    private static String signature(List<Recipe> recipes) {
        try {
            var digest=java.security.MessageDigest.getInstance("SHA-256");
            update(digest,CACHE_VERSION);
            var mods=net.minecraftforge.fml.common.Loader.instance().getActiveModList();
            mods.stream().map(mod -> mod.getModId()+"@"+mod.getVersion()).sorted()
                    .forEach(mod -> update(digest,mod));
            update(digest,"recipes");
            MassConfig.recipeInputs().forEach(rule -> update(digest,rule));
            for(Recipe recipe:recipes) {
                update(digest,recipe.output.item.getRegistryName()+"@"+recipe.output.meta+"x"+recipe.count);
                for(List<Option> slot:recipe.slots) {
                    update(digest,"slot");
                    for(Option option:slot) {
                        fingerprintStack(digest,option.stack);
                        fingerprintStack(digest,option.remainder);
                    }
                }
                update(digest,"end");
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch(java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot fingerprint mass rules",e);
        }
    }

    private static void fingerprintStack(java.security.MessageDigest digest,ItemStack stack) {
        if(stack.isEmpty()) {
            update(digest,"empty");
            return;
        }
        update(digest,stack.getItem().getRegistryName()+"@"+stack.getMetadata()+"x"+stack.getCount());
        update(digest,String.valueOf(stack.getTagCompound()));
        update(digest,Boolean.toString(stack.isItemStackDamageable()));
        update(digest,String.valueOf(known(stack,Map.of())));
    }

    private static void update(java.security.MessageDigest digest,String text) {
        byte[] bytes=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private static Map<Key,Double> readCache(java.nio.file.Path file,String signature) {
        if(!java.nio.file.Files.isRegularFile(file)) return null;
        try(var reader=java.nio.file.Files.newBufferedReader(file)) {
            var root=new com.google.gson.JsonParser().parse(reader).getAsJsonObject();
            if(!signature.equals(root.get("signature").getAsString())) return null;
            Map<Key,Double> result=new HashMap<>();
            for(var element:root.getAsJsonArray("blocks")) {
                var row=element.getAsJsonObject();
                Item item=ForgeRegistries.ITEMS.getValue(new ResourceLocation(row.get("item").getAsString()));
                double kg=row.get("massKg").getAsDouble();
                if(item==null || Block.getBlockFromItem(item)==Blocks.AIR
                        || !Double.isFinite(kg) || kg<0 || kg!=Math.floor(kg)) return null;
                result.put(new Key(item,row.get("meta").getAsInt()),kg/1000.0D);
            }
            return result;
        } catch(java.io.IOException | RuntimeException invalidCache) {
            return null;
        }
    }

    private static void writeCache(java.nio.file.Path file,String signature,Map<Key,Double> masses) {
        var root=new com.google.gson.JsonObject();
        root.addProperty("signature",signature);
        var rows=new com.google.gson.JsonArray();
        masses.forEach((key,mass) -> {
            var row=new com.google.gson.JsonObject();
            row.addProperty("item",key.item.getRegistryName().toString());
            row.addProperty("meta",key.meta);
            row.addProperty("massKg",Math.rint(mass*1000.0D));
            rows.add(row);
        });
        root.add("blocks",rows);
        try {
            var tmp=java.nio.file.Files.createTempFile(file.getParent(),"mass-cache-",".tmp");
            try {
                java.nio.file.Files.writeString(tmp,new com.google.gson.Gson().toJson(root));
                java.nio.file.Files.move(tmp,file,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                java.nio.file.Files.deleteIfExists(tmp);
            }
        } catch(java.io.IOException e) {
            com.interstellartravel.InterstellarTravel.logger.warn("Could not save the block mass cache",e);
        }
    }

    private static double cost(Option option, Map<Key,Double> masses) {
        ItemStack input=option.stack, remainder=option.remainder;
        if(!remainder.isEmpty() && remainder.getItem()==input.getItem()
                && (input.isItemStackDamageable() || input.getMetadata()==remainder.getMetadata())) return 0;
        Double kg=known(input,masses);
        if(kg==null) return Double.POSITIVE_INFINITY;
        if(remainder.isEmpty()) return kg;
        Double returned=known(remainder,masses);
        return returned==null ? Double.POSITIVE_INFINITY : Math.max(0,kg-returned*remainder.getCount());
    }

    private static Double known(ItemStack stack, Map<Key,Double> masses) {
        Block block=Block.getBlockFromItem(stack.getItem());
        ResourceLocation id=block.getRegistryName();
        Double kg=block==Blocks.AIR || id==null ? null : MassConfig.blockMass(block,id,stack.getMetadata());
        if(kg==null) kg=MassConfig.itemMass(stack);
        if(kg==null) kg=MassConfig.oreMass(stack);
        return kg==null ? masses.get(Key.of(stack)) : kg;
    }

    private static Recipe describe(IRecipe recipe) {
        ItemStack output=recipe.getRecipeOutput();
        var ingredients=recipe.getIngredients();
        if(recipe.isDynamic() || output.isEmpty() || ingredients.isEmpty() || !recipe.canFit(3,3)) return null;
        int width=recipe instanceof IShapedRecipe shaped ? shaped.getRecipeWidth() : 3;
        if(width<1 || width>3 || ingredients.size()>width*3) return null;
        InventoryCrafting grid=new InventoryCrafting(new Container() {
            @Override public boolean canInteractWith(EntityPlayer player) { return false; }
        },3,3);
        for(int i=0; i<ingredients.size(); i++) {
            ItemStack[] matches=ingredients.get(i).getMatchingStacks();
            if(matches.length>0) grid.setInventorySlotContents(i%width+3*(i/width),one(matches[0]));
        }
        List<List<Option>> slots=new ArrayList<>();
        for(int i=0; i<ingredients.size(); i++) {
            ItemStack[] matches=ingredients.get(i).getMatchingStacks();
            if(matches.length==0) {
                if(ingredients.get(i)!=net.minecraft.item.crafting.Ingredient.EMPTY) return null;
                continue;
            }
            int slot=i%width+3*(i/width);
            ItemStack original=grid.getStackInSlot(slot);
            List<Option> options=new ArrayList<>();
            for(ItemStack match:matches) {
                ItemStack input=one(match);
                grid.setInventorySlotContents(slot,input.copy());
                ItemStack actual = recipe.getCraftingResult(grid);
                if (!ItemStack.areItemsEqual(actual, output) || actual.getCount()!=output.getCount()) return null;
                options.add(new Option(input,recipe.getRemainingItems(grid).get(slot).copy()));
            }
            grid.setInventorySlotContents(slot,original);
            slots.add(options);
        }
        return slots.isEmpty() ? null : new Recipe(Key.of(output),output.getCount(),slots);
    }

    private static ItemStack one(ItemStack source) {
        ItemStack copy=source.copy();
        copy.setCount(1);
        return copy;
    }
}
