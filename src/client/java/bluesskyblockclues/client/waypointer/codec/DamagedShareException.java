// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.codec;

/** A Waypointer code that no longer decodes: cut off, or changed on the way. */
final class DamagedShareException extends IllegalArgumentException {
    DamagedShareException(String message, Throwable cause) {
        super(message, cause);
    }
}
