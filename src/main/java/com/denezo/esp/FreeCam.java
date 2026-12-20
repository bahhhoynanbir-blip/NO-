package com.denezo.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

/**
 * Free Cam: kamerayı dünyada olmayan sahte bir varlığa bağlar; gerçek oyuncu olduğu yerde durur.
 * Hareket: W/A/S/D (baktığın yöne), Space yukarı, Shift aşağı, Sprint 2x hız.
 */
public final class FreeCam {
    private static ArmorStand cam;
    private static ClientInput savedInput;
    private static PlayerTeam nameTeam, oldTeam;
    private static String teamPlayer;

    private FreeCam() {}

    public static boolean active() { return cam != null; }

    /** Kameranın göz konumu (ara kare yumuşatmalı); aktif değilse null. */
    public static Vec3 eye(float partialTick) {
        return cam == null ? null : cam.getEyePosition(partialTick);
    }

    /**
     * Name Changer açıksa: free cam'de kendi vücudunun üstünde gerçek isim görünmesin diye istemci tarafında
     * bir takımla isim etiketini gizler; yerine HUD'da seçtiğin isim çizilir. Sunucuya hiçbir şey gönderilmez.
     */
    private static void hideRealName(Minecraft mc, LocalPlayer p) {
        if (!Mod.NAMECHANGER.on || EspConfig.fakeName == null || EspConfig.fakeName.isBlank()) return;
        try {
            var sb = mc.level.getScoreboard();
            teamPlayer = p.getScoreboardName();
            oldTeam = sb.getPlayersTeam(teamPlayer);
            nameTeam = sb.getPlayerTeam("denezo_nc");
            if (nameTeam == null) nameTeam = sb.addPlayerTeam("denezo_nc");
            nameTeam.setNameTagVisibility(Team.Visibility.NEVER);
            sb.addPlayerToTeam(teamPlayer, nameTeam);
        } catch (RuntimeException e) {
            nameTeam = null;
        }
    }

    private static void restoreRealName(Minecraft mc) {
        if (nameTeam == null || mc.level == null) {
            nameTeam = null;
            oldTeam = null;
            return;
        }
        try {
            var sb = mc.level.getScoreboard();
            sb.removePlayerFromTeam(teamPlayer, nameTeam);
            sb.removePlayerTeam(nameTeam);
            if (oldTeam != null) sb.addPlayerToTeam(teamPlayer, oldTeam);
        } catch (RuntimeException ignored) {
        }
        nameTeam = null;
        oldTeam = null;
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            cam = null;
            savedInput = null;
            Mod.FREECAM.on = false;
            return;
        }
        if (Mod.FREECAM.on && cam == null) start(mc, p);
        else if (!Mod.FREECAM.on && cam != null) stop(mc, p);
        if (cam != null) move(mc, p);
    }

    private static void start(Minecraft mc, LocalPlayer p) {
        final LocalPlayer owner = p;
        cam = new ArmorStand(EntityType.ARMOR_STAND, mc.level) {
            // Kamera bakış açısını her karede (mouse ile birlikte) oyuncudan al: tick'e bağlı titreme olmaz
            @Override
            public float getViewYRot(float partialTick) {
                return owner.getViewYRot(partialTick);
            }

            @Override
            public float getViewXRot(float partialTick) {
                return owner.getViewXRot(partialTick);
            }
        };
        sync(p.getX(), p.getEyeY() - cam.getEyeHeight(), p.getZ());

        // Gerçek oyuncunun klavye girdisini kes (yürümesin)
        savedInput = p.input;
        p.input = new KeyboardInput(mc.options) {
            @Override
            public void tick() {
            }
        };
        mc.setCameraEntity(cam);
        hideRealName(mc, p);
    }

    private static void stop(Minecraft mc, LocalPlayer p) {
        restoreRealName(mc);
        mc.setCameraEntity(p);
        if (savedInput != null) p.input = savedInput;
        savedInput = null;
        cam = null;
    }

    private static void sync(double x, double y, double z) {
        cam.setPos(x, y, z);
        cam.xo = x;
        cam.yo = y;
        cam.zo = z;
    }

    private static void move(Minecraft mc, LocalPlayer p) {
        Options o = mc.options;
        double speed = 0.1 * EspConfig.freecamSpeed * (o.keySprint.isDown() ? 2.0 : 1.0);

        double yaw = Math.toRadians(p.getYRot());
        double pitch = Math.toRadians(p.getXRot());
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double lx = Math.cos(yaw), lz = Math.sin(yaw); // sol

        double mx = 0, my = 0, mz = 0;
        if (o.keyUp.isDown()) { mx += fx; my += fy; mz += fz; }
        if (o.keyDown.isDown()) { mx -= fx; my -= fy; mz -= fz; }
        if (o.keyLeft.isDown()) { mx += lx; mz += lz; }
        if (o.keyRight.isDown()) { mx -= lx; mz -= lz; }
        if (o.keyJump.isDown()) my += 1;
        if (o.keyShift.isDown()) my -= 1;

        double len = Math.sqrt(mx * mx + my * my + mz * mz);
        if (len > 1.0e-4) {
            mx = mx / len * speed;
            my = my / len * speed;
            mz = mz / len * speed;
        } else {
            mx = my = mz = 0;
        }

        // Önceki konumu xo/yo/zo'ya yaz: kamera iki tick arasını kare kare yumuşak interpolasyonla gider
        double ox = cam.getX(), oy = cam.getY(), oz = cam.getZ();
        cam.setPos(ox + mx, oy + my, oz + mz);
        cam.xo = ox;
        cam.yo = oy;
        cam.zo = oz;
    }
}
