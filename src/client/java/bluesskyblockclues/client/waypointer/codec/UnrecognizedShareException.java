// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.codec;

/** Text that is not a route code of any format Waypointer reads. */
final class UnrecognizedShareException extends IllegalArgumentException {
    UnrecognizedShareException(String message) {
        super(message);
    }
}
