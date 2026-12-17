// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.codec;

import java.io.IOException;

/** A compressed payload that unpacks to more bytes than its format allows. */
final class InflatedPayloadLimitException extends IOException {
    InflatedPayloadLimitException(int maxOutputBytes) {
        super("inflated payload exceeds " + maxOutputBytes + " bytes");
    }
}
