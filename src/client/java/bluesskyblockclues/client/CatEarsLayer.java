package bluesskyblockclues.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

// Cat ears, dog ears and thigh highs on your own character, only on your screen
public class CatEarsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("bluesskyblockclues", "textures/white.png");

    private CatEarsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    static void init() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new CatEarsLayer(avatar));
        });
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
            float yRot, float xRot) {
        var player = Minecraft.getInstance().player;
        Settings s = Settings.get();
        if ((!s.catEars && !s.dogEars && !s.thighHighs) || state.isInvisible || player == null || state.id != player.getId()) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
        pose.pushPose();
        getParentModel().root().translateAndRotate(pose);
        getParentModel().head.translateAndRotate(pose);
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (at, buffer) -> {
            for (int side = -1; side <= 1; side += 2) {
                if (s.catEars) cat(new Piece(at, buffer, side, light, overlay, s.catEarSize / 100f, 2.65f, -7.9f, -1));
                if (s.dogEars) dog(new Piece(at, buffer, side, light, overlay, s.dogEarSize / 100f, 2.65f, -7.9f, -1));
            }
        });
        pose.popPose();
        if (!s.thighHighs) return;
        // Each leg has its own, so they swing and crouch with it
        for (var leg : new net.minecraft.client.model.geom.ModelPart[] {getParentModel().leftLeg,
                getParentModel().rightLeg}) {
            pose.pushPose();
            getParentModel().root().translateAndRotate(pose);
            leg.translateAndRotate(pose);
            collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (at, buffer) ->
                    sock(new Piece(at, buffer, 1, light, overlay, 1, 0, 0, 0), s.thighHighSize / 100f));
            pose.popPose();
        }
    }

    // A leg is 4 pixels wide and 12 tall, from the hip at 0 down to the foot. length is how far up it goes.
    private static void sock(Piece sock, float length) {
        int main = Colors.argb("sockMain");
        float top = 12 - 12 * length;
        float bottom = 12.06f;
        // Three rings under a narrow rim, like athletic thigh highs
        float y = rows(sock, main, top, top + 0.45f);
        for (int ring = 1; ring <= 3; ring++) {
            y = rows(sock, Colors.argb("sockRing" + ring), y, y + 0.6f);
            if (ring < 3) y = rows(sock, main, y, y + 0.45f);
        }
        rows(sock, main, y, bottom);
        sock.face(main, DOWN, at(-SOCK, bottom, -SOCK), at(SOCK, bottom, -SOCK), at(SOCK, bottom, SOCK),
                at(-SOCK, bottom, SOCK));
    }

    // Fitted close to the leg. The skin's own trouser layer is hidden while these are on.
    private static final float SOCK = 2.06f;

    // One band all the way round the leg, ribbed up and down. Returns where it ends.
    private static float rows(Piece sock, int color, float from, float to) {
        for (int i = 0; i < 8; i++) {
            float a = -SOCK + SOCK / 4 * i, b = a + SOCK / 4;
            // The outside ribs are darker, which keeps the two legs apart
            int rib = shade(color, (i % 2 == 0 ? 1 : 0.84f) * (i == 0 || i == 7 ? 0.86f : 1));
            sock.face(rib, FRONT, at(a, from, -SOCK), at(b, from, -SOCK), at(b, to, -SOCK), at(a, to, -SOCK));
            sock.face(rib, BACK, at(a, from, SOCK), at(b, from, SOCK), at(b, to, SOCK), at(a, to, SOCK));
            sock.face(rib, LEFT, at(-SOCK, from, a), at(-SOCK, from, b), at(-SOCK, to, b), at(-SOCK, to, a));
            sock.face(rib, RIGHT, at(SOCK, from, a), at(SOCK, from, b), at(SOCK, to, b), at(SOCK, to, a));
        }
        return to;
    }

    private static int shade(int color, float light) {
        int r = Math.round((color >> 16 & 255) * light);
        int g = Math.round((color >> 8 & 255) * light);
        int b = Math.round((color & 255) * light);
        return color & 0xFF000000 | r << 16 | g << 8 | b;
    }

    // Corners are in head pixels: the head's top is at -8, up is negative and the face is toward -z
    private static final float[] FRONT = {0, 0, -1}, BACK = {0, 0, 1}, LEFT = {-1, 0, 0}, RIGHT = {1, 0, 0},
            UP = {0, -1, 0}, DOWN = {0, 1, 0};

    private static float[] at(float x, float y, float z) {
        return new float[] {x, y, z};
    }

    // An upright point
    private static void cat(Piece ear) {
        int outer = Colors.argb("catEarOuter");
        int inner = Colors.argb("catEarInner");
        float[] left = at(1, -7.9f, -2), right = at(4.3f, -7.9f, -2), tip = at(3.9f, -11.8f, -2);
        float[] leftBack = at(1, -7.9f, 0), rightBack = at(4.3f, -7.9f, 0), tipBack = at(3.9f, -11.8f, 0);
        ear.face(outer, FRONT, left, right, tip, tip);
        ear.face(outer, BACK, leftBack, rightBack, tipBack, tipBack);
        ear.face(outer, LEFT, left, tip, tipBack, leftBack);
        ear.face(outer, RIGHT, right, tip, tipBack, rightBack);
        ear.face(inner, FRONT, at(1.9f, -8.2f, -2.03f), at(3.7f, -8.2f, -2.03f), at(3.6f, -10.6f, -2.03f),
                at(3.6f, -10.6f, -2.03f));
    }

    // The same pointed ear as the cat's, with the tip flopped forward toward the face
    private static void dog(Piece ear) {
        int outer = Colors.argb("dogEarOuter");
        int inner = Colors.argb("dogEarInner");
        // The standing part, narrowing up to the crease
        float[] left = at(1, -7.9f, -2), right = at(4.3f, -7.9f, -2);
        float[] creaseLeft = at(1.9f, -10.2f, -2), creaseRight = at(4.15f, -10.2f, -2);
        float[] leftBack = at(1, -7.9f, 0), rightBack = at(4.3f, -7.9f, 0);
        float[] creaseLeftBack = at(1.9f, -10.2f, 0), creaseRightBack = at(4.15f, -10.2f, 0);
        ear.face(outer, FRONT, left, right, creaseRight, creaseLeft);
        ear.face(outer, BACK, leftBack, rightBack, creaseRightBack, creaseLeftBack);
        ear.face(outer, LEFT, left, creaseLeft, creaseLeftBack, leftBack);
        ear.face(outer, RIGHT, right, creaseRight, creaseRightBack, rightBack);
        ear.face(inner, FRONT, at(1.8f, -8.2f, -2.03f), at(3.75f, -8.2f, -2.03f), at(3.7f, -10.1f, -2.03f),
                at(2.5f, -10.1f, -2.03f));
        // Over the top of the fold, then down to a point in front
        float[] foldLeft = at(2.15f, -10.95f, -1.7f), foldRight = at(4.1f, -10.95f, -1.7f);
        float[] tip = at(3.4f, -9, -3.9f);
        ear.face(outer, UP, creaseLeftBack, creaseRightBack, foldRight, foldLeft);
        ear.face(outer, FRONT, foldLeft, foldRight, tip, tip);
        ear.face(inner, DOWN, creaseLeft, creaseRight, tip, tip);
        ear.face(outer, LEFT, creaseLeftBack, foldLeft, tip, creaseLeft);
        ear.face(outer, RIGHT, creaseRightBack, foldRight, tip, creaseRight);
    }

    // side mirrors the ear onto the other half of the head; size grows it from where it joins on
    private record Piece(PoseStack.Pose pose, VertexConsumer buffer, int side, int light, int overlay, float size,
            float baseX, float baseY, float baseZ) {
        // A flat four-cornered face (repeat a corner for a triangle), lit as if it faces toward
        void face(int color, float[] toward, float[] a, float[] b, float[] c, float[] d) {
            float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
            float vx = b[0] - a[0], vy = b[1] - a[1], vz = b[2] - a[2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nx * toward[0] + ny * toward[1] + nz * toward[2] < 0) length = -length;
            for (float[] point : new float[][] {a, b, c, d}) {
                float x = baseX + (point[0] - baseX) * size;
                float y = baseY + (point[1] - baseY) * size;
                float z = baseZ + (point[2] - baseZ) * size;
                buffer.addVertex(pose, side * x / 16, y / 16, z / 16)
                        .setColor(color)
                        .setUv(0.5f, 0.5f)
                        .setOverlay(overlay)
                        .setLight(light)
                        .setNormal(pose, side * nx / length, ny / length, nz / length);
            }
        }
    }
}
