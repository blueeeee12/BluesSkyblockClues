// From Custom Hand Model by j4top (MIT License)
// https://github.com/j4top/chm
package bluesskyblockclues.client;

public class HandModelConfig {
    public Position position = new Position();
    public Animations animations = new Animations();
    public Offhand offhand = new Offhand();

    public static class Position {
        public float scale = 1.0f;
        public int xOffset = 0;
        public int yOffset = 0;
        public int zOffset = 0;
        public float rotX = 0.0f;
        public float rotY = 0.0f;
        public float rotZ = 0.0f;
        public boolean onlyIfItem = false;
    }

    public static class Animations {
        public float swingSpeed = 1.0f;
        public boolean constantSwingSpeed = false;
        public boolean blockHitting = false;
        public boolean suppressBobbing = false;
        public int swingDriftX = 0;
        public int swingDriftY = 0;
        public int swingDriftZ = 0;
        public int swingArcX = 0;
        public int swingArcY = 0;
        public int swingArcZ = 0;
    }

    public static class Offhand {
        public float offScale = 1.0f;
        public int offX = 0;
        public int offY = 0;
        public int offZ = 0;
        public boolean mirrorMainHand = true;
        public float offRotX = 0.0f;
        public float offRotY = 0.0f;
        public float offRotZ = 0.0f;
        public boolean swingCounterRotation = false;
        public boolean cancelReEquip = false;
        public boolean affectItem = true;
        public boolean affectArm = true;
        public boolean rotationlessDrink = false;
    }

    public void copyFrom(HandModelConfig other) {
        if (other == null) return;
        if (other.position != null) {
            this.position.scale = other.position.scale;
            this.position.xOffset = other.position.xOffset;
            this.position.yOffset = other.position.yOffset;
            this.position.zOffset = other.position.zOffset;
            this.position.rotX = other.position.rotX;
            this.position.rotY = other.position.rotY;
            this.position.rotZ = other.position.rotZ;
            this.position.onlyIfItem = other.position.onlyIfItem;
        }
        if (other.animations != null) {
            this.animations.swingSpeed = other.animations.swingSpeed;
            this.animations.constantSwingSpeed = other.animations.constantSwingSpeed;
            this.animations.blockHitting = other.animations.blockHitting;
            this.animations.suppressBobbing = other.animations.suppressBobbing;
            this.animations.swingDriftX = other.animations.swingDriftX;
            this.animations.swingDriftY = other.animations.swingDriftY;
            this.animations.swingDriftZ = other.animations.swingDriftZ;
            this.animations.swingArcX = other.animations.swingArcX;
            this.animations.swingArcY = other.animations.swingArcY;
            this.animations.swingArcZ = other.animations.swingArcZ;
        }
        if (other.offhand != null) {
            this.offhand.offScale = other.offhand.offScale;
            this.offhand.offX = other.offhand.offX;
            this.offhand.offY = other.offhand.offY;
            this.offhand.offZ = other.offhand.offZ;
            this.offhand.mirrorMainHand = other.offhand.mirrorMainHand;
            this.offhand.offRotX = other.offhand.offRotX;
            this.offhand.offRotY = other.offhand.offRotY;
            this.offhand.offRotZ = other.offhand.offRotZ;
            this.offhand.swingCounterRotation = other.offhand.swingCounterRotation;
            this.offhand.cancelReEquip = other.offhand.cancelReEquip;
            this.offhand.affectItem = other.offhand.affectItem;
            this.offhand.affectArm = other.offhand.affectArm;
            this.offhand.rotationlessDrink = other.offhand.rotationlessDrink;
        }
    }
}
