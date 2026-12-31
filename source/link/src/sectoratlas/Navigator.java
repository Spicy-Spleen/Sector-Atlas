package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Warden Protocol cores that captain one of the player's ships, and the face each one is wearing right now.
 * The face is read from the picture the game has in memory, not from the mod's files, so a player's own pictures,
 * the Signals setting and the trust steps all come along by themselves. Reads only.
 */
class Navigator {
    static final String FILE = "sector_atlas_faces";
    private static final String[] CORES = {"claude", "companion", "lattice", "vector", "spark", "mirror", "overclock", "recusant"};
    private static final String COMPASS = "graphics/claude_cores/bonded/bonded_omega_portrait.png";
    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    private Boolean bottomUp = null;
    private boolean off = false;
    private long looked = 0;
    private String worn = "";
    private String sent = "";
    private final Map<String, String> marks = new HashMap<>();

    static String kind(String id) {
        if (id == null || !id.startsWith("claudecores_")) return null;
        // every id starts with "claudecores_", so the prefix has to go before looking for a name
        String rest = id.substring("claudecores_".length());
        for (String c : CORES) if (rest.contains(c)) return c;
        return null;
    }

    private String last = "";

    /** While you hold a ship, its captain only looks gone, so everyone keeps their seat until you put it down. */
    String json(boolean holding) {
        if (!holding) last = read();
        return last;
    }

    /** ,"crew":[...] with one entry per kind of core, or nothing without Warden Protocol. */
    private String read() {
        SectorAPI sector = Global.getSector();
        CampaignFleetAPI fleet = sector == null ? null : sector.getPlayerFleet();
        if (fleet == null || fleet.getFleetData() == null) return "";
        Map<String, String[]> crew = new LinkedHashMap<>();
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            PersonAPI p = m == null ? null : m.getCaptain();
            String k = p == null ? null : kind(p.getAICoreId());
            if (k == null || crew.containsKey(k)) continue;
            crew.put(k, new String[] {p.getNameString(), m.getShipName(), p.getPortraitSprite()});
        }
        if (crew.isEmpty()) return "";
        if (!off) faces(crew);
        StringBuilder b = new StringBuilder(",\"crew\":[");
        for (Map.Entry<String, String[]> e : crew.entrySet()) {
            String[] v = e.getValue();
            if (b.charAt(b.length() - 1) != '[') b.append(',');
            b.append("{\"c\":").append(LinkScript.q(e.getKey())).append(",\"n\":").append(LinkScript.q(v[0])).append(",\"s\":").append(LinkScript.q(v[1]));
            if (marks.containsKey(e.getKey())) b.append(",\"f\":").append(LinkScript.q(marks.get(e.getKey())));
            b.append('}');
        }
        return b.append(']').toString();
    }

    /** Looks again when someone's portrait changes, and otherwise twice a minute for a changed setting. */
    private void faces(Map<String, String[]> crew) {
        StringBuilder k = new StringBuilder();
        for (Map.Entry<String, String[]> e : crew.entrySet()) k.append(e.getKey()).append('=').append(e.getValue()[2]).append(';');
        long now = System.currentTimeMillis();
        // reading a picture back takes a moment, so a changed setting is only looked for while the game is paused
        if (k.toString().equals(worn) && (now - looked < 30000 || !Global.getSector().isPaused())) return;
        worn = k.toString();
        looked = now;
        try {
            StringBuilder out = new StringBuilder();
            for (Map.Entry<String, String[]> e : crew.entrySet()) {
                String line = picture(e.getValue()[2]);
                if (line == null) continue;
                String mark = Integer.toHexString(line.hashCode());
                marks.put(e.getKey(), mark);
                out.append(e.getKey()).append(' ').append(mark).append(' ').append(line).append('\n');
            }
            if (out.length() > 0 && !out.toString().equals(sent)) {
                Global.getSettings().writeTextFileToCommon(FILE, out.toString());
                sent = out.toString();
            }
        } catch (Throwable t) {
            off = true;
            marks.clear();
            Global.getLogger(Navigator.class).warn("Sector Atlas Link could not read the navigator's portrait, so it shows none", t);
        }
    }

    /** "width height base64(RGB)", top row first. */
    private String picture(String path) {
        SpriteAPI s = path == null ? null : Global.getSettings().getSprite(path);
        if (s == null || s.getTextureId() <= 0) return null;
        if (bottomUp == null) bottomUp = compass();
        int[] size = new int[2];
        byte[] p = pixels(s.getTextureId(), size);
        int w = Math.min(size[0], Math.round(size[0] * s.getTextureWidth()));
        int h = Math.min(size[1], Math.round(size[1] * s.getTextureHeight()));
        if (w < 8 || h < 8 || w > 512 || h > 512) return null;
        byte[] rgb = new byte[w * h * 3];
        for (int y = 0; y < h; y++) {
            int row = bottomUp ? h - 1 - y : y;
            for (int x = 0; x < w; x++) {
                int i = (row * size[0] + x) * 4;
                int a = p[i + 3] & 255;
                for (int c = 0; c < 3; c++) rgb[(y * w + x) * 3 + c] = (byte) ((p[i + c] & 255) * a / 255);
            }
        }
        return w + " " + h + " " + base64(rgb);
    }

    /** Which way up the game keeps its pictures: the Willing Omega has a green bar along the bottom, so see where that is. */
    private static boolean compass() {
        try {
            Global.getSettings().loadTexture(COMPASS);
            SpriteAPI s = Global.getSettings().getSprite(COMPASS);
            int[] size = new int[2];
            byte[] p = pixels(s.getTextureId(), size);
            int first = 0;
            int last = 0;
            for (int y = 0; y < 10; y++) {
                for (int x = 30; x < 98; x++) {
                    first += green(p, (y * size[0] + x) * 4);
                    last += green(p, ((127 - y) * size[0] + x) * 4);
                }
            }
            return first > last;
        } catch (Throwable t) {
            return true;
        }
    }

    private static int green(byte[] p, int i) {
        return (p[i + 1] & 255) - ((p[i] & 255) + (p[i + 2] & 255)) / 2;
    }

    private static byte[] pixels(int texture, int[] size) {
        int prev = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int align = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        try {
            size[0] = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            size[1] = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (size[0] < 1 || size[1] < 1 || size[0] > 1024 || size[1] > 1024) throw new IllegalStateException("picture size " + size[0] + " x " + size[1]);
            ByteBuffer b = BufferUtils.createByteBuffer(size[0] * size[1] * 4);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
            byte[] o = new byte[size[0] * size[1] * 4];
            b.get(o);
            return o;
        } finally {
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, align);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prev);
        }
    }

    static String base64(byte[] d) {
        StringBuilder b = new StringBuilder(d.length * 4 / 3 + 4);
        for (int i = 0; i < d.length; i += 3) {
            int v = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
            b.append(B64[v >> 18]).append(B64[v >> 12 & 63]).append(i + 1 < d.length ? B64[v >> 6 & 63] : '=').append(i + 2 < d.length ? B64[v & 63] : '=');
        }
        return b.toString();
    }
}
