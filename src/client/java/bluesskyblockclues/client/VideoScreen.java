package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// The page full size, where you can browse: click, scroll, type, or go to an address
public class VideoScreen extends Screen {
    private static final int BAR = 46;
    private EditBox address;
    private boolean pressing;
    private double lastX, lastY;

    public VideoScreen() {
        super(Component.literal("Video"));
    }

    @Override
    protected void init() {
        // Back, forward and reload, then the address bar
        addRenderableWidget(Button.builder(Component.literal("<"), b -> GameVideo.back()).bounds(4, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> GameVideo.forward()).bounds(26, 2, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reload"), b -> GameVideo.reload())
                .bounds(48, 2, 44, 20).build());
        address = new EditBox(font, 95, 2, width - 99 - 34, 20, Component.literal("Address"));
        address.setMaxLength(2000);
        address.setHint(Component.literal("Search or type an address"));
        show(GameVideo.url);
        addRenderableWidget(address);
        addRenderableWidget(Button.builder(Component.literal("Go"), b -> go()).bounds(width - 34, 2, 30, 20).build());

        String[] names = {"Search", "YouTube", GameVideo.QUALITIES[GameVideo.quality()], fillName(), "Close", "Done"};
        int each = Math.min(80, (width - 8) / names.length);
        int left = (width - each * names.length) / 2;
        for (int i = 0; i < names.length; i++) {
            int which = i;
            addRenderableWidget(Button.builder(Component.literal(names[i]), b -> {
                switch (which) {
                    case 0 -> {
                        GameVideo.open(GameVideo.SEARCH_HOME);
                        setFocused(address);
                        address.setValue("");
                    }
                    case 1 -> GameVideo.open("https://www.youtube.com/");
                    case 2 -> {
                        Settings.get().pipQuality = (GameVideo.quality() + 1) % GameVideo.QUALITIES.length;
                        b.setMessage(Component.literal(GameVideo.QUALITIES[GameVideo.quality()]));
                        Settings.save();
                    }
                    case 3 -> {
                        GameVideo.fill = !GameVideo.fill;
                        b.setMessage(Component.literal(fillName()));
                    }
                    case 4 -> {
                        GameVideo.close();
                        onClose();
                    }
                    default -> onClose();
                }
            }).bounds(left + i * each + 1, 24, each - 2, 20).build());
        }
    }

    private static String fillName() {
        return GameVideo.fill ? "Video only" : "Full page";
    }

    private void show(String url) {
        address.setValue(url.startsWith("http") ? url : "");
        // Shows the start of a long address
        address.moveCursorToStart(false);
    }

    private void go() {
        String wanted = GameVideo.address(address.getValue());
        if (wanted.isEmpty()) return;
        GameVideo.open(wanted);
        setFocused(null);
        show(wanted);
    }

    @Override
    public void tick() {
        // Follows the page as you click around, but not while you're typing
        if (address.isFocused()) return;
        String url = GameVideo.url.startsWith("http") ? GameVideo.url : "";
        if (!url.equals(address.getValue())) show(url);
    }

    // Where the page is drawn: { left, top, width, height }
    private int[] box() {
        int w = width - 8;
        int h = height - BAR - 4;
        if (w * 9 > h * 16) w = h * 16 / 9;
        else h = w * 9 / 16;
        return new int[] {(width - w) / 2, BAR + (height - BAR - h) / 2, w, h};
    }

    int videoWidth() {
        return box()[2];
    }

    // The point on the page under the mouse, or null if it's outside
    private double[] point(double mouseX, double mouseY) {
        int[] box = box();
        double x = (mouseX - box[0]) * GameVideo.PAGE_WIDTH / box[2];
        double y = (mouseY - box[1]) * GameVideo.PAGE_HEIGHT / box[3];
        if (x < 0 || y < 0 || x >= GameVideo.PAGE_WIDTH || y >= GameVideo.PAGE_HEIGHT) return null;
        return new double[] {x, y};
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xC0000000);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int[] box = box();
        GameVideo.draw(graphics, box[0], box[1], box[2], box[3]);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double[] at = point(event.x(), event.y());
        if (at == null || event.button() != 0) {
            boolean fresh = !address.isFocused();
            boolean used = super.mouseClicked(event, doubled);
            // The first click in the address bar selects it all, so typing replaces it
            if (fresh && address.isFocused()) {
                address.moveCursorToEnd(false);
                address.setHighlightPos(0);
            }
            return used;
        }
        setFocused(null);
        pressing = true;
        GameVideo.mouse("mouseMoved", at[0], at[1]);
        GameVideo.mouse("mousePressed", at[0], at[1]);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double[] at = point(event.x(), event.y());
        if (!pressing) return super.mouseReleased(event);
        pressing = false;
        if (at != null) GameVideo.mouse("mouseReleased", at[0], at[1]);
        return true;
    }

    // Moving over the page brings up the player's controls
    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        double[] at = point(mouseX, mouseY);
        if (at == null || (Math.abs(at[0] - lastX) < 6 && Math.abs(at[1] - lastY) < 6)) return;
        lastX = at[0];
        lastY = at[1];
        GameVideo.mouse("mouseMoved", at[0], at[1]);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double[] at = point(mouseX, mouseY);
        if (at == null) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        GameVideo.scroll(at[0], at[1], scrollY);
        return true;
    }

    // Keys go to the address bar while you're in it, otherwise to the page. Ctrl+L jumps to the bar.
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDown() && event.key() == InputConstants.KEY_L) {
            setFocused(address);
            address.moveCursorToEnd(false);
            address.setHighlightPos(0);
            return true;
        }
        if (address.isFocused()) {
            if (event.isEscape()) setFocused(null);
            else if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) go();
            else address.keyPressed(event);
            return true;
        }
        if (event.isEscape()) {
            onClose();
            return true;
        }
        if (event.isPaste()) {
            GameVideo.type(minecraft.keyboardHandler.getClipboard());
            return true;
        }
        if (event.isSelectAll()) {
            GameVideo.key("KeyA", 65, null, 2, "selectAll");
            return true;
        }
        int shift = event.hasShiftDown() ? 8 : 0;
        switch (event.key()) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> GameVideo.key("Enter", 13, "\r", shift, null);
            case InputConstants.KEY_BACKSPACE -> GameVideo.key("Backspace", 8, null, shift, null);
            case InputConstants.KEY_DELETE -> GameVideo.key("Delete", 46, null, shift, null);
            case InputConstants.KEY_TAB -> GameVideo.key("Tab", 9, null, shift, null);
            case InputConstants.KEY_LEFT -> GameVideo.key("ArrowLeft", 37, null, shift, null);
            case InputConstants.KEY_UP -> GameVideo.key("ArrowUp", 38, null, shift, null);
            case InputConstants.KEY_RIGHT -> GameVideo.key("ArrowRight", 39, null, shift, null);
            case InputConstants.KEY_DOWN -> GameVideo.key("ArrowDown", 40, null, shift, null);
            case InputConstants.KEY_HOME -> GameVideo.key("Home", 36, null, shift, null);
            case InputConstants.KEY_END -> GameVideo.key("End", 35, null, shift, null);
            case InputConstants.KEY_PAGEUP -> GameVideo.key("PageUp", 33, null, shift, null);
            case InputConstants.KEY_PAGEDOWN -> GameVideo.key("PageDown", 34, null, shift, null);
            default -> {}
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (address.isFocused()) return address.charTyped(event);
        // Space pauses a video that fills the page
        if (event.codepoint() == ' ' && GameVideo.filled) GameVideo.playPause();
        else GameVideo.type(event.codepointAsString());
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
