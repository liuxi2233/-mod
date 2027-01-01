package com.xiaojing.wheelcha.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xiaojing.wheelcha.WheelchaMod;
import net.minecraft.resources.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轮椅实体模型：每个阶段一份 JSON（assets/&lt;命名空间&gt;/models/entity/wheelchair_&lt;阶段路径&gt;.json）
 * 加一张 128×128 的贴图图集（assets/&lt;命名空间&gt;/textures/entity/wheelchair_&lt;阶段路径&gt;.png）。
 * JSON 由 tools/gen_entity_models.py 生成（格式说明也写在那里），这里只负责读和缓存，画图在 WheelChairRenderer。
 * <p>
 * 自带三个阶段各有一份模型（钻石=竞速轻量、下界合金=黑金装甲、龙=龙翼核心）；
 * 附属模组/数据包自建的阶段如果没有自己的模型文件，会退回下界合金的外观（颜色仍按它的 accent_color 染）。
 */
public final class WheelChairModel {

    private static final Logger LOGGER = LogManager.getLogger("WheelChair Mod");
    private static final Map<String, WheelChairModel> CACHE = new ConcurrentHashMap<>();

    /** 材质名 → 图集格子（列、行）。必须和 tools/gen_entity_models.py 的 MATERIALS 保持一致 */
    private static final Map<String, int[]> MATERIALS = new HashMap<>();

    static {
        MATERIALS.put("carbon", new int[]{0, 0});
        MATERIALS.put("accent", new int[]{1, 0});
        MATERIALS.put("accent_dk", new int[]{2, 0});
        MATERIALS.put("tire", new int[]{3, 0});
        MATERIALS.put("gloss", new int[]{0, 1});
        MATERIALS.put("cushion", new int[]{1, 1});
        MATERIALS.put("hub", new int[]{2, 1});
        MATERIALS.put("steel", new int[]{3, 1});
        MATERIALS.put("glow", new int[]{0, 2});
        MATERIALS.put("darkmetal", new int[]{1, 2});
        MATERIALS.put("rubber", new int[]{2, 2});
        MATERIALS.put("accent_lt", new int[]{3, 2});
        MATERIALS.put("gem", new int[]{0, 3});
        MATERIALS.put("plate", new int[]{1, 3});
        MATERIALS.put("white", new int[]{3, 3});
    }

    public enum Kind {BOX, CYL, TORUS}

    /** 一个图元：盒子 / 圆柱 / 圆环 */
    public static final class Part {
        public Kind kind;
        public int tileX, tileY;
        public boolean tinted, emissive;
        /** 固定色 0xRRGGBB（JSON 里写了 "color" 才有）；>=0 时不跟 accent 走，直接乘这个颜色 */
        public int color = -1;

        // box：两角坐标；可选绕 origin 旋转（度，顺序 Rz → Ry → Rx）
        public float x0, y0, z0, x1, y1, z1;
        public boolean rotated;
        public float rx, ry, rz, ox, oy, oz;

        // cyl：axis + 中心 + 半径 + 半长 + 边数；torus：中心 + 主半径 + 管半径 + 环段数 + 管段数
        public char axis;
        public float cx, cy, cz, r, hw;
        public int sides, seg;
        public float ring, tube;
    }

    /** 一组部件；带 spin 的组渲染时绕 X 轴（过 spin 中心）滚动，转角由渲染器按走过的距离算 */
    public static final class Group {
        public String name;
        public boolean spin;
        public float spinX, spinY, spinZ, spinR;
        public final List<Part> parts = new ArrayList<>();
    }

    public float tile = 32.0F;
    public float texSize = 128.0F;
    public float px = 16.0F;
    public final List<Group> groups = new ArrayList<>();
    public ResourceLocation texture = new ResourceLocation(WheelchaMod.MODID, "textures/entity/wheelchair_netherite.png");

    private WheelChairModel() {
    }

    /** 取某个阶段的模型；没有专属模型时退回下界合金。结果缓存，线程安全 */
    public static WheelChairModel get(@Nullable ResourceLocation tierId) {
        String ns = tierId == null ? WheelchaMod.MODID : tierId.getNamespace();
        String path = tierId == null ? "diamond" : tierId.getPath();
        int slash = path.lastIndexOf('/');
        if (slash >= 0) path = path.substring(slash + 1);
        String key = ns + ":" + path;
        WheelChairModel m = CACHE.get(key);
        if (m == null) {
            m = loadWheelchair(ns, path);
            CACHE.put(key, m);
        }
        return m;
    }

    /**
     * 取任意实体模型（不限轮椅）：模型 /assets/&lt;ns&gt;/models/entity/&lt;baseName&gt;.json，
     * 贴图 /assets/&lt;ns&gt;/textures/entity/&lt;baseName&gt;.png。结果缓存，线程安全。
     * 模型缺失/读坏时返回空模型（不渲染），不让游戏崩。坠月龙嗣等非轮椅实体走这里。
     */
    public static WheelChairModel getEntityModel(String ns, String baseName) {
        String key = ns + ":" + baseName;
        WheelChairModel m = CACHE.get(key);
        if (m == null) {
            m = tryLoadBase(ns, baseName);
            if (m == null) {
                LOGGER.error("实体模型 {}:{} 不存在或读取失败，使用空模型（不渲染）", ns, baseName);
                m = new WheelChairModel();
            }
            CACHE.put(key, m);
        }
        return m;
    }

    /** 轮椅模型：没有专属模型时退回下界合金外观 */
    private static WheelChairModel loadWheelchair(String ns, String path) {
        WheelChairModel m = tryLoadBase(ns, "wheelchair_" + path);
        if (m != null) return m;
        WheelChairModel fb = tryLoadBase(WheelchaMod.MODID, "wheelchair_netherite");
        if (fb != null) return fb;
        return new WheelChairModel();   // 连自带模型都没了：空模型（不画），不让游戏崩
    }

    @Nullable
    private static WheelChairModel tryLoadBase(String ns, String baseName) {
        if (!baseName.matches("[a-z0-9_\\-]+") || !ns.matches("[a-z0-9_\\.\\-]+")) return null;
        // 注意：资源路径是绝对路径（/assets/...），getResourceAsStream 对绝对路径走 ClassLoader
        String res = "/assets/" + ns + "/models/entity/" + baseName + ".json";
        try (InputStream in = WheelChairModel.class.getResourceAsStream(res)) {
            if (in == null) return null;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            WheelChairModel m = new WheelChairModel();
            m.tile = optFloat(root, "tile", 32.0F);
            m.texSize = optFloat(root, "texture_size", 128.0F);
            m.px = optFloat(root, "px_per_block", 16.0F);
            for (JsonElement ge : root.getAsJsonArray("groups")) {
                JsonObject go = ge.getAsJsonObject();
                Group g = new Group();
                g.name = go.has("name") ? go.get("name").getAsString() : "";
                if (go.has("spin")) {
                    JsonObject so = go.getAsJsonObject("spin");
                    JsonArray sc = so.getAsJsonArray("center");
                    g.spin = true;
                    g.spinX = sc.get(0).getAsFloat();
                    g.spinY = sc.get(1).getAsFloat();
                    g.spinZ = sc.get(2).getAsFloat();
                    g.spinR = Math.max(0.01F, so.get("radius").getAsFloat());
                }
                for (JsonElement pe : go.getAsJsonArray("parts")) {
                    Part p = parsePart(pe.getAsJsonObject());
                    if (p != null) g.parts.add(p);
                }
                m.groups.add(g);
            }
            m.texture = new ResourceLocation(ns, "textures/entity/" + baseName + ".png");
            return m;
        } catch (Exception ex) {
            LOGGER.error("模型 {}:{} 读取失败：{}", ns, baseName, ex.toString());
            return null;
        }
    }

    @Nullable
    private static Part parsePart(JsonObject o) {
        String mat = o.get("mat").getAsString();
        int[] cell = MATERIALS.get(mat);
        if (cell == null) {
            LOGGER.warn("轮椅模型里有未知材质 {}，该部件已跳过", mat);
            return null;
        }
        Part p = new Part();
        p.tileX = cell[0];
        p.tileY = cell[1];
        p.tinted = mat.equals("accent") || mat.equals("accent_dk") || mat.equals("accent_lt")
                || mat.equals("hub") || mat.equals("glow") || mat.equals("gem");
        p.emissive = mat.equals("glow") || mat.equals("gem");
        // 可选覆盖：color（固定色，不跟 accent 走）+ emissive（强制发光/强制不发光）
        if (o.has("color")) {
            String cs = o.get("color").getAsString().replace("#", "");
            p.color = Integer.parseInt(cs, 16) & 0xFFFFFF;
        }
        if (o.has("emissive")) {
            p.emissive = o.get("emissive").getAsBoolean();
        }
        String type = o.get("type").getAsString();
        switch (type) {
            case "box" -> {
                p.kind = Kind.BOX;
                JsonArray a = o.getAsJsonArray("from");
                JsonArray b = o.getAsJsonArray("to");
                p.x0 = a.get(0).getAsFloat();
                p.y0 = a.get(1).getAsFloat();
                p.z0 = a.get(2).getAsFloat();
                p.x1 = b.get(0).getAsFloat();
                p.y1 = b.get(1).getAsFloat();
                p.z1 = b.get(2).getAsFloat();
                if (o.has("rot")) {
                    JsonArray r = o.getAsJsonArray("rot");
                    p.rx = r.get(0).getAsFloat();
                    p.ry = r.get(1).getAsFloat();
                    p.rz = r.get(2).getAsFloat();
                    JsonArray org = o.has("origin") ? o.getAsJsonArray("origin") : null;
                    if (org != null) {
                        p.ox = org.get(0).getAsFloat();
                        p.oy = org.get(1).getAsFloat();
                        p.oz = org.get(2).getAsFloat();
                    }
                    p.rotated = p.rx != 0.0F || p.ry != 0.0F || p.rz != 0.0F;
                }
            }
            case "cyl" -> {
                p.kind = Kind.CYL;
                JsonArray c = o.getAsJsonArray("c");
                p.axis = o.get("axis").getAsString().charAt(0);
                p.cx = c.get(0).getAsFloat();
                p.cy = c.get(1).getAsFloat();
                p.cz = c.get(2).getAsFloat();
                p.r = o.get("r").getAsFloat();
                p.hw = o.get("hw").getAsFloat();
                p.sides = Math.max(3, o.has("sides") ? o.get("sides").getAsInt() : 12);
            }
            case "torus" -> {
                p.kind = Kind.TORUS;
                JsonArray c = o.getAsJsonArray("c");
                p.cx = c.get(0).getAsFloat();
                p.cy = c.get(1).getAsFloat();
                p.cz = c.get(2).getAsFloat();
                p.ring = o.get("ring").getAsFloat();
                p.tube = o.get("tube").getAsFloat();
                p.sides = Math.max(3, o.has("sides") ? o.get("sides").getAsInt() : 16);
                p.seg = Math.max(3, o.has("seg") ? o.get("seg").getAsInt() : 6);
            }
            default -> {
                LOGGER.warn("轮椅模型里有未知图元类型 {}，已跳过", type);
                return null;
            }
        }
        return p;
    }

    private static float optFloat(JsonObject o, String key, float def) {
        return o.has(key) ? o.get(key).getAsFloat() : def;
    }
}
