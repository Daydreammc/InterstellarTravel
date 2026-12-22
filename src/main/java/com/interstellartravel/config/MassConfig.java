package com.interstellartravel.config;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import com.google.gson.*;
import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import com.interstellartravel.api.mass.IMassAnchor;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraft.item.ItemStack;

public final class MassConfig {
    private MassConfig() {}
    private record Rule(double tonnes, boolean whole, Set<Integer> anchors) {}
    private record Key(String block, int meta) {}
    private record Table(Map<Key,Rule> blocks, Map<String,Double> ores, Map<Key,Double> items, Map<String,Double> fuels) {}
    private static volatile Table table = new Table(Map.of(), Map.of(), Map.of(), Map.of());

    private static int meta(JsonElement e) {
        int n = e.getAsBigDecimal().intValueExact();
        if (n<0 || n>15) throw new IllegalArgumentException("meta must be 0..15");
        return n;
    }

    public static void load() {
        Path file = ConfigFiles.file("block_masses.json", null).toPath();
        int row=0;
        try {
            if (!Files.exists(file)) {
                Path tmp=Files.createTempFile(file.getParent(),"block_masses",".tmp");
                try (InputStream in=MassConfig.class.getResourceAsStream("/defaults/block_masses.json")) {
                    Files.copy(Objects.requireNonNull(in),tmp,StandardCopyOption.REPLACE_EXISTING);
                    Files.move(tmp,file);
                } finally { Files.deleteIfExists(tmp); }
            }
            Map<Key,Rule> blocks=new HashMap<>();
            Map<String,Double> ores=new HashMap<>();
            Map<Key,Double> items=new HashMap<>();
            Map<String,Double> fuels=new HashMap<>();
            try (Reader reader=Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                for (JsonElement element : new JsonParser().parse(reader).getAsJsonObject().getAsJsonArray("entries")) {
                    row++;
                    JsonObject e=element.getAsJsonObject();
                    double kg=e.get("massKg").getAsDouble();
                    if (!Double.isFinite(kg) || kg<0 || java.util.stream.Stream.of("block","ore","item","fuel").filter(e::has).count()!=1)
                        throw new IllegalArgumentException("Expected nonnegative massKg and one of block, ore, item or fuel");
                    double tonnes = com.interstellartravel.math.UnitConverter.kgToTonnes(kg);
                    if (e.has("item") || e.has("fuel")) {
                        boolean fuel=e.has("fuel");
                        String id=e.get(fuel ? "fuel" : "item").getAsString();
                        if(id.isBlank() || e.has("wholeStructure") || e.has("anchorMeta") || (fuel && e.has("meta")))
                            throw new IllegalArgumentException("Invalid item or fuel rule");
                        Double previous=fuel ? fuels.put(id,tonnes) : items.put(new Key(id,e.has("meta")
                                ? e.get("meta").getAsBigDecimal().intValueExact() : -1),tonnes);
                        if(previous!=null) throw new IllegalArgumentException("Duplicate rule: "+id);
                        continue;
                    }
                    if (e.has("ore")) {
                        if(e.has("meta") || e.has("wholeStructure") || e.has("anchorMeta")) throw new IllegalArgumentException("Invalid ore rule");
                        if(ores.put(e.get("ore").getAsString(),tonnes)!=null) throw new IllegalArgumentException("Duplicate ore");
                        continue;
                    }
                    String id=e.get("block").getAsString();
                    if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Invalid block ID");
                    boolean whole=e.has("wholeStructure") && e.get("wholeStructure").getAsBoolean();
                    Set<Integer> anchors=new HashSet<>();
                    if(e.has("anchorMeta")) {
                        for(JsonElement value:e.getAsJsonArray("anchorMeta")) anchors.add(meta(value));
                        if(!whole || anchors.isEmpty()) throw new IllegalArgumentException("anchorMeta requires wholeStructure and one or more values");
                    }
                    if(whole && e.has("meta")) throw new IllegalArgumentException("Use anchorMeta for a whole structure");
                    Key key=new Key(id,e.has("meta") ? meta(e.get("meta")) : -1);
                    if(blocks.put(key,new Rule(tonnes,whole,anchors))!=null) throw new IllegalArgumentException("Duplicate block rule: "+id);
                }
            }
            table=new Table(blocks,ores,items,fuels);
        } catch(IOException | RuntimeException e) {
            throw new IllegalStateException("Invalid mass configuration "+file+" (entry "+row+")",e);
        }
    }

    public static Double blockMass(Block block, ResourceLocation id, int meta) {
        Table data=table;
        Rule rule=data.blocks.get(new Key(id.toString(),meta));
        if(rule==null) rule=data.blocks.get(new Key(id.toString(),-1));
        if(rule==null) return null;
        if(rule.whole && meta!=OreDictionary.WILDCARD_VALUE) {
            if(!rule.anchors.isEmpty()) return rule.anchors.contains(meta) ? rule.tonnes : 0d;
            if(block instanceof IMassAnchor anchor)
                return anchor.carriesMachineMass(block.getStateFromMeta(meta)) ? rule.tonnes : 0d;
            throw new IllegalStateException("wholeStructure requires anchorMeta or IMassAnchor: "+id);
        }
        return rule.tonnes;
    }

    public static double fuelDensity(String name, double fallback) {
        return name == null ? fallback : table.fuels.getOrDefault(name,fallback);
    }

    public static Double itemMass(ItemStack stack) {
        ResourceLocation id=stack.getItem().getRegistryName();
        if(id==null) return null;
        Table data=table;
        return data.items.getOrDefault(new Key(id.toString(),stack.getMetadata()),
                data.items.get(new Key(id.toString(),-1)));
    }

    static List<String> recipeInputs() {
        Table data=table;
        List<String> entries=new ArrayList<>();
        data.blocks.forEach((key,rule) -> entries.add("block:"+key+":"+rule.tonnes
                +":"+rule.whole+":"+new TreeSet<>(rule.anchors)));
        data.items.forEach((key,value) -> entries.add("item:"+key+":"+value));
        data.ores.forEach((key,value) -> entries.add("ore:"+key+":"+value));
        Collections.sort(entries);
        return entries;
    }

    public static Double oreMass(ItemStack stack) {
        if(table.ores.isEmpty() || stack.isEmpty()) return null;
        for(int id:OreDictionary.getOreIDs(stack)) {
            Double mass=table.ores.get(OreDictionary.getOreName(id));
            if(mass!=null) return mass;
        }
        return null;
    }
}
