// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.codec;

/**
 * A share that holds more waypoints than {@link UniversalShareCodec#decodeForPreview} was asked to
 * unpack. It is neither accepted nor refused: decoding stopped before the routes were read, with
 * only the label known. An import decodes the same code in full.
 */
public final class SharePreviewLimitException extends IllegalArgumentException {

    private final String label;

    SharePreviewLimitException(String label) {
        super("share holds more waypoints than a preview unpacks");
        this.label = label == null ? "" : label;
    }

    /** The label the share starts with, empty when it has none. */
    public String label() {
        return label;
    }
}
