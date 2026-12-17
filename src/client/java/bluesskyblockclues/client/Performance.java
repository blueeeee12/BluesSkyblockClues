package bluesskyblockclues.client;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

// Turns Minecraft's own video settings down, and can put them back
public class Performance {
    public static class Video {
        int renderDistance;
        int simulationDistance;
        int biomeBlend;
        double entityDistance;
        boolean shadows;
        boolean smoothLighting;
        boolean vsync;
        CloudStatus clouds;
        ParticleStatus particles;
    }

    private static Video current() {
        Options o = Minecraft.getInstance().options;
        Video v = new Video();
        v.renderDistance = o.renderDistance().get();
        v.simulationDistance = o.simulationDistance().get();
        v.biomeBlend = o.biomeBlendRadius().get();
        v.entityDistance = o.entityDistanceScaling().get();
        v.shadows = o.entityShadows().get();
        v.smoothLighting = o.ambientOcclusion().get();
        v.vsync = o.enableVsync().get();
        v.clouds = o.cloudStatus().get();
        v.particles = o.particles().get();
        return v;
    }

    private static void set(Video v) {
        Options o = Minecraft.getInstance().options;
        o.renderDistance().set(v.renderDistance);
        o.simulationDistance().set(v.simulationDistance);
        o.biomeBlendRadius().set(v.biomeBlend);
        o.entityDistanceScaling().set(v.entityDistance);
        o.entityShadows().set(v.shadows);
        o.ambientOcclusion().set(v.smoothLighting);
        o.enableVsync().set(v.vsync);
        o.cloudStatus().set(v.clouds);
        o.particles().set(v.particles);
        o.save();
    }

    public static void lowEnd() {
        Settings s = Settings.get();
        // Only the first press remembers your settings, so a second press can't lose them
        if (s.savedVideo == null) s.savedVideo = current();
        Video v = current();
        v.renderDistance = Math.min(v.renderDistance, 6);
        v.simulationDistance = Math.min(v.simulationDistance, 5);
        v.biomeBlend = 0;
        v.entityDistance = Math.min(v.entityDistance, 0.75);
        v.shadows = false;
        v.smoothLighting = false;
        v.vsync = false;
        v.clouds = CloudStatus.OFF;
        v.particles = ParticleStatus.MINIMAL;
        set(v);
        Settings.save();
    }

    public static void restore() {
        Settings s = Settings.get();
        if (s.savedVideo == null) return;
        set(s.savedVideo);
        s.savedVideo = null;
        Settings.save();
    }
}
